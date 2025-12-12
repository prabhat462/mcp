package com.hackathon.mcpserver.controller;

import com.hackathon.mcpserver.model.KamRequest;
import com.hackathon.mcpserver.model.KamResponse;
import com.hackathon.mcpserver.model.McpResponse;
import com.hackathon.mcpserver.service.KamOrchestrationService;
import com.hackathon.mcpserver.service.KamAnalysisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/kam")
@RequiredArgsConstructor
@Slf4j
public class KamController {

    private final KamOrchestrationService kamOrchestrationService;
    private final KamAnalysisService kamAnalysisService;

    /**
     * Main chat endpoint for Key Account Manager
     * Accepts merchantId and user query, routes intelligently based on context
     * 
     * @param request KamRequest with merchantId and query
     * @return KamResponse with analysis and recommendations
     */
    @PostMapping("/chat")
    public ResponseEntity<KamResponse> chat(@RequestBody KamRequest request) {
        try {
            log.info("KAM chat request received: merchantId={}, query={}", 
                request.getMerchantId(), 
                request.getQuery() != null ? request.getQuery().substring(0, Math.min(100, request.getQuery().length())) : "null");
            
            KamResponse response = kamOrchestrationService.processQuery(request);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing KAM chat request", e);
            KamResponse errorResponse = new KamResponse();
            errorResponse.setResult("error");
            errorResponse.setError("Failed to process your query: " + e.getMessage());
            errorResponse.setMerchantId(request.getMerchantId());
            errorResponse.setSessionId(request.getSessionId());
            return ResponseEntity.ok(errorResponse);
        }
    }

    /**
     * Analyze success rate for a merchant
     * 
     * @param merchantId Merchant ID
     * @param days Optional number of days to analyze (default: 30)
     * @return Success rate analysis with metrics and insights
     */
    @GetMapping("/success-rate/{merchantId}")
    public ResponseEntity<McpResponse> analyzeSuccessRate(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer days) {
        try {
            log.info("Success rate analysis requested for merchant: {}, days: {}", merchantId, days);
            
            Map<String, Object> analysis = kamAnalysisService.analyzeSuccessRate(merchantId, days);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing success rate for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Analyze margins for a merchant
     * 
     * @param merchantId Merchant ID
     * @param days Optional number of days to analyze (default: 30)
     * @return Margin analysis with metrics and insights
     */
    @GetMapping("/margins/{merchantId}")
    public ResponseEntity<McpResponse> analyzeMargins(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer days) {
        try {
            log.info("Margin analysis requested for merchant: {}, days: {}", merchantId, days);
            
            Map<String, Object> analysis = kamAnalysisService.analyzeMargins(merchantId, days);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing margins for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Analyze why success rate is declining
     * 
     * @param merchantId Merchant ID
     * @param days Optional number of days to analyze (default: 30)
     * @return Decline analysis with comparison, trends, and recommendations
     */
    @GetMapping("/success-rate-decline/{merchantId}")
    public ResponseEntity<McpResponse> analyzeSuccessRateDecline(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer days) {
        try {
            log.info("Success rate decline analysis requested for merchant: {}, days: {}", merchantId, days);
            
            Map<String, Object> analysis = kamAnalysisService.analyzeSuccessRateDecline(merchantId, days);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing success rate decline for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Generate configuration recommendations to improve success rate
     * 
     * @param merchantId Merchant ID
     * @return Configuration recommendations with explanations
     */
    @GetMapping("/config-recommendations/{merchantId}")
    public ResponseEntity<McpResponse> getConfigRecommendations(@PathVariable String merchantId) {
        try {
            log.info("Config recommendations requested for merchant: {}", merchantId);
            
            Map<String, Object> recommendations = kamAnalysisService.generateConfigRecommendations(merchantId);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(recommendations);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error generating config recommendations for merchant: " + merchantId, e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    /**
     * Get merchant dashboard summary
     * Combines success rate, margins, and key metrics
     * 
     * @param merchantId Merchant ID
     * @param days Optional number of days to analyze (default: 30)
     * @return Dashboard summary with all key metrics
     */
    @GetMapping("/dashboard/{merchantId}")
    public ResponseEntity<McpResponse> getDashboard(
            @PathVariable String merchantId,
            @RequestParam(required = false) Integer days) {
        try {
            log.info("Dashboard requested for merchant: {}, days: {}", merchantId, days);
            
            Map<String, Object> dashboard = new HashMap<>();
            
            // Get success rate analysis
            Map<String, Object> srAnalysis = kamAnalysisService.analyzeSuccessRate(merchantId, days);
            dashboard.put("successRate", srAnalysis);
            
            // Get margin analysis
            Map<String, Object> marginAnalysis = kamAnalysisService.analyzeMargins(merchantId, days);
            dashboard.put("margins", marginAnalysis);
            
            // Get decline analysis if applicable
            try {
                Map<String, Object> declineAnalysis = kamAnalysisService.analyzeSuccessRateDecline(merchantId, days);
                dashboard.put("declineAnalysis", declineAnalysis);
            } catch (Exception e) {
                log.debug("Could not generate decline analysis", e);
            }
            
            dashboard.put("merchantId", merchantId);
            dashboard.put("periodDays", days != null ? days : 30);
            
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
        health.put("service", "KAM Controller");
        return ResponseEntity.ok(health);
    }
}

