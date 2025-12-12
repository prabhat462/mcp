package com.hackathon.mcpserver.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class KamAnalysisService {

    private final DatabaseQueryService databaseQueryService;
    private final LLMService llmService;
    private final VectorDatabaseService vectorDatabaseService;

    /**
     * Analyze success rate for a merchant
     */
    public Map<String, Object> analyzeSuccessRate(String merchantId, Integer days) {
        Map<String, Object> analysis = new HashMap<>();
        
        try {
            // Calculate success rate metrics
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            // Try different table/column name variations
            String[] statusFields = {"status", "transaction_status", "state", "payment_status"};
            String[] successValues = {"'SUCCESS'", "'success'", "'SUCCEEDED'", "'COMPLETED'", "'completed'", "'APPROVED'", "'approved'"};
            
            Map<String, Object> metrics = new HashMap<>();
            
            // Get total transactions
            String totalQuery = String.format(
                "SELECT COUNT(*) as total FROM transactions WHERE merchant_id = '%s' %s",
                merchantId, dateFilter
            );
            
            List<Map<String, Object>> totalResults = databaseQueryService.executeRawQuery(totalQuery);
            int totalTransactions = 0;
            if (totalResults != null && !totalResults.isEmpty()) {
                Object total = totalResults.get(0).get("total");
                totalTransactions = total instanceof Number ? ((Number) total).intValue() : 0;
            }
            
            // Get successful transactions
            int successfulTransactions = 0;
            for (String statusField : statusFields) {
                for (String successValue : successValues) {
                    try {
                        String successQuery = String.format(
                            "SELECT COUNT(*) as successful FROM transactions " +
                            "WHERE merchant_id = '%s' AND %s = %s %s",
                            merchantId, statusField, successValue, dateFilter
                        );
                        List<Map<String, Object>> successResults = databaseQueryService.executeRawQuery(successQuery);
                        if (successResults != null && !successResults.isEmpty()) {
                            Object success = successResults.get(0).get("successful");
                            successfulTransactions = success instanceof Number ? 
                                ((Number) success).intValue() : 0;
                            if (successfulTransactions > 0) break;
                        }
                    } catch (Exception e) {
                        // Try next combination
                        continue;
                    }
                }
                if (successfulTransactions > 0) break;
            }
            
            double successRate = totalTransactions > 0 ? 
                (double) successfulTransactions / totalTransactions * 100 : 0.0;
            
            metrics.put("totalTransactions", totalTransactions);
            metrics.put("successfulTransactions", successfulTransactions);
            metrics.put("failedTransactions", totalTransactions - successfulTransactions);
            metrics.put("successRate", Math.round(successRate * 100.0) / 100.0);
            metrics.put("periodDays", days != null ? days : "all time");
            
            // Get success rate trend (daily breakdown)
            List<Map<String, Object>> trend = getSuccessRateTrend(merchantId, days);
            metrics.put("trend", trend);
            
            // Get failure reasons breakdown
            List<Map<String, Object>> failureReasons = getFailureReasons(merchantId, days);
            metrics.put("failureReasons", failureReasons);
            
            // Get gateway-wise success rates
            List<Map<String, Object>> gatewayMetrics = getGatewaySuccessRates(merchantId, days);
            metrics.put("gatewayMetrics", gatewayMetrics);
            
            analysis.put("metrics", metrics);
            analysis.put("merchantId", merchantId);
            
            // Generate insights using LLM
            String insights = generateSuccessRateInsights(metrics, failureReasons, gatewayMetrics);
            analysis.put("insights", insights);
            
        } catch (Exception e) {
            log.error("Error analyzing success rate for merchant: " + merchantId, e);
            analysis.put("error", "Failed to analyze success rate: " + e.getMessage());
        }
        
        return analysis;
    }

    /**
     * Analyze margins for a merchant
     */
    public Map<String, Object> analyzeMargins(String merchantId, Integer days) {
        Map<String, Object> analysis = new HashMap<>();
        
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            // Try to get transaction amounts and fees
            String[] amountFields = {"amount", "transaction_amount", "value", "total_amount"};
            String[] feeFields = {"fee", "transaction_fee", "commission", "charge", "mcp_fee"};
            
            Map<String, Object> metrics = new HashMap<>();
            
            // Get total revenue and fees
            for (String amountField : amountFields) {
                for (String feeField : feeFields) {
                    try {
                        String marginQuery = String.format(
                            "SELECT " +
                            "SUM(%s) as total_revenue, " +
                            "SUM(%s) as total_fees, " +
                            "COUNT(*) as transaction_count " +
                            "FROM transactions " +
                            "WHERE merchant_id = '%s' AND status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') %s",
                            amountField, feeField, merchantId, dateFilter
                        );
                        
                        List<Map<String, Object>> results = databaseQueryService.executeRawQuery(marginQuery);
                        if (results != null && !results.isEmpty()) {
                            Map<String, Object> result = results.get(0);
                            Object revenue = result.get("total_revenue");
                            Object fees = result.get("total_fees");
                            Object count = result.get("transaction_count");
                            
                            if (revenue != null && fees != null) {
                                double totalRevenue = revenue instanceof Number ? 
                                    ((Number) revenue).doubleValue() : 0.0;
                                double totalFees = fees instanceof Number ? 
                                    ((Number) fees).doubleValue() : 0.0;
                                int transactionCount = count instanceof Number ? 
                                    ((Number) count).intValue() : 0;
                                
                                double margin = totalRevenue - totalFees;
                                double marginPercentage = totalRevenue > 0 ? 
                                    (margin / totalRevenue) * 100 : 0.0;
                                double avgMarginPerTransaction = transactionCount > 0 ? 
                                    margin / transactionCount : 0.0;
                                
                                metrics.put("totalRevenue", Math.round(totalRevenue * 100.0) / 100.0);
                                metrics.put("totalFees", Math.round(totalFees * 100.0) / 100.0);
                                metrics.put("totalMargin", Math.round(margin * 100.0) / 100.0);
                                metrics.put("marginPercentage", Math.round(marginPercentage * 100.0) / 100.0);
                                metrics.put("avgMarginPerTransaction", Math.round(avgMarginPerTransaction * 100.0) / 100.0);
                                metrics.put("transactionCount", transactionCount);
                                metrics.put("periodDays", days != null ? days : "all time");
                                
                                break;
                            }
                        }
                    } catch (Exception e) {
                        continue;
                    }
                }
                if (metrics.containsKey("totalRevenue")) break;
            }
            
            // Get margin trend
            List<Map<String, Object>> marginTrend = getMarginTrend(merchantId, days);
            metrics.put("trend", marginTrend);
            
            // Get gateway-wise margins
            List<Map<String, Object>> gatewayMargins = getGatewayMargins(merchantId, days);
            metrics.put("gatewayMargins", gatewayMargins);
            
            analysis.put("metrics", metrics);
            analysis.put("merchantId", merchantId);
            
            // Generate insights
            String insights = generateMarginInsights(metrics, gatewayMargins);
            analysis.put("insights", insights);
            
        } catch (Exception e) {
            log.error("Error analyzing margins for merchant: " + merchantId, e);
            analysis.put("error", "Failed to analyze margins: " + e.getMessage());
        }
        
        return analysis;
    }

    /**
     * Analyze why success rate is declining
     */
    public Map<String, Object> analyzeSuccessRateDecline(String merchantId, Integer days) {
        Map<String, Object> analysis = new HashMap<>();
        
        try {
            // Get current vs previous period success rates
            int periodDays = days != null ? days : 30;
            int previousPeriodDays = periodDays * 2;
            
            Map<String, Object> currentPeriod = analyzeSuccessRate(merchantId, periodDays);
            Map<String, Object> previousPeriod = analyzeSuccessRate(merchantId, previousPeriodDays);
            
            // Compare periods
            Map<String, Object> comparison = new HashMap<>();
            Map<String, Object> currentMetrics = (Map<String, Object>) currentPeriod.get("metrics");
            Map<String, Object> previousMetrics = (Map<String, Object>) previousPeriod.get("metrics");
            
            double currentSR = currentMetrics != null && currentMetrics.containsKey("successRate") ?
                ((Number) currentMetrics.get("successRate")).doubleValue() : 0.0;
            double previousSR = previousMetrics != null && previousMetrics.containsKey("successRate") ?
                ((Number) previousMetrics.get("successRate")).doubleValue() : 0.0;
            
            double decline = previousSR - currentSR;
            double declinePercentage = previousSR > 0 ? (decline / previousSR) * 100 : 0.0;
            
            comparison.put("currentSuccessRate", currentSR);
            comparison.put("previousSuccessRate", previousSR);
            comparison.put("decline", Math.round(decline * 100.0) / 100.0);
            comparison.put("declinePercentage", Math.round(declinePercentage * 100.0) / 100.0);
            
            // Get failure reasons trend
            List<Map<String, Object>> failureTrend = getFailureReasonsTrend(merchantId, periodDays);
            comparison.put("failureTrend", failureTrend);
            
            // Get gateway performance changes
            List<Map<String, Object>> gatewayChanges = getGatewayPerformanceChanges(merchantId, periodDays);
            comparison.put("gatewayChanges", gatewayChanges);
            
            // Get merchant configs
            Map<String, Object> merchantConfigs = getMerchantConfigs(merchantId);
            
            // Get code context for routing/config logic
            String codeContext = vectorDatabaseService.getConciseCodeContext(
                "merchant gateway routing configuration success rate", 5
            );
            
            analysis.put("comparison", comparison);
            analysis.put("merchantConfigs", merchantConfigs);
            analysis.put("codeContext", codeContext);
            
            // Generate recommendations using LLM
            String recommendations = generateDeclineRecommendations(
                comparison, failureTrend, gatewayChanges, merchantConfigs, codeContext
            );
            analysis.put("recommendations", recommendations);
            
        } catch (Exception e) {
            log.error("Error analyzing success rate decline for merchant: " + merchantId, e);
            analysis.put("error", "Failed to analyze decline: " + e.getMessage());
        }
        
        return analysis;
    }

    /**
     * Generate config recommendations to improve success rate
     */
    public Map<String, Object> generateConfigRecommendations(String merchantId) {
        Map<String, Object> recommendations = new HashMap<>();
        
        try {
            // Get current merchant configs
            Map<String, Object> currentConfigs = getMerchantConfigs(merchantId);
            
            // Get success rate analysis
            Map<String, Object> srAnalysis = analyzeSuccessRate(merchantId, 30);
            
            // Get gateway performance
            List<Map<String, Object>> gatewayMetrics = getGatewaySuccessRates(merchantId, 30);
            
            // Get code context for routing logic
            String codeContext = vectorDatabaseService.getConciseCodeContext(
                "merchant gateway routing configuration optimization", 10
            );
            
            // Generate recommendations using LLM
            String llmPrompt = String.format(
                "As a Key Account Manager, analyze the following merchant data and provide specific configuration recommendations:\n\n" +
                "Merchant ID: %s\n\n" +
                "Current Configurations:\n%s\n\n" +
                "Success Rate Analysis:\n%s\n\n" +
                "Gateway Performance:\n%s\n\n" +
                "Routing Code Context:\n%s\n\n" +
                "Provide specific, actionable configuration recommendations to improve success rates. " +
                "Focus on:\n" +
                "1. Gateway routing changes\n" +
                "2. Retry configurations\n" +
                "3. Timeout settings\n" +
                "4. Gateway priority adjustments\n" +
                "5. Any other config optimizations\n\n" +
                "Format as a clear list of recommendations with explanations.",
                merchantId,
                currentConfigs.toString(),
                srAnalysis.get("metrics").toString(),
                gatewayMetrics.toString(),
                codeContext
            );
            
            String llmRecommendations = llmService.generateResponse(llmPrompt);
            
            recommendations.put("merchantId", merchantId);
            recommendations.put("currentConfigs", currentConfigs);
            recommendations.put("recommendations", llmRecommendations);
            recommendations.put("successRateAnalysis", srAnalysis);
            recommendations.put("gatewayMetrics", gatewayMetrics);
            
        } catch (Exception e) {
            log.error("Error generating config recommendations for merchant: " + merchantId, e);
            recommendations.put("error", "Failed to generate recommendations: " + e.getMessage());
        }
        
        return recommendations;
    }

    // Helper methods

    private List<Map<String, Object>> getSuccessRateTrend(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT DATE(created_at) as date, " +
                "COUNT(*) as total, " +
                "SUM(CASE WHEN status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') THEN 1 ELSE 0 END) as successful " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' %s " +
                "GROUP BY DATE(created_at) " +
                "ORDER BY date DESC",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting success rate trend", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getFailureReasons(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT failure_reason, COUNT(*) as count " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' AND status NOT IN ('SUCCESS', 'success', 'COMPLETED', 'completed') %s " +
                "GROUP BY failure_reason " +
                "ORDER BY count DESC " +
                "LIMIT 10",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting failure reasons", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getGatewaySuccessRates(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT gateway, " +
                "COUNT(*) as total, " +
                "SUM(CASE WHEN status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') THEN 1 ELSE 0 END) as successful, " +
                "ROUND(SUM(CASE WHEN status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 2) as success_rate " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' %s " +
                "GROUP BY gateway " +
                "ORDER BY success_rate DESC",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting gateway success rates", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getMarginTrend(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT DATE(created_at) as date, " +
                "SUM(amount) as revenue, " +
                "SUM(fee) as fees, " +
                "SUM(amount - fee) as margin " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' AND status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') %s " +
                "GROUP BY DATE(created_at) " +
                "ORDER BY date DESC",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting margin trend", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getGatewayMargins(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT gateway, " +
                "SUM(amount) as revenue, " +
                "SUM(fee) as fees, " +
                "SUM(amount - fee) as margin, " +
                "ROUND((SUM(amount - fee) / SUM(amount)) * 100, 2) as margin_percentage " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' AND status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') %s " +
                "GROUP BY gateway " +
                "ORDER BY margin DESC",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting gateway margins", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getFailureReasonsTrend(String merchantId, Integer days) {
        try {
            String dateFilter = days != null ? 
                String.format("AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY)", days) : "";
            
            String query = String.format(
                "SELECT DATE(created_at) as date, failure_reason, COUNT(*) as count " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' AND status NOT IN ('SUCCESS', 'success', 'COMPLETED', 'completed') %s " +
                "GROUP BY DATE(created_at), failure_reason " +
                "ORDER BY date DESC, count DESC",
                merchantId, dateFilter
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting failure reasons trend", e);
            return new ArrayList<>();
        }
    }

    private List<Map<String, Object>> getGatewayPerformanceChanges(String merchantId, Integer days) {
        try {
            // Compare current period with previous period
            String query = String.format(
                "SELECT gateway, " +
                "SUM(CASE WHEN created_at >= DATE_SUB(NOW(), INTERVAL %d DAY) THEN 1 ELSE 0 END) as current_total, " +
                "SUM(CASE WHEN created_at >= DATE_SUB(NOW(), INTERVAL %d DAY) AND created_at < DATE_SUB(NOW(), INTERVAL %d DAY) THEN 1 ELSE 0 END) as previous_total, " +
                "SUM(CASE WHEN created_at >= DATE_SUB(NOW(), INTERVAL %d DAY) AND status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') THEN 1 ELSE 0 END) as current_success, " +
                "SUM(CASE WHEN created_at >= DATE_SUB(NOW(), INTERVAL %d DAY) AND created_at < DATE_SUB(NOW(), INTERVAL %d DAY) AND status IN ('SUCCESS', 'success', 'COMPLETED', 'completed') THEN 1 ELSE 0 END) as previous_success " +
                "FROM transactions " +
                "WHERE merchant_id = '%s' AND created_at >= DATE_SUB(NOW(), INTERVAL %d DAY) " +
                "GROUP BY gateway",
                days, days * 2, days, days, days * 2, days, merchantId, days * 2
            );
            
            return databaseQueryService.executeRawQuery(query);
        } catch (Exception e) {
            log.error("Error getting gateway performance changes", e);
            return new ArrayList<>();
        }
    }

    private Map<String, Object> getMerchantConfigs(String merchantId) {
        Map<String, Object> configs = new HashMap<>();
        
        try {
            String[] configTableNames = {"merchant_config", "merchant_configuration", "merchant_settings", 
                                        "partner_config", "config"};
            
            for (String tableName : configTableNames) {
                try {
                    String query = String.format(
                        "SELECT * FROM %s WHERE merchant_id = '%s' OR merchantId = '%s' OR partner_id = '%s'",
                        tableName, merchantId, merchantId, merchantId
                    );
                    List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
                    if (results != null && !results.isEmpty()) {
                        configs.put(tableName, results);
                    }
                } catch (Exception e) {
                    continue;
                }
            }
            
            // Also get merchant details
            String[] merchantTableNames = {"merchant", "merchants", "partner", "partners"};
            for (String tableName : merchantTableNames) {
                try {
                    String query = String.format(
                        "SELECT * FROM %s WHERE id = '%s' OR merchant_id = '%s' OR code = '%s' LIMIT 1",
                        tableName, merchantId, merchantId, merchantId
                    );
                    List<Map<String, Object>> results = databaseQueryService.executeRawQuery(query);
                    if (results != null && !results.isEmpty()) {
                        configs.put("merchant_details", results.get(0));
                    }
                } catch (Exception e) {
                    continue;
                }
            }
        } catch (Exception e) {
            log.error("Error getting merchant configs", e);
        }
        
        return configs;
    }

    private String generateSuccessRateInsights(Map<String, Object> metrics, 
                                               List<Map<String, Object>> failureReasons,
                                               List<Map<String, Object>> gatewayMetrics) {
        try {
            String prompt = String.format(
                "As a Key Account Manager, analyze the following success rate data and provide insights:\n\n" +
                "Metrics: %s\n\n" +
                "Failure Reasons: %s\n\n" +
                "Gateway Performance: %s\n\n" +
                "Provide actionable insights focusing on:\n" +
                "1. Overall success rate assessment\n" +
                "2. Key failure reasons and their impact\n" +
                "3. Gateway performance comparison\n" +
                "4. Recommendations for improvement",
                metrics.toString(),
                failureReasons.toString(),
                gatewayMetrics.toString()
            );
            
            return llmService.generateResponse(prompt);
        } catch (Exception e) {
            log.error("Error generating success rate insights", e);
            return "Unable to generate insights at this time.";
        }
    }

    private String generateMarginInsights(Map<String, Object> metrics, 
                                         List<Map<String, Object>> gatewayMargins) {
        try {
            String prompt = String.format(
                "As a Key Account Manager, analyze the following margin data and provide insights:\n\n" +
                "Metrics: %s\n\n" +
                "Gateway Margins: %s\n\n" +
                "Provide actionable insights focusing on:\n" +
                "1. Overall margin performance\n" +
                "2. Gateway-wise margin comparison\n" +
                "3. Opportunities to improve margins\n" +
                "4. Recommendations for optimization",
                metrics.toString(),
                gatewayMargins.toString()
            );
            
            return llmService.generateResponse(prompt);
        } catch (Exception e) {
            log.error("Error generating margin insights", e);
            return "Unable to generate insights at this time.";
        }
    }

    private String generateDeclineRecommendations(Map<String, Object> comparison,
                                                 List<Map<String, Object>> failureTrend,
                                                 List<Map<String, Object>> gatewayChanges,
                                                 Map<String, Object> merchantConfigs,
                                                 String codeContext) {
        try {
            String prompt = String.format(
                "As a Key Account Manager, analyze why the success rate is declining and provide recommendations:\n\n" +
                "Comparison: %s\n\n" +
                "Failure Trend: %s\n\n" +
                "Gateway Changes: %s\n\n" +
                "Current Configs: %s\n\n" +
                "Code Context: %s\n\n" +
                "Provide specific, actionable recommendations to:\n" +
                "1. Identify root causes of decline\n" +
                "2. Suggest configuration changes\n" +
                "3. Recommend gateway routing adjustments\n" +
                "4. Propose other optimizations",
                comparison.toString(),
                failureTrend.toString(),
                gatewayChanges.toString(),
                merchantConfigs.toString(),
                codeContext
            );
            
            return llmService.generateResponse(prompt);
        } catch (Exception e) {
            log.error("Error generating decline recommendations", e);
            return "Unable to generate recommendations at this time.";
        }
    }
}

