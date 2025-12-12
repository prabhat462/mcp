package com.hackathon.mcpserver.controller;

import com.hackathon.mcpserver.model.DevOpsRequest;
import com.hackathon.mcpserver.model.DevOpsResponse;
import com.hackathon.mcpserver.model.McpResponse;
import com.hackathon.mcpserver.service.DevOpsOrchestrationService;
import com.hackathon.mcpserver.service.DevOpsAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/devops")
@RequiredArgsConstructor
@Slf4j
public class DevOpsController {

    private final DevOpsOrchestrationService devOpsOrchestrationService;
    private final DevOpsAnalysisService devOpsAnalysisService;

    /**
     * Main chat endpoint for DevOps persona
     * Accepts merchantId and user query, routes intelligently based on context
     * 
     * @param request DevOpsRequest with merchantId and query
     * @return DevOpsResponse with analysis and recommendations
     */
    @PostMapping("/chat")
    public ResponseEntity<DevOpsResponse> chat(@RequestBody DevOpsRequest request) {
        try {
            log.info("DevOps chat request received: merchantId={}, query={}", 
                request.getMerchantId(), 
                request.getQuery() != null ? request.getQuery().substring(0, Math.min(100, request.getQuery().length())) : "null");
            
            DevOpsResponse response = devOpsOrchestrationService.processQuery(request);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing DevOps chat request", e);
            DevOpsResponse errorResponse = new DevOpsResponse();
            errorResponse.setResult("error");
            errorResponse.setError("Failed to process your query: " + e.getMessage());
            errorResponse.setMerchantId(request.getMerchantId());
            errorResponse.setSessionId(request.getSessionId());
            return ResponseEntity.ok(errorResponse);
        }
    }

    /**
     * Analyze TPS requirements for a merchant during sale season
     * 
     * @param merchantId Merchant ID
     * @param saleSeasonMultiplier Optional multiplier for sale season (default: 4)
     * @return TPS analysis with scaling recommendations
     */
    @GetMapping("/tps-analysis/{merchantId}")
    public ResponseEntity<McpResponse> analyzeTPS(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer saleSeasonMultiplier) {
        try {
            log.info("TPS analysis requested for merchant: {}, multiplier: {}", merchantId, saleSeasonMultiplier);
            
            Map<String, Object> analysis = devOpsAnalysisService.analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing TPS for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Get scaling recommendations for a merchant
     * 
     * @param merchantId Merchant ID
     * @param saleSeasonMultiplier Optional multiplier for sale season (default: 4)
     * @return Scaling recommendations with infrastructure requirements
     */
    @GetMapping("/scaling-recommendations/{merchantId}")
    public ResponseEntity<McpResponse> getScalingRecommendations(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer saleSeasonMultiplier) {
        try {
            log.info("Scaling recommendations requested for merchant: {}, multiplier: {}", merchantId, saleSeasonMultiplier);
            
            Map<String, Object> recommendations = devOpsAnalysisService.getScalingRecommendations(merchantId, saleSeasonMultiplier);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(recommendations);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error getting scaling recommendations for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Get cost estimate for scaling infrastructure
     * 
     * @param merchantId Merchant ID
     * @param saleSeasonMultiplier Optional multiplier for sale season (default: 4)
     * @return Cost analysis with AWS pricing breakdown
     */
    @GetMapping("/cost-estimate/{merchantId}")
    public ResponseEntity<McpResponse> getCostEstimate(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer saleSeasonMultiplier) {
        try {
            log.info("Cost estimate requested for merchant: {}, multiplier: {}", merchantId, saleSeasonMultiplier);
            
            Map<String, Object> costAnalysis = devOpsAnalysisService.getCostEstimate(merchantId, saleSeasonMultiplier);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(costAnalysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error getting cost estimate for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Get transaction path analysis
     * 
     * @param merchantId Merchant ID
     * @return Transaction path analysis with service dependencies
     */
    @GetMapping("/transaction-paths/{merchantId}")
    public ResponseEntity<McpResponse> getTransactionPaths(@PathVariable String merchantId) {
        try {
            log.info("Transaction path analysis requested for merchant: {}", merchantId);
            
            Map<String, Object> analysis = devOpsAnalysisService.getTransactionPathAnalysis(merchantId);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing transaction paths for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Get comprehensive infrastructure analysis dashboard
     * Combines TPS, scaling, cost, and transaction path analysis
     * 
     * @param merchantId Merchant ID
     * @param saleSeasonMultiplier Optional multiplier for sale season (default: 4)
     * @return Comprehensive dashboard with all metrics
     */
    @GetMapping("/dashboard/{merchantId}")
    public ResponseEntity<McpResponse> getDashboard(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer saleSeasonMultiplier) {
        try {
            log.info("Dashboard requested for merchant: {}, multiplier: {}", merchantId, saleSeasonMultiplier);
            
            Map<String, Object> dashboard = new HashMap<>();
            
            // Get comprehensive TPS analysis
            Map<String, Object> tpsAnalysis = devOpsAnalysisService.analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
            dashboard.put("tpsAnalysis", tpsAnalysis);
            
            // Get transaction paths
            Map<String, Object> transactionPaths = devOpsAnalysisService.getTransactionPathAnalysis(merchantId);
            dashboard.put("transactionPaths", transactionPaths);
            
            // Get cost analysis
            Map<String, Object> costAnalysis = devOpsAnalysisService.getCostEstimate(merchantId, saleSeasonMultiplier);
            dashboard.put("costAnalysis", costAnalysis);
            
            dashboard.put("merchantId", merchantId);
            dashboard.put("saleSeasonMultiplier", saleSeasonMultiplier != null ? saleSeasonMultiplier : 4);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(dashboard);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error generating dashboard for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "DevOps Controller");
        return ResponseEntity.ok(health);
    }
}

