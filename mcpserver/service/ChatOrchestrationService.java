package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatOrchestrationService {
    
    private final DatabaseQueryService databaseQueryService;
    private final VectorDatabaseService vectorDatabaseService;
    private final LogService logService;
    private final RcaOrchestrationService rcaOrchestrationService;
    private final LLMService llmService;
    private final ChatSessionService chatSessionService;
    private final SchemaDiscoveryService schemaDiscoveryService;
    
    // Patterns to identify different types of requests
    private static final Pattern RCA_PATTERN = Pattern.compile(
        ".*(rca|root cause|why did|what caused|analyze.*transaction|find.*reason|failure reason).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern TRANSACTION_PATTERN = Pattern.compile(
        ".*(transaction|txn|txnid|txn_id|transaction_id).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern LOG_PATTERN = Pattern.compile(
        ".*(log|error log|search log|find.*log|show.*log).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern CODE_PATTERN = Pattern.compile(
        ".*(code|source|implementation|how.*work|show.*code|find.*code).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern QUERY_PATTERN = Pattern.compile(
        ".*(query|search|find|show|get|list|fetch|select).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern SCHEMA_PATTERN = Pattern.compile(
        ".*(schema|structure|table|column|database.*structure).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    /**
     * Process a chat message and route it to the appropriate service
     */
    public ChatResponse processMessage(ChatRequest request) {
        String message = request.getMessage();
        String sessionId = request.getSessionId();
        
        // Get or create session
        sessionId = chatSessionService.getOrCreateSession(sessionId);
        
        // Add user message to history
        chatSessionService.addMessage(sessionId, "user", message, null);
        
        try {
            // Get conversation context for follow-up questions
            String context = chatSessionService.getContextString(sessionId, 5);
            
            // Determine action type based on message content
            String actionType = determineActionType(message, context, request.getMetadata());
            
            ChatResponse response = switch (actionType) {
                case "rca" -> handleRcaRequest(message, context, request.getMetadata(), sessionId);
                case "query" -> handleQueryRequest(message, context, sessionId);
                case "log_search" -> handleLogSearchRequest(message, context, sessionId);
                case "code_search" -> handleCodeSearchRequest(message, context, sessionId);
                case "schema" -> handleSchemaRequest(sessionId);
                case "analyze" -> handleAnalysisRequest(message, context, sessionId);
                default -> handleGeneralQuery(message, context, sessionId);
            };
            
            response.setSessionId(sessionId);
            response.setActionType(actionType);
            
            // Add assistant response to history
            chatSessionService.addMessage(sessionId, "assistant", response.getResponse(), actionType);
            
            return response;
        } catch (Exception e) {
            log.error("Error processing chat message", e);
            ChatResponse errorResponse = new ChatResponse();
            errorResponse.setResult("error");
            errorResponse.setError("Failed to process your request: " + e.getMessage());
            errorResponse.setSessionId(sessionId);
            return errorResponse;
        }
    }
    
    /**
     * Determine the type of action based on message content
     */
    private String determineActionType(String message, String context, Map<String, Object> metadata) {
        String lowerMessage = message.toLowerCase();
        
        // Check for RCA requests
        if (RCA_PATTERN.matcher(message).matches() || 
            (TRANSACTION_PATTERN.matcher(message).matches() && 
             (lowerMessage.contains("fail") || lowerMessage.contains("error") || lowerMessage.contains("why")))) {
            return "rca";
        }
        
        // Check for log search
        if (LOG_PATTERN.matcher(message).matches()) {
            return "log_search";
        }
        
        // Check for code search
        if (CODE_PATTERN.matcher(message).matches()) {
            return "code_search";
        }
        
        // Check for schema request
        if (SCHEMA_PATTERN.matcher(message).matches()) {
            return "schema";
        }
        
        // Check for analysis request
        if (lowerMessage.contains("analyze") || lowerMessage.contains("insight") || 
            lowerMessage.contains("trend") || lowerMessage.contains("pattern")) {
            return "analyze";
        }
        
        // Default to query for database queries
        if (QUERY_PATTERN.matcher(message).matches()) {
            return "query";
        }
        
        // If context exists and message is short, it might be a follow-up
        if (!context.isEmpty() && message.split("\\s+").length < 10) {
            // Use LLM to determine if it's a follow-up to previous query
            return "query"; // Default to query for follow-ups
        }
        
        return "general";
    }
    
    /**
     * Handle RCA requests
     */
    private ChatResponse handleRcaRequest(String message, String context, Map<String, Object> metadata, String sessionId) {
        try {
            // Extract transaction ID from message or metadata
            String transactionId = extractTransactionId(message, metadata);
            
            if (transactionId == null || transactionId.isEmpty()) {
                ChatResponse response = new ChatResponse();
                response.setResult("success");
                response.setResponse("I can help you perform Root Cause Analysis (RCA) for a transaction. " +
                    "Please provide a transaction ID. For example: 'Find RCA for transaction TXN20240101123456'");
                return response;
            }
            
            // Build RCA request
            RcaRequest rcaRequest = new RcaRequest();
            rcaRequest.setTransactionId(transactionId);
            rcaRequest.setPrompt(message + (context.isEmpty() ? "" : "\n\nContext: " + context));
            rcaRequest.setMaxIterations(3);
            rcaRequest.setIncludeCode(true);
            rcaRequest.setIncludeLogs(true);
            rcaRequest.setIncludeConfigs(true);
            
            // Perform RCA
            RcaResponse rcaResponse = rcaOrchestrationService.performRca(rcaRequest);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            response.setResponse(rcaResponse.getRcaAnalysis() != null ? 
                rcaResponse.getRcaAnalysis() : 
                "RCA analysis completed. Please check the detailed results.");
            response.setData(rcaResponse);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling RCA request", e);
            throw new RuntimeException("Failed to perform RCA: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle database query requests
     */
    private ChatResponse handleQueryRequest(String message, String context, String sessionId) {
        try {
            // Combine message with context for better understanding
            String fullPrompt = context.isEmpty() ? message : context + "\n\nUser: " + message;
            
            List<Map<String, Object>> results = databaseQueryService.executeQuery(fullPrompt);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            
            if (results.isEmpty()) {
                response.setResponse("I couldn't find any data matching your query. Please try rephrasing your question.");
            } else {
                response.setResponse(String.format("Found %d result(s). Here are the details:", results.size()));
            }
            
            response.setData(results);
            return response;
        } catch (Exception e) {
            log.error("Error handling query request", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("Failed to execute query: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle log search requests
     */
    private ChatResponse handleLogSearchRequest(String message, String context, String sessionId) {
        try {
            // Extract search parameters from message
            String query = message;
            String level = extractLogLevel(message);
            String service = extractService(message);
            
            List<LogEntry> logs = logService.fetchLogs(query, level, service, null, null, 50);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            
            if (logs.isEmpty()) {
                response.setResponse("No logs found matching your search criteria.");
            } else {
                response.setResponse(String.format("Found %d log entries matching your search.", logs.size()));
            }
            
            Map<String, Object> logData = new HashMap<>();
            logData.put("logs", logs);
            logData.put("count", logs.size());
            logData.put("summary", logService.getLogSummary(logs));
            response.setData(logData);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling log search request", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("Failed to search logs: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle code search requests
     */
    private ChatResponse handleCodeSearchRequest(String message, String context, String sessionId) {
        try {
            String codeContext = vectorDatabaseService.getConciseCodeContext(message, 10);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            response.setResponse("Here are the relevant code snippets I found:");
            response.setData(codeContext);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling code search request", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("Failed to search code: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle schema requests
     */
    private ChatResponse handleSchemaRequest(String sessionId) {
        try {
            String schemaDescription = schemaDiscoveryService.getSchemaDescription();
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            response.setResponse("Here is the database schema information:");
            response.setData(schemaDescription);
            return response;
        } catch (Exception e) {
            log.error("Error handling schema request", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("Failed to get schema: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle analysis requests
     */
    private ChatResponse handleAnalysisRequest(String message, String context, String sessionId) {
        try {
            // For analysis, we might need to combine query + LLM analysis
            String analysis = llmService.analyzeData(message, 
                "Analyze this request and provide insights: " + message);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            response.setResponse(analysis);
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling analysis request", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("Failed to perform analysis: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle general queries (fallback)
     */
    private ChatResponse handleGeneralQuery(String message, String context, String sessionId) {
        try {
            // Try to understand the intent using LLM
            String fullPrompt = context.isEmpty() ? 
                "User asked: " + message + "\n\nWhat should I do? Provide a helpful response." :
                context + "\n\nUser: " + message + "\n\nProvide a helpful response based on the context.";
            
            String llmResponse = llmService.generateResponse(fullPrompt);
            
            ChatResponse response = new ChatResponse();
            response.setResult("success");
            response.setResponse(llmResponse);
            return response;
        } catch (Exception e) {
            log.error("Error handling general query", e);
            ChatResponse response = new ChatResponse();
            response.setResult("error");
            response.setError("I'm not sure how to help with that. Please try rephrasing your question.");
            return response;
        }
    }
    
    /**
     * Extract transaction ID from message or metadata
     */
    private String extractTransactionId(String message, Map<String, Object> metadata) {
        // Check metadata first
        if (metadata != null && metadata.containsKey("transactionId")) {
            return metadata.get("transactionId").toString();
        }
        
        // Try to extract from message using regex
        Pattern txnPattern = Pattern.compile("(?:txn|transaction)[_\\s]*[id]*[:\\s]*([A-Z0-9]+)", Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher matcher = txnPattern.matcher(message);
        if (matcher.find()) {
            return matcher.group(1);
        }
        
        // Try to find any uppercase alphanumeric string that looks like a transaction ID
        Pattern idPattern = Pattern.compile("\\b([A-Z]{3,}[0-9]{8,})\\b");
        matcher = idPattern.matcher(message);
        if (matcher.find()) {
            return matcher.group(1);
        }
        
        return null;
    }
    
    /**
     * Extract log level from message
     */
    private String extractLogLevel(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("error")) return "ERROR";
        if (lower.contains("warn")) return "WARN";
        if (lower.contains("info")) return "INFO";
        if (lower.contains("debug")) return "DEBUG";
        return null;
    }
    
    /**
     * Extract service name from message
     */
    private String extractService(String message) {
        String lower = message.toLowerCase();
        if (lower.contains("payment")) return "payment-service";
        if (lower.contains("gateway")) return "gateway-service";
        if (lower.contains("routing")) return "routing-service";
        return null;
    }
}

