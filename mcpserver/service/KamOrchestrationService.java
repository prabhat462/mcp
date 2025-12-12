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
public class KamOrchestrationService {
    
    private final DatabaseQueryService databaseQueryService;
    private final KamAnalysisService kamAnalysisService;
    private final LLMService llmService;
    private final ChatSessionService chatSessionService;
    private final VectorDatabaseService vectorDatabaseService;
    private final LogService logService;
    
    // Patterns to identify KAM-specific requests
    private static final Pattern SUCCESS_RATE_PATTERN = Pattern.compile(
        ".*(success rate|sr|success.*rate|success.*percentage|success.*ratio).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern MARGIN_PATTERN = Pattern.compile(
        ".*(margin|profit|revenue|fee|commission|earnings).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern DECLINE_PATTERN = Pattern.compile(
        ".*(decline|decrease|drop|down|falling|going down|why.*down|why.*decline|why.*decrease).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern CONFIG_PATTERN = Pattern.compile(
        ".*(config|configuration|setting|recommend|suggest|improve|optimize|change).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern TREND_PATTERN = Pattern.compile(
        ".*(trend|pattern|over time|history|timeline|graph|chart).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern GATEWAY_PATTERN = Pattern.compile(
        ".*(gateway|payment.*gateway|pg|payment.*method).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern FAILURE_PATTERN = Pattern.compile(
        ".*(failure|fail|error|issue|problem|why.*fail).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    /**
     * Process a KAM query and route it to the appropriate service
     */
    public KamResponse processQuery(KamRequest request) {
        String merchantId = request.getMerchantId();
        String query = request.getQuery();
        String sessionId = request.getSessionId();
        
        if (merchantId == null || merchantId.isEmpty()) {
            KamResponse errorResponse = new KamResponse();
            errorResponse.setResult("error");
            errorResponse.setError("merchantId is required");
            return errorResponse;
        }
        
        // Get or create session with merchant context
        String sessionKey = merchantId + "_" + (sessionId != null ? sessionId : "default");
        sessionId = chatSessionService.getOrCreateSession(sessionKey);
        
        // Add user message to history
        chatSessionService.addMessage(sessionId, "user", query, null);
        
        try {
            // Get conversation context
            String context = chatSessionService.getContextString(sessionId, 5);
            
            // Determine action type based on query content
            String actionType = determineActionType(query, context);
            
            // Extract days parameter if mentioned
            Integer days = extractDays(query);
            
            KamResponse response = switch (actionType) {
                case "success_rate_analysis" -> handleSuccessRateAnalysis(merchantId, query, days, context, sessionId);
                case "margin_analysis" -> handleMarginAnalysis(merchantId, query, days, context, sessionId);
                case "sr_decline_analysis" -> handleSuccessRateDecline(merchantId, query, days, context, sessionId);
                case "config_recommendation" -> handleConfigRecommendation(merchantId, query, context, sessionId);
                case "gateway_analysis" -> handleGatewayAnalysis(merchantId, query, days, context, sessionId);
                case "failure_analysis" -> handleFailureAnalysis(merchantId, query, days, context, sessionId);
                case "query" -> handleDatabaseQuery(merchantId, query, context, sessionId);
                default -> handleGeneralQuery(merchantId, query, context, sessionId);
            };
            
            response.setMerchantId(merchantId);
            response.setSessionId(sessionId);
            response.setActionType(actionType);
            
            // Add assistant response to history
            chatSessionService.addMessage(sessionId, "assistant", response.getResponse(), actionType);
            
            return response;
        } catch (Exception e) {
            log.error("Error processing KAM query for merchant: " + merchantId, e);
            KamResponse errorResponse = new KamResponse();
            errorResponse.setResult("error");
            errorResponse.setError("Failed to process your query: " + e.getMessage());
            errorResponse.setMerchantId(merchantId);
            errorResponse.setSessionId(sessionId);
            return errorResponse;
        }
    }
    
    /**
     * Determine the type of action based on query content
     */
    private String determineActionType(String query, String context) {
        String lowerQuery = query.toLowerCase();
        
        // Check for success rate decline analysis
        if ((SUCCESS_RATE_PATTERN.matcher(query).matches() || DECLINE_PATTERN.matcher(query).matches()) &&
            (lowerQuery.contains("decline") || lowerQuery.contains("decrease") || lowerQuery.contains("down") ||
             lowerQuery.contains("why") || lowerQuery.contains("reason"))) {
            return "sr_decline_analysis";
        }
        
        // Check for success rate analysis
        if (SUCCESS_RATE_PATTERN.matcher(query).matches()) {
            return "success_rate_analysis";
        }
        
        // Check for margin analysis
        if (MARGIN_PATTERN.matcher(query).matches()) {
            return "margin_analysis";
        }
        
        // Check for config recommendations
        if (CONFIG_PATTERN.matcher(query).matches() && 
            (lowerQuery.contains("success") || lowerQuery.contains("improve") || lowerQuery.contains("optimize"))) {
            return "config_recommendation";
        }
        
        // Check for gateway analysis
        if (GATEWAY_PATTERN.matcher(query).matches()) {
            return "gateway_analysis";
        }
        
        // Check for failure analysis
        if (FAILURE_PATTERN.matcher(query).matches()) {
            return "failure_analysis";
        }
        
        // Check for database query
        if (lowerQuery.contains("show") || lowerQuery.contains("list") || lowerQuery.contains("get") ||
            lowerQuery.contains("find") || lowerQuery.contains("query")) {
            return "query";
        }
        
        return "general";
    }
    
    /**
     * Handle success rate analysis
     */
    private KamResponse handleSuccessRateAnalysis(String merchantId, String query, Integer days, 
                                                   String context, String sessionId) {
        try {
            Map<String, Object> analysis = kamAnalysisService.analyzeSuccessRate(merchantId, days);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(
                analysis.containsKey("insights") ? 
                analysis.get("insights").toString() : 
                "Success rate analysis completed. Check the detailed metrics in the data section."
            );
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling success rate analysis", e);
            throw new RuntimeException("Failed to analyze success rate: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle margin analysis
     */
    private KamResponse handleMarginAnalysis(String merchantId, String query, Integer days,
                                            String context, String sessionId) {
        try {
            Map<String, Object> analysis = kamAnalysisService.analyzeMargins(merchantId, days);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(
                analysis.containsKey("insights") ? 
                analysis.get("insights").toString() : 
                "Margin analysis completed. Check the detailed metrics in the data section."
            );
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling margin analysis", e);
            throw new RuntimeException("Failed to analyze margins: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle success rate decline analysis
     */
    private KamResponse handleSuccessRateDecline(String merchantId, String query, Integer days,
                                                 String context, String sessionId) {
        try {
            Map<String, Object> analysis = kamAnalysisService.analyzeSuccessRateDecline(merchantId, days);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(
                analysis.containsKey("recommendations") ? 
                analysis.get("recommendations").toString() : 
                "Success rate decline analysis completed. Check the detailed comparison and recommendations in the data section."
            );
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling success rate decline analysis", e);
            throw new RuntimeException("Failed to analyze decline: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle config recommendation
     */
    private KamResponse handleConfigRecommendation(String merchantId, String query,
                                                   String context, String sessionId) {
        try {
            Map<String, Object> recommendations = kamAnalysisService.generateConfigRecommendations(merchantId);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(
                recommendations.containsKey("recommendations") ? 
                recommendations.get("recommendations").toString() : 
                "Configuration recommendations generated. Check the detailed recommendations in the data section."
            );
            response.setData(recommendations);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling config recommendation", e);
            throw new RuntimeException("Failed to generate recommendations: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle gateway analysis
     */
    private KamResponse handleGatewayAnalysis(String merchantId, String query, Integer days,
                                              String context, String sessionId) {
        try {
            // Get gateway performance metrics
            Map<String, Object> srAnalysis = kamAnalysisService.analyzeSuccessRate(merchantId, days);
            Map<String, Object> marginAnalysis = kamAnalysisService.analyzeMargins(merchantId, days);
            
            Map<String, Object> gatewayData = new HashMap<>();
            if (srAnalysis.containsKey("metrics")) {
                Map<String, Object> metrics = (Map<String, Object>) srAnalysis.get("metrics");
                if (metrics.containsKey("gatewayMetrics")) {
                    gatewayData.put("successRateMetrics", metrics.get("gatewayMetrics"));
                }
            }
            if (marginAnalysis.containsKey("metrics")) {
                Map<String, Object> metrics = (Map<String, Object>) marginAnalysis.get("metrics");
                if (metrics.containsKey("gatewayMargins")) {
                    gatewayData.put("marginMetrics", metrics.get("gatewayMargins"));
                }
            }
            
            // Generate insights
            String insights = generateGatewayInsights(gatewayData);
            gatewayData.put("insights", insights);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(insights);
            response.setData(gatewayData);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling gateway analysis", e);
            throw new RuntimeException("Failed to analyze gateways: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle failure analysis
     */
    private KamResponse handleFailureAnalysis(String merchantId, String query, Integer days,
                                             String context, String sessionId) {
        try {
            Map<String, Object> srAnalysis = kamAnalysisService.analyzeSuccessRate(merchantId, days);
            
            Map<String, Object> failureData = new HashMap<>();
            if (srAnalysis.containsKey("metrics")) {
                Map<String, Object> metrics = (Map<String, Object>) srAnalysis.get("metrics");
                failureData.put("failureReasons", metrics.get("failureReasons"));
                failureData.put("totalFailed", metrics.get("failedTransactions"));
            }
            
            // Generate insights
            String insights = generateFailureInsights(failureData);
            failureData.put("insights", insights);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(insights);
            response.setData(failureData);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling failure analysis", e);
            throw new RuntimeException("Failed to analyze failures: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle database query
     */
    private KamResponse handleDatabaseQuery(String merchantId, String query, String context, String sessionId) {
        try {
            // Add merchant context to query
            String merchantContextQuery = query + " for merchant " + merchantId;
            String fullPrompt = context.isEmpty() ? merchantContextQuery : context + "\n\nUser: " + merchantContextQuery;
            
            List<Map<String, Object>> results = databaseQueryService.executeQuery(fullPrompt);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            
            if (results.isEmpty()) {
                response.setResponse("I couldn't find any data matching your query for merchant " + merchantId + 
                    ". Please try rephrasing your question.");
            } else {
                response.setResponse(String.format("Found %d result(s) for merchant %s:", results.size(), merchantId));
            }
            
            response.setData(results);
            return response;
        } catch (Exception e) {
            log.error("Error handling database query", e);
            KamResponse response = new KamResponse();
            response.setResult("error");
            response.setError("Failed to execute query: " + e.getMessage());
            return response;
        }
    }
    
    /**
     * Handle general query
     */
    private KamResponse handleGeneralQuery(String merchantId, String query, String context, String sessionId) {
        try {
            // Use LLM to understand and respond
            String fullPrompt = String.format(
                "As a Key Account Manager for merchant %s, answer the following question:\n\n%s\n\n" +
                "Context: %s\n\n" +
                "Provide a helpful response focusing on merchant success rates, margins, and optimization opportunities.",
                merchantId, query, context
            );
            
            String llmResponse = llmService.generateResponse(fullPrompt);
            
            KamResponse response = new KamResponse();
            response.setResult("success");
            response.setResponse(llmResponse);
            return response;
        } catch (Exception e) {
            log.error("Error handling general query", e);
            KamResponse response = new KamResponse();
            response.setResult("error");
            response.setError("I'm not sure how to help with that. Please try rephrasing your question.");
            return response;
        }
    }
    
    /**
     * Extract number of days from query
     */
    private Integer extractDays(String query) {
        Pattern pattern = Pattern.compile("(?:last|past|recent|previous)\\s+(\\d+)\\s+(?:day|days|week|weeks|month|months)", 
                                         Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher matcher = pattern.matcher(query);
        if (matcher.find()) {
            int number = Integer.parseInt(matcher.group(1));
            if (query.toLowerCase().contains("week")) {
                return number * 7;
            } else if (query.toLowerCase().contains("month")) {
                return number * 30;
            }
            return number;
        }
        
        // Default to 30 days if not specified
        return 30;
    }
    
    /**
     * Generate gateway insights
     */
    private String generateGatewayInsights(Map<String, Object> gatewayData) {
        try {
            String prompt = String.format(
                "As a Key Account Manager, analyze the following gateway performance data and provide insights:\n\n%s\n\n" +
                "Focus on:\n" +
                "1. Best performing gateways\n" +
                "2. Gateways needing attention\n" +
                "3. Recommendations for gateway routing optimization",
                gatewayData.toString()
            );
            
            return llmService.generateResponse(prompt);
        } catch (Exception e) {
            log.error("Error generating gateway insights", e);
            return "Unable to generate gateway insights at this time.";
        }
    }
    
    /**
     * Generate failure insights
     */
    private String generateFailureInsights(Map<String, Object> failureData) {
        try {
            String prompt = String.format(
                "As a Key Account Manager, analyze the following failure data and provide insights:\n\n%s\n\n" +
                "Focus on:\n" +
                "1. Top failure reasons\n" +
                "2. Impact of each failure reason\n" +
                "3. Recommendations to reduce failures",
                failureData.toString()
            );
            
            return llmService.generateResponse(prompt);
        } catch (Exception e) {
            log.error("Error generating failure insights", e);
            return "Unable to generate failure insights at this time.";
        }
    }
}

