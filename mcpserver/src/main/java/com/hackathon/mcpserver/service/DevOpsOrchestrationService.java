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
public class DevOpsOrchestrationService {
    
    private final DevOpsAnalysisService devOpsAnalysisService;
    private final LLMService llmService;
    private final ChatSessionService chatSessionService;
    
    // Patterns to identify DevOps-specific requests
    private static final Pattern TPS_PATTERN = Pattern.compile(
        ".*(tps|transaction.*per.*second|throughput|load|traffic|volume).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern SCALING_PATTERN = Pattern.compile(
        ".*(scale|scaling|capacity|instance|infrastructure|resources|compute).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern COST_PATTERN = Pattern.compile(
        ".*(cost|price|budget|expense|spend|aws.*cost|infrastructure.*cost).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern SALE_SEASON_PATTERN = Pattern.compile(
        ".*(sale|season|peak|black.*friday|holiday|festival|surge|spike).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern TRANSACTION_PATH_PATTERN = Pattern.compile(
        ".*(path|flow|transaction.*path|service.*flow|architecture|services).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    private static final Pattern AWS_PATTERN = Pattern.compile(
        ".*(aws|amazon|ec2|eks|lambda|rds|elasticache|autoscaling|load.*balancer).*", 
        Pattern.CASE_INSENSITIVE
    );
    
    /**
     * Process a DevOps query and route it to the appropriate service
     */
    public DevOpsResponse processQuery(DevOpsRequest request) {
        String merchantId = request.getMerchantId();
        String query = request.getQuery();
        String sessionId = request.getSessionId();
        Integer saleSeasonMultiplier = request.getSaleSeasonMultiplier();
        
        if (merchantId == null || merchantId.isEmpty()) {
            DevOpsResponse errorResponse = new DevOpsResponse();
            errorResponse.setResult("error");
            errorResponse.setError("merchantId is required");
            return errorResponse;
        }
        
        // Get or create session with merchant context
        String sessionKey = "devops_" + merchantId + "_" + (sessionId != null ? sessionId : "default");
        sessionId = chatSessionService.getOrCreateSession(sessionKey);
        
        // Add user message to history
        chatSessionService.addMessage(sessionId, "user", query, null);
        
        try {
            // Get conversation context
            String context = chatSessionService.getContextString(sessionId, 5);
            
            // Determine action type based on query content
            String actionType = determineActionType(query, context);
            
            // Extract sale season multiplier if mentioned
            if (saleSeasonMultiplier == null) {
                saleSeasonMultiplier = extractMultiplier(query);
            }
            
            DevOpsResponse response = switch (actionType) {
                case "tps_analysis" -> handleTPSAnalysis(merchantId, query, saleSeasonMultiplier, context, sessionId);
                case "scaling_recommendation" -> handleScalingRecommendation(merchantId, query, saleSeasonMultiplier, context, sessionId);
                case "cost_analysis" -> handleCostAnalysis(merchantId, query, saleSeasonMultiplier, context, sessionId);
                case "transaction_path_analysis" -> handleTransactionPathAnalysis(merchantId, query, context, sessionId);
                case "aws_architect_recommendation" -> handleAWSArchitectRecommendation(merchantId, query, saleSeasonMultiplier, context, sessionId);
                default -> handleGeneralQuery(merchantId, query, saleSeasonMultiplier, context, sessionId);
            };
            
            response.setMerchantId(merchantId);
            response.setSessionId(sessionId);
            response.setActionType(actionType);
            
            // Add assistant response to history
            chatSessionService.addMessage(sessionId, "assistant", response.getResponse(), actionType);
            
            return response;
        } catch (Exception e) {
            log.error("Error processing DevOps query for merchant: " + merchantId, e);
            DevOpsResponse errorResponse = new DevOpsResponse();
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
        
        // Check for AWS architect recommendation
        if (AWS_PATTERN.matcher(query).matches() && 
            (lowerQuery.contains("recommend") || lowerQuery.contains("suggest") || 
             lowerQuery.contains("architect") || lowerQuery.contains("design"))) {
            return "aws_architect_recommendation";
        }
        
        // Check for transaction path analysis
        if (TRANSACTION_PATH_PATTERN.matcher(query).matches()) {
            return "transaction_path_analysis";
        }
        
        // Check for cost analysis
        if (COST_PATTERN.matcher(query).matches()) {
            return "cost_analysis";
        }
        
        // Check for scaling recommendation
        if (SCALING_PATTERN.matcher(query).matches() || SALE_SEASON_PATTERN.matcher(query).matches()) {
            return "scaling_recommendation";
        }
        
        // Check for TPS analysis
        if (TPS_PATTERN.matcher(query).matches() || SALE_SEASON_PATTERN.matcher(query).matches()) {
            return "tps_analysis";
        }
        
        return "general";
    }
    
    /**
     * Handle TPS analysis
     */
    private DevOpsResponse handleTPSAnalysis(String merchantId, String query, Integer saleSeasonMultiplier,
                                             String context, String sessionId) {
        try {
            Map<String, Object> analysis = devOpsAnalysisService.analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            
            StringBuilder responseText = new StringBuilder();
            responseText.append("TPS Analysis for Merchant: ").append(merchantId).append("\n\n");
            responseText.append("Current Total TPS: ").append(analysis.get("currentTotalTPS")).append("\n");
            responseText.append("Projected Peak TPS (Sale Season): ").append(analysis.get("projectedPeakTPS")).append("\n");
            responseText.append("Sale Season Multiplier: ").append(analysis.get("saleSeasonMultiplier")).append("x\n\n");
            responseText.append("Detailed analysis and recommendations are available in the data section.");
            
            response.setResponse(responseText.toString());
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling TPS analysis", e);
            throw new RuntimeException("Failed to analyze TPS requirements: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle scaling recommendation
     */
    private DevOpsResponse handleScalingRecommendation(String merchantId, String query, Integer saleSeasonMultiplier,
                                                      String context, String sessionId) {
        try {
            Map<String, Object> analysis = devOpsAnalysisService.getScalingRecommendations(merchantId, saleSeasonMultiplier);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            
            Map<String, Object> scalingRequirements = (Map<String, Object>) analysis.get("scalingRequirements");
            
            StringBuilder responseText = new StringBuilder();
            responseText.append("Scaling Recommendations for Merchant: ").append(merchantId).append("\n\n");
            responseText.append("Services Requiring Scaling: ").append(scalingRequirements.get("servicesNeedingScaling")).append("\n");
            responseText.append("Total Additional Instances Needed: ").append(scalingRequirements.get("totalAdditionalInstances")).append("\n\n");
            responseText.append("Detailed scaling requirements and AWS architect recommendations are available in the data section.");
            
            response.setResponse(responseText.toString());
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling scaling recommendation", e);
            throw new RuntimeException("Failed to generate scaling recommendations: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle cost analysis
     */
    private DevOpsResponse handleCostAnalysis(String merchantId, String query, Integer saleSeasonMultiplier,
                                             String context, String sessionId) {
        try {
            Map<String, Object> costAnalysis = devOpsAnalysisService.getCostEstimate(merchantId, saleSeasonMultiplier);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            
            StringBuilder responseText = new StringBuilder();
            responseText.append("AWS Cost Analysis for Merchant: ").append(merchantId).append("\n\n");
            responseText.append("Current Monthly Cost: $").append(costAnalysis.get("currentMonthlyCost")).append("\n");
            responseText.append("Projected Monthly Cost (Sale Season): $").append(costAnalysis.get("projectedMonthlyCost")).append("\n");
            responseText.append("Additional Monthly Cost: $").append(costAnalysis.get("additionalMonthlyCost")).append("\n");
            responseText.append("Cost Increase: ").append(costAnalysis.get("costIncreasePercentage")).append("%\n\n");
            responseText.append("Detailed cost breakdown by service is available in the data section.");
            
            response.setResponse(responseText.toString());
            response.setData(costAnalysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling cost analysis", e);
            throw new RuntimeException("Failed to analyze costs: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle transaction path analysis
     */
    private DevOpsResponse handleTransactionPathAnalysis(String merchantId, String query,
                                                        String context, String sessionId) {
        try {
            Map<String, Object> analysis = devOpsAnalysisService.getTransactionPathAnalysis(merchantId);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> transactionPaths = (List<Map<String, Object>>) analysis.get("transactionPaths");
            
            StringBuilder responseText = new StringBuilder();
            responseText.append("Transaction Path Analysis for Merchant: ").append(merchantId).append("\n\n");
            responseText.append("Identified ").append(transactionPaths.size()).append(" transaction paths:\n");
            for (Map<String, Object> path : transactionPaths) {
                responseText.append("- ").append(path.get("pathName")).append("\n");
            }
            responseText.append("\nDetailed service information for each path is available in the data section.");
            
            response.setResponse(responseText.toString());
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling transaction path analysis", e);
            throw new RuntimeException("Failed to analyze transaction paths: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle AWS architect recommendation
     */
    private DevOpsResponse handleAWSArchitectRecommendation(String merchantId, String query, Integer saleSeasonMultiplier,
                                                           String context, String sessionId) {
        try {
            Map<String, Object> analysis = devOpsAnalysisService.analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            
            String recommendations = (String) analysis.get("recommendations");
            
            response.setResponse(recommendations != null ? recommendations : 
                "AWS architect recommendations generated. Check the detailed recommendations in the data section.");
            response.setData(analysis);
            
            return response;
        } catch (Exception e) {
            log.error("Error handling AWS architect recommendation", e);
            throw new RuntimeException("Failed to generate AWS architect recommendations: " + e.getMessage(), e);
        }
    }
    
    /**
     * Handle general query
     */
    private DevOpsResponse handleGeneralQuery(String merchantId, String query, Integer saleSeasonMultiplier,
                                             String context, String sessionId) {
        try {
            // Use LLM to understand and respond, but first get infrastructure context
            Map<String, Object> analysis = devOpsAnalysisService.analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
            
            String fullPrompt = String.format(
                "As a DevOps engineer and AWS Solutions Architect for merchant %s, answer the following question:\n\n%s\n\n" +
                "Context: %s\n\n" +
                "Infrastructure Context:\n%s\n\n" +
                "Provide a helpful response focusing on TPS requirements, scaling, infrastructure costs, and AWS best practices.",
                merchantId, query, context, analysis.toString()
            );
            
            String llmResponse = llmService.generateResponse(fullPrompt);
            
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("success");
            response.setResponse(llmResponse);
            response.setData(analysis);
            return response;
        } catch (Exception e) {
            log.error("Error handling general query", e);
            DevOpsResponse response = new DevOpsResponse();
            response.setResult("error");
            response.setError("I'm not sure how to help with that. Please try rephrasing your question.");
            return response;
        }
    }
    
    /**
     * Extract sale season multiplier from query
     */
    private Integer extractMultiplier(String query) {
        Pattern pattern = Pattern.compile("(\\d+)\\s*(?:x|times|\\*)\\s*(?:sale|season|peak|traffic|load)", 
                                         Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher matcher = pattern.matcher(query);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        
        // Default to 4x for sale season if not specified
        return 4;
    }
}

