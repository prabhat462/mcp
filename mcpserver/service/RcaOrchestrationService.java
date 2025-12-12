package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.RcaRequest;
import com.hackathon.mcpserver.model.RcaResponse;
import com.hackathon.mcpserver.model.LogEntry;
import com.hackathon.mcpserver.model.RcaProgressEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class RcaOrchestrationService {

    private final DatabaseQueryService databaseQueryService;
    private final LogService logService;
    private final VectorDatabaseService vectorDatabaseService;
    private final LLMService llmService;
    private final SchemaDiscoveryService schemaDiscoveryService;

    private static final int DEFAULT_MAX_ITERATIONS = 3;
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_INSTANT.withZone(ZoneId.of("UTC"));

    public RcaResponse performRca(RcaRequest request) {
        return performRca(request, null);
    }

    public RcaResponse performRca(RcaRequest request, Consumer<RcaProgressEvent> progressCallback) {
        RcaResponse response = new RcaResponse();
        response.setTransactionId(request.getTransactionId());
        response.setIterations(0);
        response.setDataFetched(new ArrayList<>());
        response.setLlmQueries(new ArrayList<>());

        int maxIterations = request.getMaxIterations() != null ? request.getMaxIterations() : DEFAULT_MAX_ITERATIONS;
        boolean includeCode = request.getIncludeCode() != null ? request.getIncludeCode() : true;
        boolean includeLogs = request.getIncludeLogs() != null ? request.getIncludeLogs() : true;
        boolean includeConfigs = request.getIncludeConfigs() != null ? request.getIncludeConfigs() : true;

        try {
            emitProgress(progressCallback, "STEP_STARTED", "INITIALIZATION", 
                        "Starting RCA analysis for transaction: " + request.getTransactionId(), 0);

            // Step 1: Fetch transaction details
            emitProgress(progressCallback, "STEP_STARTED", "TRANSACTION_FETCH", 
                       "Fetching transaction details from database...", 10);
            log.info("Step 1: Fetching transaction details for transaction ID: {}", request.getTransactionId());
            
            Map<String, Object> transactionDetails = fetchTransactionDetails(request.getTransactionId());
            response.setTransactionDetails(transactionDetails);
            response.getDataFetched().add("Transaction details");

            if (transactionDetails == null || transactionDetails.isEmpty()) {
                emitProgress(progressCallback, "ERROR", "TRANSACTION_FETCH", 
                           "Transaction not found with ID: " + request.getTransactionId(), null);
                response.setRcaAnalysis("Error: Transaction not found with ID: " + request.getTransactionId());
                return response;
            }

            emitProgress(progressCallback, "STEP_COMPLETED", "TRANSACTION_FETCH", 
                       "Transaction details fetched successfully", 20, transactionDetails);

            // Extract key information from transaction
            String merchantId = extractMerchantId(transactionDetails);
            String transactionType = extractTransactionType(transactionDetails);
            Instant transactionTime = extractTransactionTime(transactionDetails);
            String status = extractStatus(transactionDetails);

            // Step 2: Fetch related logs
            List<LogEntry> relatedLogs = new ArrayList<>();
            if (includeLogs && transactionTime != null) {
                emitProgress(progressCallback, "STEP_STARTED", "LOGS_FETCH", 
                           "Fetching related logs from OpenSearch...", 25);
                log.info("Step 2: Fetching related logs for transaction");
                
                relatedLogs = fetchRelatedLogs(request.getTransactionId(), merchantId, transactionTime, status);
                response.setRelatedLogs(convertLogsToMap(relatedLogs));
                response.getDataFetched().add("Related logs (" + relatedLogs.size() + " entries)");
                
                emitProgress(progressCallback, "STEP_COMPLETED", "LOGS_FETCH", 
                           "Fetched " + relatedLogs.size() + " log entries", 35, 
                           Map.of("count", relatedLogs.size()));
            }

            // Step 3: Fetch relevant code
            String codeContext = "";
            if (includeCode) {
                emitProgress(progressCallback, "STEP_STARTED", "CODE_FETCH", 
                           "Searching relevant code in ChromaDB...", 40);
                log.info("Step 3: Fetching relevant code");
                
                String codeQuery = buildCodeQuery(transactionDetails, transactionType, status);
                codeContext = vectorDatabaseService.getConciseCodeContext(codeQuery, 10);
                response.setCodeContext(codeContext);
                response.getDataFetched().add("Relevant code snippets");
                
                emitProgress(progressCallback, "STEP_COMPLETED", "CODE_FETCH", 
                           "Code context retrieved", 50);
            }

            // Step 4: Fetch merchant configurations and related data
            Map<String, Object> merchantConfigs = new HashMap<>();
            Map<String, Object> relatedData = new HashMap<>();
            
            if (includeConfigs && merchantId != null) {
                emitProgress(progressCallback, "STEP_STARTED", "CONFIG_FETCH", 
                           "Fetching merchant configurations from database...", 55);
                log.info("Step 4: Fetching merchant configurations and related data");
                
                merchantConfigs = fetchMerchantConfigs(merchantId);
                relatedData = fetchRelatedData(transactionDetails, merchantId);
                response.setMerchantConfigs(merchantConfigs);
                response.setRelatedData(relatedData);
                response.getDataFetched().add("Merchant configurations");
                response.getDataFetched().add("Related transaction data");
                
                emitProgress(progressCallback, "STEP_COMPLETED", "CONFIG_FETCH", 
                           "Merchant configurations fetched", 65);
            }

            // Step 5: Initial LLM analysis
            emitProgress(progressCallback, "STEP_STARTED", "LLM_ANALYSIS", 
                       "Sending data to LLM for initial analysis...", 70);
            log.info("Step 5: Initial LLM analysis");
            
            String initialContext = buildInitialContext(transactionDetails, relatedLogs, codeContext, 
                                                         merchantConfigs, relatedData);
            String initialPrompt = buildInitialPrompt(request.getPrompt(), transactionDetails);
            
            emitProgress(progressCallback, "DATA_FETCHED", "LLM_QUERY", 
                       "LLM analyzing transaction data...", 75);
            
            String llmResponse = llmService.analyzeData(initialContext, initialPrompt);
            response.getLlmQueries().add(initialPrompt);
            response.setIterations(1);

            emitProgress(progressCallback, "STEP_COMPLETED", "LLM_ANALYSIS", 
                       "Initial LLM analysis completed", 80);

            // Step 6: Iterative refinement - check if LLM needs more information
            String finalAnalysis = llmResponse;
            for (int iteration = 2; iteration <= maxIterations; iteration++) {
                log.info("Step 6.{}: Checking if more information is needed (iteration {})", iteration - 5, iteration);
                
                emitProgress(progressCallback, "STEP_STARTED", "LLM_ITERATION", 
                           "Checking if LLM needs more information (iteration " + iteration + ")...", 80 + (iteration - 2) * 5);
                
                // Analyze LLM response to see if it's asking for more data
                if (needsMoreData(llmResponse)) {
                    log.info("LLM requested more information, fetching additional data");
                    
                    emitProgress(progressCallback, "DATA_FETCHED", "ADDITIONAL_DATA", 
                               "LLM requested more information, fetching additional data...", null);
                    
                    // Extract what additional data is needed
                    List<String> requestedData = extractRequestedData(llmResponse);
                    
                    // Fetch the requested data
                    Map<String, Object> additionalData = fetchAdditionalData(requestedData, transactionDetails, merchantId);
                    
                    if (!additionalData.isEmpty()) {
                        emitProgress(progressCallback, "STEP_STARTED", "LLM_REFINEMENT", 
                                   "Refining analysis with additional data...", null);
                        
                        // Update context with new data
                        String additionalContext = formatAdditionalData(additionalData);
                        String refinedPrompt = "Based on the additional information provided below, please refine your RCA analysis:\n\n" +
                                             "Additional Data:\n" + additionalContext + "\n\n" +
                                             "Previous Analysis:\n" + llmResponse;
                        
                        llmResponse = llmService.analyzeData(additionalContext, refinedPrompt);
                        response.getLlmQueries().add(refinedPrompt);
                        response.getDataFetched().addAll(requestedData);
                        response.setIterations(iteration);
                        
                        // Merge additional data into relatedData
                        relatedData.putAll(additionalData);
                        response.setRelatedData(relatedData);
                        
                        emitProgress(progressCallback, "STEP_COMPLETED", "LLM_REFINEMENT", 
                                   "Analysis refined (iteration " + iteration + ")", null);
                    } else {
                        // No more data available, break
                        log.info("No additional data available, finalizing analysis");
                        break;
                    }
                } else {
                    // LLM has enough information, finalize
                    log.info("LLM has sufficient information, finalizing analysis");
                    break;
                }
            }

            emitProgress(progressCallback, "STEP_COMPLETED", "FINALIZATION", 
                       "RCA analysis completed successfully", 100, Map.of("iterations", response.getIterations()));

            response.setRcaAnalysis(llmResponse);
            return response;

        } catch (Exception e) {
            log.error("Error performing RCA", e);
            emitProgress(progressCallback, "ERROR", "RCA_ERROR", 
                       "Error performing RCA: " + e.getMessage(), null);
            response.setRcaAnalysis("Error performing RCA: " + e.getMessage());
            return response;
        }
    }

    private void emitProgress(Consumer<RcaProgressEvent> callback, String eventType, String step, 
                              String message, Integer progress) {
        emitProgress(callback, eventType, step, message, progress, null);
    }

    private void emitProgress(Consumer<RcaProgressEvent> callback, String eventType, String step, 
                              String message, Integer progress, Object data) {
        if (callback != null) {
            RcaProgressEvent event = new RcaProgressEvent(eventType, step, message, progress);
            event.setData(data);
            callback.accept(event);
        }
    }

    private Map<String, Object> fetchTransactionDetails(String transactionId) {
        try {
            String query = "SELECT * FROM transactions WHERE transaction_id = '" + transactionId + "' " +
                          "OR id = '" + transactionId + "' LIMIT 1";
            List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
            
            if (results != null && !results.isEmpty()) {
                return results.get(0);
            }
            
            // Try alternative table names
            String[] tableNames = {"transaction", "payment", "payment_transaction", "txn"};
            for (String tableName : tableNames) {
                query = "SELECT * FROM " + tableName + " WHERE transaction_id = '" + transactionId + 
                       "' OR id = '" + transactionId + "' OR external_id = '" + transactionId + "' LIMIT 1";
                results = databaseQueryService.executeRawQuery(query);
                if (results != null && !results.isEmpty()) {
                    return results.get(0);
                }
            }
            
            return null;
        } catch (Exception e) {
            log.error("Error fetching transaction details", e);
            return null;
        }
    }

    private String extractMerchantId(Map<String, Object> transaction) {
        String[] merchantIdFields = {"merchant_id", "merchantId", "merchant", "merchant_code", "partner_id"};
        for (String field : merchantIdFields) {
            if (transaction.containsKey(field) && transaction.get(field) != null) {
                return transaction.get(field).toString();
            }
        }
        return null;
    }

    private String extractTransactionType(Map<String, Object> transaction) {
        String[] typeFields = {"type", "transaction_type", "payment_type", "txn_type", "operation_type"};
        for (String field : typeFields) {
            if (transaction.containsKey(field) && transaction.get(field) != null) {
                return transaction.get(field).toString();
            }
        }
        return "unknown";
    }

    private Instant extractTransactionTime(Map<String, Object> transaction) {
        String[] timeFields = {"created_at", "timestamp", "transaction_time", "created_time", "date"};
        for (String field : timeFields) {
            if (transaction.containsKey(field) && transaction.get(field) != null) {
                try {
                    Object timeValue = transaction.get(field);
                    if (timeValue instanceof Instant) {
                        return (Instant) timeValue;
                    } else if (timeValue instanceof String) {
                        return Instant.parse((String) timeValue);
                    } else if (timeValue instanceof java.sql.Timestamp) {
                        return ((java.sql.Timestamp) timeValue).toInstant();
                    }
                } catch (Exception e) {
                    log.warn("Could not parse time field: {}", field, e);
                }
            }
        }
        return Instant.now().minusSeconds(3600); // Default to 1 hour ago
    }

    private String extractStatus(Map<String, Object> transaction) {
        String[] statusFields = {"status", "transaction_status", "state", "payment_status"};
        for (String field : statusFields) {
            if (transaction.containsKey(field) && transaction.get(field) != null) {
                return transaction.get(field).toString();
            }
        }
        return "unknown";
    }

    private List<LogEntry> fetchRelatedLogs(String transactionId, String merchantId, Instant transactionTime, String status) {
        try {
            // Fetch logs from 5 minutes before to 5 minutes after transaction time
            Instant startTime = transactionTime.minusSeconds(300);
            Instant endTime = transactionTime.plusSeconds(300);
            
            String startTimeStr = ISO_FORMATTER.format(startTime);
            String endTimeStr = ISO_FORMATTER.format(endTime);
            
            // Build query to search for transaction-related logs
            String logQuery = transactionId;
            if (merchantId != null) {
                logQuery += " OR " + merchantId;
            }
            if (status != null && !status.equals("unknown")) {
                logQuery += " OR " + status;
            }
            
            return logService.fetchLogs(logQuery, null, null, startTimeStr, endTimeStr, 100);
        } catch (Exception e) {
            log.error("Error fetching related logs", e);
            return new ArrayList<>();
        }
    }

    private String buildCodeQuery(Map<String, Object> transaction, String transactionType, String status) {
        StringBuilder query = new StringBuilder();
        
        if (transactionType != null && !transactionType.equals("unknown")) {
            query.append(transactionType).append(" ");
        }
        
        if (status != null && !status.equals("unknown")) {
            query.append(status).append(" ");
        }
        
        query.append("transaction processing payment");
        
        return query.toString().trim();
    }

    private Map<String, Object> fetchMerchantConfigs(String merchantId) {
        Map<String, Object> configs = new HashMap<>();
        
        try {
            // Try to fetch from merchant_config table
            String[] configTableNames = {"merchant_config", "merchant_configuration", "merchant_settings", 
                                        "partner_config", "config"};
            
            for (String tableName : configTableNames) {
                try {
                    String query = "SELECT * FROM " + tableName + " WHERE merchant_id = '" + merchantId + 
                                 "' OR merchantId = '" + merchantId + "' OR partner_id = '" + merchantId + "'";
                    List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
                    if (results != null && !results.isEmpty()) {
                        configs.put(tableName, results);
                    }
                } catch (Exception e) {
                    // Table doesn't exist or query failed, try next
                    log.debug("Could not fetch from table: {}", tableName);
                }
            }
            
            // Also fetch merchant details
            String[] merchantTableNames = {"merchant", "merchants", "partner", "partners"};
            for (String tableName : merchantTableNames) {
                try {
                    String query = "SELECT * FROM " + tableName + " WHERE id = '" + merchantId + 
                                 "' OR merchant_id = '" + merchantId + "' OR code = '" + merchantId + "' LIMIT 1";
                    List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
                    if (results != null && !results.isEmpty()) {
                        configs.put("merchant_details", results.get(0));
                    }
                } catch (Exception e) {
                    log.debug("Could not fetch merchant details from table: {}", tableName);
                }
            }
            
        } catch (Exception e) {
            log.error("Error fetching merchant configs", e);
        }
        
        return configs;
    }

    private Map<String, Object> fetchRelatedData(Map<String, Object> transaction, String merchantId) {
        Map<String, Object> relatedData = new HashMap<>();
        
        try {
            // Fetch related transactions (same merchant, similar time)
            if (merchantId != null) {
                String transactionId = transaction.get("id") != null ? 
                    transaction.get("id").toString() : 
                    transaction.get("transaction_id") != null ? 
                    transaction.get("transaction_id").toString() : null;
                
                if (transactionId != null) {
                    // Fetch recent transactions for same merchant
                    String query = "SELECT * FROM transactions WHERE merchant_id = '" + merchantId + 
                                 "' AND id != '" + transactionId + "' ORDER BY created_at DESC LIMIT 10";
                    try {
                        List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
                        if (results != null && !results.isEmpty()) {
                            relatedData.put("recent_transactions", results);
                        }
                    } catch (Exception e) {
                        log.debug("Could not fetch related transactions");
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error fetching related data", e);
        }
        
        return relatedData;
    }

    private String buildInitialContext(Map<String, Object> transaction, List<LogEntry> logs, 
                                       String codeContext, Map<String, Object> configs, 
                                       Map<String, Object> relatedData) {
        StringBuilder context = new StringBuilder();
        
        context.append("=== TRANSACTION DETAILS ===\n");
        context.append(formatMap(transaction)).append("\n\n");
        
        if (!logs.isEmpty()) {
            context.append("=== RELATED LOGS ===\n");
            for (LogEntry log : logs) {
                context.append(String.format("[%s] %s - %s: %s\n", 
                    log.getTimestamp(), log.getLevel(), log.getService(), log.getMessage()));
            }
            context.append("\n");
        }
        
        if (codeContext != null && !codeContext.isEmpty()) {
            context.append("=== RELEVANT CODE ===\n");
            context.append(codeContext).append("\n\n");
        }
        
        if (!configs.isEmpty()) {
            context.append("=== MERCHANT CONFIGURATIONS ===\n");
            context.append(formatMap(configs)).append("\n\n");
        }
        
        if (!relatedData.isEmpty()) {
            context.append("=== RELATED DATA ===\n");
            context.append(formatMap(relatedData)).append("\n\n");
        }
        
        return context.toString();
    }

    private String buildInitialPrompt(String userPrompt, Map<String, Object> transaction) {
        return String.format(
            "%s\n\n" +
            "Please analyze the transaction details, related logs, code, and configurations provided above. " +
            "Identify the root cause of any issues. " +
            "If you need additional information (like specific configuration values, related records, or code details), " +
            "please explicitly request it by stating: 'NEED_MORE_DATA: [description of what you need]'. " +
            "Otherwise, provide a comprehensive RCA analysis.",
            userPrompt
        );
    }

    private boolean needsMoreData(String llmResponse) {
        if (llmResponse == null) return false;
        return llmResponse.contains("NEED_MORE_DATA:") || 
               llmResponse.contains("need more") ||
               llmResponse.contains("require additional") ||
               llmResponse.contains("missing information") ||
               llmResponse.contains("need to know");
    }

    private List<String> extractRequestedData(String llmResponse) {
        List<String> requested = new ArrayList<>();
        
        // Extract explicit requests
        Pattern pattern = Pattern.compile("NEED_MORE_DATA:\\s*(.+?)(?:\n|$)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(llmResponse);
        while (matcher.find()) {
            requested.add(matcher.group(1).trim());
        }
        
        // Extract implicit requests
        if (llmResponse.toLowerCase().contains("configuration") || 
            llmResponse.toLowerCase().contains("config")) {
            requested.add("configuration");
        }
        if (llmResponse.toLowerCase().contains("related transaction") ||
            llmResponse.toLowerCase().contains("similar transaction")) {
            requested.add("related_transactions");
        }
        if (llmResponse.toLowerCase().contains("code") ||
            llmResponse.toLowerCase().contains("implementation")) {
            requested.add("code");
        }
        if (llmResponse.toLowerCase().contains("log") ||
            llmResponse.toLowerCase().contains("error log")) {
            requested.add("logs");
        }
        
        return requested;
    }

    private Map<String, Object> fetchAdditionalData(List<String> requestedData, 
                                                     Map<String, Object> transaction, 
                                                     String merchantId) {
        Map<String, Object> additionalData = new HashMap<>();
        
        for (String request : requestedData) {
            String lowerRequest = request.toLowerCase();
            
            if (lowerRequest.contains("config") || lowerRequest.contains("setting")) {
                if (merchantId != null) {
                    Map<String, Object> configs = fetchMerchantConfigs(merchantId);
                    additionalData.put("additional_configs", configs);
                }
            }
            
            if (lowerRequest.contains("transaction") || lowerRequest.contains("similar")) {
                Map<String, Object> related = fetchRelatedData(transaction, merchantId);
                additionalData.put("additional_transactions", related);
            }
            
            if (lowerRequest.contains("code") || lowerRequest.contains("implementation")) {
                String codeQuery = buildCodeQuery(transaction, extractTransactionType(transaction), 
                                                 extractStatus(transaction));
                String code = vectorDatabaseService.getConciseCodeContext(codeQuery, 20);
                additionalData.put("additional_code", code);
            }
            
            if (lowerRequest.contains("log") || lowerRequest.contains("error")) {
                Instant txTime = extractTransactionTime(transaction);
                List<LogEntry> logs = fetchRelatedLogs(transaction.get("id").toString(), merchantId, 
                                                       txTime, extractStatus(transaction));
                additionalData.put("additional_logs", convertLogsToMap(logs));
            }
        }
        
        return additionalData;
    }

    private String formatAdditionalData(Map<String, Object> additionalData) {
        return formatMap(additionalData);
    }

    private String formatMap(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return "No data available";
        }
        
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            sb.append(entry.getKey()).append(": ");
            if (entry.getValue() instanceof Map) {
                sb.append(formatMap((Map<String, Object>) entry.getValue()));
            } else if (entry.getValue() instanceof List) {
                sb.append(formatList((List<?>) entry.getValue()));
            } else {
                sb.append(entry.getValue());
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String formatList(List<?> list) {
        if (list == null || list.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < Math.min(list.size(), 5); i++) {
            Object item = list.get(i);
            if (item instanceof Map) {
                sb.append(formatMap((Map<String, Object>) item));
            } else {
                sb.append(item);
            }
            if (i < list.size() - 1) sb.append(", ");
        }
        if (list.size() > 5) sb.append("... (").append(list.size()).append(" total)");
        sb.append("]");
        return sb.toString();
    }

    private List<Map<String, Object>> convertLogsToMap(List<LogEntry> logs) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (LogEntry log : logs) {
            Map<String, Object> logMap = new HashMap<>();
            logMap.put("id", log.getId());
            logMap.put("timestamp", log.getTimestamp());
            logMap.put("level", log.getLevel());
            logMap.put("message", log.getMessage());
            logMap.put("service", log.getService());
            logMap.put("logger", log.getLogger());
            logMap.put("thread", log.getThread());
            logMap.put("metadata", log.getMetadata());
            logMap.put("source", log.getSource());
            result.add(logMap);
        }
        return result;
    }
}

