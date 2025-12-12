package com.hackathon.mcpserver.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DevOpsAnalysisService {

    private final LLMService llmService;
    private List<Map<String, Object>> serviceInfrastructureData;
    private Map<String, List<String>> merchantTransactionPaths; // merchantId -> list of service names
    private static final String EXCEL_FILE_PATH = "devops_infra_sample.xlsx";

    /**
     * Load and parse infrastructure data from Excel file
     * Sheet 1: Merchant transaction paths (merchant -> services)
     * Sheet 2: Service infrastructure details
     */
    public void loadInfrastructureData() {
        if (serviceInfrastructureData != null && merchantTransactionPaths != null) {
            return; // Already loaded
        }

        serviceInfrastructureData = new ArrayList<>();
        merchantTransactionPaths = new HashMap<>();

        try {
            InputStream inputStream = null;
            
            // Try multiple paths
            try {
                // Try classpath first
                Resource resource = new ClassPathResource(EXCEL_FILE_PATH);
                if (resource.exists()) {
                    inputStream = resource.getInputStream();
                } else {
                    throw new Exception("Not in classpath");
                }
            } catch (Exception e) {
                // Try file system - root directory or current directory
                try {
                    inputStream = new FileInputStream(EXCEL_FILE_PATH);
                } catch (Exception e2) {
                    // Try with workspace root path
                    String workspacePath = System.getProperty("user.dir");
                    inputStream = new FileInputStream(Paths.get(workspacePath, EXCEL_FILE_PATH).toFile());
                }
            }

            Workbook workbook = new XSSFWorkbook(inputStream);
            
            // Sheet 1: Merchant Transaction Paths
            Sheet merchantPathsSheet = workbook.getSheetAt(0);
            loadMerchantTransactionPaths(merchantPathsSheet);
            
            // Sheet 2: Service Infrastructure
            Sheet infrastructureSheet = workbook.getSheetAt(1);
            loadServiceInfrastructure(infrastructureSheet);
            
            workbook.close();
            inputStream.close();
            
            log.info("Loaded {} services from infrastructure data", serviceInfrastructureData.size());
            log.info("Loaded transaction paths for {} merchants", merchantTransactionPaths.size());
        } catch (Exception e) {
            log.error("Error loading infrastructure data from Excel", e);
            serviceInfrastructureData = new ArrayList<>();
            merchantTransactionPaths = new HashMap<>();
        }
    }

    /**
     * Load merchant transaction paths from Sheet 1
     * Expected format: merchant_id | transaction_type | service_name | sequence | is_hotpath
     */
    private void loadMerchantTransactionPaths(Sheet sheet) {
        try {
            Iterator<Row> rowIterator = sheet.iterator();
            
            if (!rowIterator.hasNext()) {
                log.warn("Merchant paths sheet is empty");
                return;
            }
            
            // Read header row
            Row headerRow = rowIterator.next();
            List<String> headers = new ArrayList<>();
            for (Cell cell : headerRow) {
                headers.add(getCellValueAsString(cell));
            }
            
            // Find column indices
            int merchantIdColIndex = -1;
            int serviceNameColIndex = -1;
            int transactionTypeColIndex = -1;
            int sequenceColIndex = -1;
            int isHotpathColIndex = -1;
            
            for (int i = 0; i < headers.size(); i++) {
                String header = headers.get(i).toLowerCase();
                if (header.contains("merchant") && header.contains("id")) {
                    merchantIdColIndex = i;
                } else if (header.contains("service") && header.contains("name")) {
                    serviceNameColIndex = i;
                } else if (header.contains("transaction") && header.contains("type")) {
                    transactionTypeColIndex = i;
                } else if (header.contains("sequence")) {
                    sequenceColIndex = i;
                } else if (header.contains("hotpath") || header.contains("is_hotpath")) {
                    isHotpathColIndex = i;
                }
            }
            
            // Read data rows
            while (rowIterator.hasNext()) {
                Row row = rowIterator.next();
                
                if (merchantIdColIndex < 0 || serviceNameColIndex < 0) {
                    log.warn("Required columns not found in merchant paths sheet");
                    continue;
                }
                
                String merchantId = getCellValueAsString(row.getCell(merchantIdColIndex));
                String serviceName = getCellValueAsString(row.getCell(serviceNameColIndex));
                
                if (merchantId != null && !merchantId.isEmpty() && 
                    serviceName != null && !serviceName.isEmpty()) {
                    // Add service to merchant's transaction path (avoid duplicates)
                    List<String> services = merchantTransactionPaths.computeIfAbsent(merchantId, k -> new ArrayList<>());
                    if (!services.contains(serviceName)) {
                        services.add(serviceName);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error loading merchant transaction paths", e);
        }
    }

    /**
     * Load service infrastructure data from Sheet 2
     */
    private void loadServiceInfrastructure(Sheet sheet) {
        try {
            Iterator<Row> rowIterator = sheet.iterator();
            
            if (!rowIterator.hasNext()) {
                log.warn("Infrastructure sheet is empty");
                return;
            }
            
            // Read header row
            Row headerRow = rowIterator.next();
            List<String> headers = new ArrayList<>();
            for (Cell cell : headerRow) {
                headers.add(getCellValueAsString(cell));
            }
            
            // Read data rows
            while (rowIterator.hasNext()) {
                Row row = rowIterator.next();
                
                // Skip empty rows
                if (row.getFirstCellNum() < 0) continue;
                
                Map<String, Object> serviceData = new HashMap<>();
                for (int i = 0; i < headers.size() && i < row.getLastCellNum(); i++) {
                    String header = headers.get(i);
                    if (header == null || header.isEmpty()) continue;
                    
                    Cell cell = row.getCell(i);
                    Object value = getCellValue(cell);
                    serviceData.put(header.trim(), value);
                }
                
                if (!serviceData.isEmpty() && serviceData.containsKey("service_name")) {
                    serviceInfrastructureData.add(serviceData);
                }
            }
        } catch (Exception e) {
            log.error("Error loading service infrastructure", e);
        }
    }

    /**
     * Get cell value as appropriate type
     */
    private Object getCellValue(Cell cell) {
        if (cell == null) {
            return null;
        }
        
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getDateCellValue();
                } else {
                    double numValue = cell.getNumericCellValue();
                    // Check if it's an integer
                    if (numValue == Math.floor(numValue)) {
                        return (int) numValue;
                    }
                    return numValue;
                }
            case BOOLEAN:
                return cell.getBooleanCellValue();
            case FORMULA:
                return cell.getCellFormula();
            default:
                return null;
        }
    }

    /**
     * Get cell value as string
     */
    private String getCellValueAsString(Cell cell) {
        if (cell == null) {
            return null;
        }
        
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getDateCellValue().toString();
                } else {
                    double numValue = cell.getNumericCellValue();
                    if (numValue == Math.floor(numValue)) {
                        return String.valueOf((int) numValue);
                    }
                    return String.valueOf(numValue);
                }
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                return cell.getCellFormula();
            default:
                return null;
        }
    }

    /**
     * Normalize service name - match abbreviated names from transaction paths to full service names
     */
    private String normalizeServiceName(String serviceName) {
        if (serviceName == null) return null;
        
        String normalized = serviceName.toLowerCase().trim();
        
        // Create a map of common abbreviations to full names
        Map<String, String> serviceNameMap = new HashMap<>();
        serviceNameMap.put("api-gatewa", "api-gateway");
        serviceNameMap.put("auth-servic", "auth-service");
        serviceNameMap.put("card-proce", "card-processor");
        serviceNameMap.put("payment-g", "payment-gateway");
        serviceNameMap.put("ledger-serv", "ledger-service");
        serviceNameMap.put("fraud-servic", "fraud-service");
        serviceNameMap.put("notification", "notification-service");
        serviceNameMap.put("upi-switc", "upi-switch");
        serviceNameMap.put("netbank-switc", "netbank-switch");
        serviceNameMap.put("wallet-servic", "wallet-service");
        serviceNameMap.put("user-d", "user-db");
        serviceNameMap.put("payment-d", "payment-db");
        serviceNameMap.put("cache-ma", "cache-main");
        
        // Check exact match first
        if (serviceNameMap.containsKey(normalized)) {
            return serviceNameMap.get(normalized);
        }
        
        // Try partial matching - find service that starts with the abbreviated name
        List<String> allServiceNames = serviceInfrastructureData.stream()
            .map(s -> ((String) s.get("service_name")).toLowerCase())
            .collect(Collectors.toList());
        
        for (String fullName : allServiceNames) {
            if (fullName.startsWith(normalized) || normalized.startsWith(fullName.substring(0, Math.min(normalized.length(), fullName.length())))) {
                return fullName;
            }
        }
        
        // Return original if no match found
        return serviceName;
    }

    /**
     * Get services in transaction path for a merchant (with normalized names)
     */
    public List<String> getMerchantTransactionPathServices(String merchantId) {
        loadInfrastructureData();
        List<String> rawServices = merchantTransactionPaths.getOrDefault(merchantId, new ArrayList<>());
        
        // Normalize service names to match infrastructure data
        return rawServices.stream()
            .map(this::normalizeServiceName)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
    }

    /**
     * Analyze TPS requirements for a merchant during sale season
     * Only includes services in the merchant's transaction path
     */
    public Map<String, Object> analyzeTPSRequirements(String merchantId, Integer saleSeasonMultiplier) {
        loadInfrastructureData();
        
        Map<String, Object> analysis = new HashMap<>();
        analysis.put("merchantId", merchantId);
        
        // Get services in this merchant's transaction path
        List<String> merchantServices = getMerchantTransactionPathServices(merchantId);
        
        if (merchantServices.isEmpty()) {
            log.warn("No transaction path found for merchant: {}. Using all services.", merchantId);
            // Fallback: use all services if merchant path not found
            merchantServices = serviceInfrastructureData.stream()
                .map(s -> (String) s.get("service_name"))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        }
        
        analysis.put("merchantTransactionPathServices", merchantServices);
        
        int multiplier = saleSeasonMultiplier != null ? saleSeasonMultiplier : 4; // Default 4x for sale season
        
        // Filter services to only those in merchant's transaction path
        List<Map<String, Object>> merchantServiceData = serviceInfrastructureData.stream()
            .filter(s -> merchantServices.contains(s.get("service_name")))
            .collect(Collectors.toList());
        
        // Calculate current total TPS across merchant's services
        double currentTotalTPS = merchantServiceData.stream()
            .mapToDouble(s -> {
                Object tps = s.get("today_max_tps");
                return tps instanceof Number ? ((Number) tps).doubleValue() : 0.0;
            })
            .sum();
        
        double projectedPeakTPS = currentTotalTPS * multiplier;
        
        analysis.put("currentTotalTPS", currentTotalTPS);
        analysis.put("saleSeasonMultiplier", multiplier);
        analysis.put("projectedPeakTPS", projectedPeakTPS);
        
        // Analyze each service in merchant's path
        List<Map<String, Object>> serviceAnalysis = new ArrayList<>();
        for (Map<String, Object> service : merchantServiceData) {
            Map<String, Object> serviceAnalysisItem = analyzeServiceForSaleSeason(service, multiplier);
            serviceAnalysis.add(serviceAnalysisItem);
        }
        
        analysis.put("serviceAnalysis", serviceAnalysis);
        
        // Identify transaction paths for this merchant
        List<Map<String, Object>> transactionPaths = identifyTransactionPathsForMerchant(merchantId, merchantServices);
        analysis.put("transactionPaths", transactionPaths);
        
        // Calculate scaling requirements (only for merchant's services)
        Map<String, Object> scalingRequirements = calculateScalingRequirements(serviceAnalysis, multiplier);
        analysis.put("scalingRequirements", scalingRequirements);
        
        // Calculate AWS costs (only for merchant's services)
        Map<String, Object> costAnalysis = calculateAWSCosts(serviceAnalysis, multiplier);
        analysis.put("costAnalysis", costAnalysis);
        
        // Generate AWS architect recommendations
        String recommendations = generateAWSArchitectRecommendations(analysis);
        analysis.put("recommendations", recommendations);
        
        return analysis;
    }

    private Map<String, Object> analyzeServiceForSaleSeason(Map<String, Object> service, int multiplier) {
        Map<String, Object> analysis = new HashMap<>();
        
        String serviceName = (String) service.get("service_name");
        double currentMaxTPS = getDoubleValue(service, "today_max_tps");
        // Try both column name variations
        double verifiedTPSPerInstance = getDoubleValue(service, "tps_per_instance");
        if (verifiedTPSPerInstance == 0) {
            verifiedTPSPerInstance = getDoubleValue(service, "verified_tps_per_instance");
        }
        int currentInstances = getIntValue(service, "app_instances");
        double projectedPeakTPS = getDoubleValue(service, "projected_peak_tps");
        
        // If projected_peak_tps is not in data, calculate it
        if (projectedPeakTPS == 0) {
            projectedPeakTPS = currentMaxTPS * multiplier;
        }
        
        // Calculate required instances
        int recommendedInstances = verifiedTPSPerInstance > 0 ? 
            (int) Math.ceil(projectedPeakTPS / verifiedTPSPerInstance) : currentInstances;
        int currentCapacity = (int) (currentInstances * verifiedTPSPerInstance);
        boolean needsScaling = recommendedInstances > currentInstances;
        
        analysis.put("serviceName", serviceName);
        analysis.put("currentMaxTPS", currentMaxTPS);
        analysis.put("projectedPeakTPS", projectedPeakTPS);
        analysis.put("currentInstances", currentInstances);
        analysis.put("currentCapacity", currentCapacity);
        analysis.put("recommendedInstances", recommendedInstances);
        analysis.put("needsScaling", needsScaling);
        analysis.put("scalingFactor", needsScaling ? (double) recommendedInstances / currentInstances : 1.0);
        analysis.put("instanceType", service.get("instance_type"));
        analysis.put("hostType", service.get("host_type"));
        // Try both column name variations
        Object autoscaling = service.get("scaling_enabled");
        if (autoscaling == null) {
            autoscaling = service.get("autoscaling_enabled");
        }
        analysis.put("autoscalingEnabled", autoscaling);
        analysis.put("minInstances", service.get("min_instances"));
        analysis.put("maxInstances", service.get("max_instances"));
        
        return analysis;
    }

    private List<Map<String, Object>> identifyTransactionPathsForMerchant(String merchantId, List<String> merchantServices) {
        List<Map<String, Object>> paths = new ArrayList<>();
        
        // Group services by transaction type based on service names
        Map<String, List<String>> pathGroups = new HashMap<>();
        
        for (String service : merchantServices) {
            String pathType = "General";
            
            if (service.contains("upi") || service.contains("UPI")) {
                pathType = "UPI Transaction Path";
            } else if (service.contains("netbank") || service.contains("netbank")) {
                pathType = "Netbanking Transaction Path";
            } else if (service.contains("wallet")) {
                pathType = "Wallet Transaction Path";
            } else if (service.contains("card") || service.contains("payment-gateway")) {
                pathType = "Payment Transaction Path";
            }
            
            pathGroups.computeIfAbsent(pathType, k -> new ArrayList<>()).add(service);
        }
        
        for (Map.Entry<String, List<String>> entry : pathGroups.entrySet()) {
            Map<String, Object> path = new HashMap<>();
            path.put("pathName", entry.getKey());
            path.put("services", entry.getValue());
            
            // Identify critical services (gateway, processor, etc.)
            List<String> criticalServices = entry.getValue().stream()
                .filter(s -> s.contains("gateway") || s.contains("processor") || s.contains("switch"))
                .collect(Collectors.toList());
            path.put("criticalServices", criticalServices);
            
            paths.add(path);
        }
        
        return paths;
    }

    private Map<String, Object> calculateScalingRequirements(List<Map<String, Object>> serviceAnalysis, int multiplier) {
        Map<String, Object> scaling = new HashMap<>();
        
        List<Map<String, Object>> servicesNeedingScaling = serviceAnalysis.stream()
            .filter(s -> (Boolean) s.get("needsScaling"))
            .collect(Collectors.toList());
        
        scaling.put("servicesNeedingScaling", servicesNeedingScaling.size());
        scaling.put("servicesRequiringScaling", servicesNeedingScaling);
        
        // Calculate total additional instances needed
        int totalAdditionalInstances = servicesNeedingScaling.stream()
            .mapToInt(s -> {
                int current = (Integer) s.get("currentInstances");
                int recommended = (Integer) s.get("recommendedInstances");
                return recommended - current;
            })
            .sum();
        
        scaling.put("totalAdditionalInstances", totalAdditionalInstances);
        
        // Group by host type
        Map<String, Integer> scalingByHostType = new HashMap<>();
        for (Map<String, Object> service : servicesNeedingScaling) {
            String hostType = (String) service.get("hostType");
            int additional = (Integer) service.get("recommendedInstances") - (Integer) service.get("currentInstances");
            scalingByHostType.put(hostType, scalingByHostType.getOrDefault(hostType, 0) + additional);
        }
        scaling.put("scalingByHostType", scalingByHostType);
        
        return scaling;
    }

    private Map<String, Object> calculateAWSCosts(List<Map<String, Object>> serviceAnalysis, int multiplier) {
        Map<String, Object> costAnalysis = new HashMap<>();
        
        double currentMonthlyCost = 0.0;
        double projectedMonthlyCost = 0.0;
        
        // Get service data for cost calculation
        Map<String, Map<String, Object>> serviceDataMap = serviceInfrastructureData.stream()
            .collect(Collectors.toMap(
                s -> (String) s.get("service_name"),
                s -> s,
                (a, b) -> a
            ));
        
        for (Map<String, Object> analysis : serviceAnalysis) {
            String serviceName = (String) analysis.get("serviceName");
            Map<String, Object> serviceData = serviceDataMap.get(serviceName);
            
            if (serviceData != null) {
                double costPerHour = getDoubleValue(serviceData, "cost_per_hour_per_instance");
                int currentInstances = (Integer) analysis.get("currentInstances");
                int recommendedInstances = (Integer) analysis.get("recommendedInstances");
                
                // Current monthly cost (assuming 730 hours per month)
                double serviceCurrentMonthly = costPerHour * currentInstances * 730;
                currentMonthlyCost += serviceCurrentMonthly;
                
                // Projected monthly cost
                double serviceProjectedMonthly = costPerHour * recommendedInstances * 730;
                projectedMonthlyCost += serviceProjectedMonthly;
                
                // Add database costs if applicable
                String dbType = (String) serviceData.get("db_type");
                if (dbType != null && !dbType.equals("none") && !dbType.isEmpty()) {
                    double dbCostPerHour = getDoubleValue(serviceData, "cost_per_hour_per_instance");
                    int dbInstances = getIntValue(serviceData, "app_instances");
                    if (dbInstances == 0) dbInstances = 1;
                    
                    double dbMonthlyCost = dbCostPerHour * dbInstances * 730;
                    currentMonthlyCost += dbMonthlyCost;
                    
                    // Try to get read replicas from db_replica_cache_type or read_replicas
                    int readReplicas = 0;
                    Object replicaValue = serviceData.get("db_replica_cache_type");
                    if (replicaValue != null) {
                        String replicaStr = replicaValue.toString();
                        // Extract number from string like "2 redis" or "1 none"
                        try {
                            String[] parts = replicaStr.split("\\s+");
                            if (parts.length > 0) {
                                readReplicas = Integer.parseInt(parts[0]);
                            }
                        } catch (Exception e) {
                            // Try as direct integer
                            readReplicas = getIntValue(serviceData, "db_replica_cache_type");
                        }
                    }
                    if (readReplicas == 0) {
                        readReplicas = getIntValue(serviceData, "read_replicas");
                    }
                    
                    if (readReplicas > 0) {
                        projectedMonthlyCost += dbCostPerHour * readReplicas * 730;
                    }
                    projectedMonthlyCost += dbMonthlyCost;
                }
                
                // Add cache costs if applicable
                // Check db_replica_cache_type for cache info (format: "2 redis" or "1 none")
                Object cacheInfo = serviceData.get("db_replica_cache_type");
                String cacheType = null;
                if (cacheInfo != null) {
                    String cacheStr = cacheInfo.toString().toLowerCase();
                    if (cacheStr.contains("redis") || cacheStr.contains("memcache") || cacheStr.contains("memcached")) {
                        if (cacheStr.contains("redis")) {
                            cacheType = "redis";
                        } else if (cacheStr.contains("memcache")) {
                            cacheType = "memcached";
                        }
                    }
                }
                // Also check cache_type column
                if (cacheType == null) {
                    cacheType = (String) serviceData.get("cache_type");
                }
                
                if (cacheType != null && !cacheType.equals("none") && !cacheType.isEmpty()) {
                    double cacheCostPerHour = 0.1; // Approximate cache cost
                    double cacheSizeGB = getDoubleValue(serviceData, "cache_size_gb");
                    double cacheMonthlyCost = cacheCostPerHour * (cacheSizeGB / 10) * 730;
                    currentMonthlyCost += cacheMonthlyCost;
                    projectedMonthlyCost += cacheMonthlyCost * 1.5; // 50% more cache for sale season
                }
            }
        }
        
        double additionalMonthlyCost = projectedMonthlyCost - currentMonthlyCost;
        double costIncreasePercentage = currentMonthlyCost > 0 ? 
            (additionalMonthlyCost / currentMonthlyCost) * 100 : 0;
        
        costAnalysis.put("currentMonthlyCost", Math.round(currentMonthlyCost * 100.0) / 100.0);
        costAnalysis.put("projectedMonthlyCost", Math.round(projectedMonthlyCost * 100.0) / 100.0);
        costAnalysis.put("additionalMonthlyCost", Math.round(additionalMonthlyCost * 100.0) / 100.0);
        costAnalysis.put("costIncreasePercentage", Math.round(costIncreasePercentage * 100.0) / 100.0);
        costAnalysis.put("currency", "USD");
        
        // Cost breakdown by service
        List<Map<String, Object>> costBreakdown = new ArrayList<>();
        for (Map<String, Object> analysis : serviceAnalysis) {
            Map<String, Object> breakdown = new HashMap<>();
            String serviceName = (String) analysis.get("serviceName");
            
            Map<String, Object> serviceData = serviceDataMap.get(serviceName);
            
            if (serviceData != null) {
                double costPerHour = getDoubleValue(serviceData, "cost_per_hour_per_instance");
                int currentInstances = (Integer) analysis.get("currentInstances");
                int recommendedInstances = (Integer) analysis.get("recommendedInstances");
                
                breakdown.put("serviceName", serviceName);
                breakdown.put("currentMonthlyCost", Math.round(costPerHour * currentInstances * 730 * 100.0) / 100.0);
                breakdown.put("projectedMonthlyCost", Math.round(costPerHour * recommendedInstances * 730 * 100.0) / 100.0);
                breakdown.put("additionalMonthlyCost", Math.round(costPerHour * (recommendedInstances - currentInstances) * 730 * 100.0) / 100.0);
                costBreakdown.add(breakdown);
            }
        }
        costAnalysis.put("costBreakdown", costBreakdown);
        
        return costAnalysis;
    }

    private String generateAWSArchitectRecommendations(Map<String, Object> analysis) {
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("As an AWS Solutions Architect, analyze the following infrastructure scaling requirements for sale season and provide comprehensive recommendations:\n\n");
            prompt.append("Merchant ID: ").append(analysis.get("merchantId")).append("\n");
            prompt.append("Merchant Transaction Path Services: ").append(analysis.get("merchantTransactionPathServices")).append("\n");
            prompt.append("Current Total TPS: ").append(analysis.get("currentTotalTPS")).append("\n");
            prompt.append("Projected Peak TPS: ").append(analysis.get("projectedPeakTPS")).append("\n");
            prompt.append("Sale Season Multiplier: ").append(analysis.get("saleSeasonMultiplier")).append("x\n\n");
            
            prompt.append("Service Analysis:\n");
            prompt.append(analysis.get("serviceAnalysis").toString()).append("\n\n");
            
            prompt.append("Transaction Paths:\n");
            prompt.append(analysis.get("transactionPaths").toString()).append("\n\n");
            
            prompt.append("Scaling Requirements:\n");
            prompt.append(analysis.get("scalingRequirements").toString()).append("\n\n");
            
            prompt.append("Cost Analysis:\n");
            prompt.append(analysis.get("costAnalysis").toString()).append("\n\n");
            
            prompt.append("Provide detailed AWS architect recommendations covering:\n");
            prompt.append("1. Auto-scaling configuration for each service type (EC2, EKS, Lambda)\n");
            prompt.append("2. Database scaling strategy (RDS read replicas, connection pooling)\n");
            prompt.append("3. Caching strategy (ElastiCache, CloudFront)\n");
            prompt.append("4. Load balancing and traffic distribution\n");
            prompt.append("5. Cost optimization strategies (reserved instances, spot instances where applicable)\n");
            prompt.append("6. High availability and disaster recovery considerations\n");
            prompt.append("7. Monitoring and alerting setup\n");
            prompt.append("8. Specific AWS service recommendations (e.g., Application Load Balancer, Auto Scaling Groups, etc.)\n");
            prompt.append("9. Network optimization (VPC, security groups)\n");
            prompt.append("10. Implementation timeline and rollback strategy\n\n");
            prompt.append("Format as a comprehensive architectural recommendation document.");
            
            return llmService.generateResponse(prompt.toString());
        } catch (Exception e) {
            log.error("Error generating AWS architect recommendations", e);
            return "Unable to generate recommendations at this time. Please review the analysis data manually.";
        }
    }

    /**
     * Get scaling recommendations for a specific merchant
     * Only includes services in the merchant's transaction path
     */
    public Map<String, Object> getScalingRecommendations(String merchantId, Integer saleSeasonMultiplier) {
        return analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
    }

    /**
     * Get cost estimate for scaling
     * Only includes services in the merchant's transaction path
     */
    public Map<String, Object> getCostEstimate(String merchantId, Integer saleSeasonMultiplier) {
        Map<String, Object> analysis = analyzeTPSRequirements(merchantId, saleSeasonMultiplier);
        return (Map<String, Object>) analysis.get("costAnalysis");
    }

    /**
     * Get transaction path analysis for a merchant
     */
    public Map<String, Object> getTransactionPathAnalysis(String merchantId) {
        loadInfrastructureData();
        
        Map<String, Object> analysis = new HashMap<>();
        analysis.put("merchantId", merchantId);
        
        List<String> merchantServices = getMerchantTransactionPathServices(merchantId);
        analysis.put("merchantServices", merchantServices);
        
        List<Map<String, Object>> transactionPaths = identifyTransactionPathsForMerchant(merchantId, merchantServices);
        analysis.put("transactionPaths", transactionPaths);
        
        // For each path, identify services that need scaling
        for (Map<String, Object> path : transactionPaths) {
            @SuppressWarnings("unchecked")
            List<String> services = (List<String>) path.get("services");
            List<Map<String, Object>> pathServiceAnalysis = new ArrayList<>();
            
            for (String serviceName : services) {
                Map<String, Object> serviceData = serviceInfrastructureData.stream()
                    .filter(s -> serviceName.equals(s.get("service_name")))
                    .findFirst()
                    .orElse(null);
                
                if (serviceData != null) {
                    Map<String, Object> serviceInfo = new HashMap<>();
                    serviceInfo.put("serviceName", serviceName);
                    serviceInfo.put("currentTPS", serviceData.get("today_max_tps"));
                    serviceInfo.put("projectedPeakTPS", serviceData.get("projected_peak_tps"));
                    serviceInfo.put("instanceType", serviceData.get("instance_type"));
                    serviceInfo.put("hostType", serviceData.get("host_type"));
                    serviceInfo.put("autoscalingEnabled", serviceData.get("autoscaling_enabled"));
                    pathServiceAnalysis.add(serviceInfo);
                }
            }
            path.put("serviceDetails", pathServiceAnalysis);
        }
        
        return analysis;
    }

    // Helper methods
    private double getDoubleValue(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) return 0.0;
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        try {
            return Double.parseDouble(value.toString());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private int getIntValue(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) return 0;
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
