# DevOps Controller Documentation

## Overview

The DevOps Controller provides a specialized interface for DevOps engineers and AWS Solutions Architects to analyze merchant infrastructure requirements, plan for sale season scaling, and estimate AWS costs. It focuses on:

- **TPS Analysis**: Understanding current and projected transaction per second (TPS) requirements
- **Scaling Recommendations**: Identifying which services need scaling and by how much
- **Cost Estimation**: Calculating AWS infrastructure costs for current and scaled infrastructure
- **Transaction Path Analysis**: Understanding which services are in a merchant's transaction path
- **AWS Architect Recommendations**: Comprehensive scaling and infrastructure recommendations

## Architecture

### Components

1. **DevOpsController** (`/devops/*`): Main REST controller for DevOps endpoints
2. **DevOpsOrchestrationService**: Intelligent routing service that processes queries and routes to appropriate analysis services
3. **DevOpsAnalysisService**: Core analysis service that reads Excel data and performs infrastructure analysis
4. **DevOpsRequest/DevOpsResponse**: Request/response models for DevOps operations

### Key Features

- **Merchant-Centric**: All operations require `merchantId` for context
- **Transaction Path Filtering**: Only analyzes and scales services in the merchant's transaction path
- **Excel Data Integration**: Reads infrastructure data from Excel file with two sheets:
  - Sheet 1: Merchant transaction paths (merchant_id → services)
  - Sheet 2: Service infrastructure details
- **Intelligent Routing**: Automatically determines query intent and routes accordingly
- **Session Management**: Maintains conversation context for follow-up questions
- **AWS Cost Calculation**: Calculates costs for EC2, EKS, RDS, ElastiCache, and other AWS services

## API Endpoints

### 1. Main Chat Endpoint

**Endpoint**: `POST /devops/chat`

**Description**: Unified chat interface for DevOps queries. Accepts merchant ID and user query, intelligently routes to appropriate analysis.

**Request**:
```json
{
  "merchantId": "M1001",
  "query": "What scaling do I need for sale season?",
  "sessionId": "optional-session-id",
  "saleSeasonMultiplier": 5
}
```

**Response**:
```json
{
  "result": "success",
  "response": "For merchant M1001, you need to scale 8 services...",
  "merchantId": "M1001",
  "sessionId": "session-id",
  "actionType": "scaling_recommendation",
  "data": {
    "merchantTransactionPathServices": ["api-gateway", "auth-service", "payment-gateway"],
    "currentTotalTPS": 5000,
    "projectedPeakTPS": 20000,
    "scalingRequirements": { ... },
    "costAnalysis": { ... }
  }
}
```

**Query Examples**:
- "What TPS do I need for sale season?"
- "Show me scaling recommendations for merchant M1001"
- "What will be the cost for scaling infrastructure?"
- "Which services are in the transaction path?"
- "Give me AWS architect recommendations"
- "Analyze infrastructure for 5x traffic"

### 2. TPS Analysis

**Endpoint**: `GET /devops/tps-analysis/{merchantId}`

**Query Parameters**:
- `saleSeasonMultiplier` (optional): Expected traffic multiplier for sale season (default: 4)

**Description**: Analyzes current TPS and projects peak TPS requirements for sale season. Only includes services in the merchant's transaction path.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "M1001",
    "merchantTransactionPathServices": [
      "api-gateway",
      "auth-service",
      "payment-gateway",
      "card-processor",
      "ledger-service"
    ],
    "currentTotalTPS": 5000,
    "saleSeasonMultiplier": 4,
    "projectedPeakTPS": 20000,
    "serviceAnalysis": [
      {
        "serviceName": "api-gateway",
        "currentMaxTPS": 1500,
        "projectedPeakTPS": 6000,
        "currentInstances": 10,
        "currentCapacity": 2000,
        "recommendedInstances": 30,
        "needsScaling": true,
        "scalingFactor": 3.0,
        "instanceType": "m5.large (node)",
        "hostType": "EKS",
        "autoscalingEnabled": true
      }
    ],
    "transactionPaths": [ ... ],
    "scalingRequirements": { ... },
    "costAnalysis": { ... },
    "recommendations": "As an AWS Solutions Architect..."
  }
}
```

### 3. Scaling Recommendations

**Endpoint**: `GET /devops/scaling-recommendations/{merchantId}`

**Query Parameters**:
- `saleSeasonMultiplier` (optional): Expected traffic multiplier (default: 4)

**Description**: Provides detailed scaling recommendations for services in the merchant's transaction path.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "M1001",
    "merchantTransactionPathServices": [ ... ],
    "currentTotalTPS": 5000,
    "projectedPeakTPS": 20000,
    "serviceAnalysis": [ ... ],
    "scalingRequirements": {
      "servicesNeedingScaling": 8,
      "servicesRequiringScaling": [
        {
          "serviceName": "api-gateway",
          "currentInstances": 10,
          "recommendedInstances": 30,
          "needsScaling": true,
          "scalingFactor": 3.0
        }
      ],
      "totalAdditionalInstances": 45,
      "scalingByHostType": {
        "EKS": 20,
        "EC2": 25
      }
    },
    "costAnalysis": { ... },
    "recommendations": "..." 
  }
}
```

### 4. Cost Estimate

**Endpoint**: `GET /devops/cost-estimate/{merchantId}`

**Query Parameters**:
- `saleSeasonMultiplier` (optional): Expected traffic multiplier (default: 4)

**Description**: Calculates AWS infrastructure costs for current and scaled infrastructure. Only includes services in merchant's transaction path.

**Response**:
```json
{
  "result": "success",
  "data": {
    "currentMonthlyCost": 12500.50,
    "projectedMonthlyCost": 31250.75,
    "additionalMonthlyCost": 18750.25,
    "costIncreasePercentage": 150.0,
    "currency": "USD",
    "costBreakdown": [
      {
        "serviceName": "api-gateway",
        "currentMonthlyCost": 1095.00,
        "projectedMonthlyCost": 3285.00,
        "additionalMonthlyCost": 2190.00
      },
      {
        "serviceName": "payment-gateway",
        "currentMonthlyCost": 2628.00,
        "projectedMonthlyCost": 7008.00,
        "additionalMonthlyCost": 4380.00
      }
    ]
  }
}
```

### 5. Transaction Path Analysis

**Endpoint**: `GET /devops/transaction-paths/{merchantId}`

**Description**: Identifies all transaction paths for a merchant and the services involved in each path.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "M1001",
    "merchantServices": [
      "api-gateway",
      "auth-service",
      "payment-gateway",
      "card-processor",
      "ledger-service"
    ],
    "transactionPaths": [
      {
        "pathName": "Payment Transaction Path",
        "services": [
          "api-gateway",
          "auth-service",
          "payment-gateway",
          "card-processor",
          "ledger-service"
        ],
        "criticalServices": [
          "api-gateway",
          "payment-gateway",
          "card-processor"
        ],
        "serviceDetails": [
          {
            "serviceName": "api-gateway",
            "currentTPS": 1500,
            "projectedPeakTPS": 5000,
            "instanceType": "m5.large (node)",
            "hostType": "EKS",
            "autoscalingEnabled": true
          }
        ]
      }
    ]
  }
}
```

### 6. Dashboard Summary

**Endpoint**: `GET /devops/dashboard/{merchantId}`

**Query Parameters**:
- `saleSeasonMultiplier` (optional): Expected traffic multiplier (default: 4)

**Description**: Comprehensive dashboard combining TPS analysis, scaling recommendations, cost analysis, and transaction paths.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "M1001",
    "saleSeasonMultiplier": 4,
    "tpsAnalysis": { ... },
    "transactionPaths": { ... },
    "costAnalysis": { ... }
  }
}
```

## Intelligent Routing

The DevOps controller uses pattern matching and context analysis to route queries:

### Action Types

1. **tps_analysis**: Queries about TPS, throughput, traffic, load
2. **scaling_recommendation**: Queries about scaling, capacity, instances, infrastructure
3. **cost_analysis**: Queries about cost, price, budget, AWS costs
4. **transaction_path_analysis**: Queries about transaction paths, service flows, architecture
5. **aws_architect_recommendation**: Queries about AWS recommendations, architect suggestions
6. **general**: Fallback for other queries

### Pattern Detection

- **TPS**: "tps", "transaction per second", "throughput", "load", "traffic", "volume"
- **Scaling**: "scale", "scaling", "capacity", "instance", "infrastructure", "resources"
- **Cost**: "cost", "price", "budget", "expense", "spend", "aws cost"
- **Sale Season**: "sale", "season", "peak", "black friday", "holiday", "surge", "spike"
- **Transaction Path**: "path", "flow", "transaction path", "service flow", "architecture"
- **AWS**: "aws", "amazon", "ec2", "eks", "lambda", "rds", "autoscaling"

## Analysis Capabilities

### TPS Analysis

- Calculates current total TPS across merchant's transaction path services
- Projects peak TPS based on sale season multiplier
- Analyzes each service's TPS capacity and requirements
- Identifies services that need scaling
- Provides service-by-service breakdown

### Scaling Recommendations

- Identifies services requiring scaling
- Calculates recommended instance counts
- Determines scaling factors for each service
- Groups scaling by host type (EC2, EKS, Lambda, RDS)
- Considers auto-scaling configurations
- Only includes services in merchant's transaction path

### Cost Analysis

- Calculates current monthly infrastructure costs
- Projects scaled infrastructure costs
- Provides cost breakdown by service
- Includes compute, database, and cache costs
- Calculates cost increase percentage
- Uses AWS pricing (EC2, EKS, RDS, ElastiCache)

### Transaction Path Analysis

- Maps merchant to their transaction path services
- Identifies different transaction types (card, UPI, netbanking, wallet)
- Groups services by transaction path
- Identifies critical services in each path
- Provides service details for each path

### AWS Architect Recommendations

The system generates comprehensive AWS architect recommendations covering:

1. **Auto-scaling Configuration**: For EC2, EKS, Lambda services
2. **Database Scaling Strategy**: RDS read replicas, connection pooling
3. **Caching Strategy**: ElastiCache, CloudFront recommendations
4. **Load Balancing**: Application Load Balancer configuration
5. **Cost Optimization**: Reserved instances, spot instances
6. **High Availability**: Multi-AZ deployment, disaster recovery
7. **Monitoring & Alerting**: CloudWatch setup, alarms
8. **Network Optimization**: VPC, security groups
9. **Implementation Timeline**: Rollout strategy
10. **Rollback Strategy**: Safety measures

## Excel Data Structure

The service reads from `devops_infra_sample.xlsx` with two sheets:

### Sheet 1: Merchant Transaction Paths

Columns:
- `merchant_id`: Merchant identifier (e.g., M1001)
- `transaction_type`: Type of transaction (card, upi, netbanking, wallet)
- `service_name`: Service in the transaction path
- `sequence`: Order of service in the path
- `is_hotpath`: Boolean indicating if service is critical

### Sheet 2: Service Infrastructure

Columns:
- `service_name`: Service identifier
- `aws_region`: AWS region (us-east-1, ap-south-1, etc.)
- `host_type`: Host type (EC2, EKS, Lambda, RDS, ElastiCache)
- `instance_type`: Instance type (m5.large, c5.xlarge, etc.)
- `app_instances`: Current number of instances
- `db_type`: Database type (postgres, mysql, redis, none)
- `db_size_gb`: Database size in GB
- `today_max_tps`: Current maximum TPS
- `tps_per_instance`: TPS capacity per instance
- `tps_supported`: Total TPS supported
- `latency`: Average latency in ms
- `error_rate`: Error rate percentage
- `cpu_util`: CPU utilization percentage
- `memory_util`: Memory utilization percentage
- `scaling_enabled`: Boolean for auto-scaling
- `min_instances`: Minimum instances for auto-scaling
- `max_instances`: Maximum instances for auto-scaling
- `cost_per_hour_per_instance`: Cost per hour per instance
- `storage_iops`: Storage IOPS
- `db_replica_cache_type`: Database replicas and cache type (e.g., "2 redis", "1 none")
- `cache_size_gb`: Cache size in GB
- `cache_tps`: Cache TPS capacity
- `dependencies`: Service dependencies
- `projected_peak_tps`: Projected peak TPS
- `peak_instances`: Recommended instances for peak
- `buffer_multiplier`: Buffer multiplier for scaling

## Service Name Normalization

The system handles abbreviated service names from the transaction paths sheet and maps them to full service names:

- `api-gatewa` → `api-gateway`
- `auth-servic` → `auth-service`
- `card-proce` → `card-processor`
- `payment-g` → `payment-gateway`
- `ledger-serv` → `ledger-service`
- And more...

## Usage Examples

### Example 1: Get TPS Analysis

```bash
curl -X GET "http://localhost:8080/devops/tps-analysis/M1001?saleSeasonMultiplier=5"
```

### Example 2: Get Scaling Recommendations

```bash
curl -X POST http://localhost:8080/devops/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "M1001",
    "query": "What scaling do I need for 5x traffic during sale season?",
    "saleSeasonMultiplier": 5
  }'
```

### Example 3: Get Cost Estimate

```bash
curl -X GET "http://localhost:8080/devops/cost-estimate/M1001?saleSeasonMultiplier=4"
```

### Example 4: Get Transaction Paths

```bash
curl -X GET "http://localhost:8080/devops/transaction-paths/M1001"
```

### Example 5: Get Dashboard

```bash
curl -X GET "http://localhost:8080/devops/dashboard/M1001?saleSeasonMultiplier=5"
```

### Example 6: AWS Architect Recommendations

```bash
curl -X POST http://localhost:8080/devops/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "M1001",
    "query": "Give me AWS architect recommendations for scaling infrastructure"
  }'
```

## Session Management

The DevOps controller uses session management for conversation context:

- Sessions are keyed by `devops_{merchantId}_{sessionId}`
- Maintains conversation history (last 5 messages)
- Enables follow-up questions with context
- Sessions expire after 30 minutes of inactivity

### Follow-up Example

```bash
# First query
curl -X POST http://localhost:8080/devops/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "M1001",
    "query": "What TPS do I need for sale season?"
  }'
# Response includes sessionId

# Follow-up query
curl -X POST http://localhost:8080/devops/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "M1001",
    "query": "What about the cost?",
    "sessionId": "session-id-from-previous-response"
  }'
```

## DevOps Engineer Perspective

The controller is designed from a DevOps engineer's perspective with focus on:

1. **Infrastructure Planning**: 
   - Understand current capacity
   - Project future requirements
   - Plan scaling strategy

2. **Cost Management**:
   - Estimate infrastructure costs
   - Optimize spending
   - Plan budget for sale season

3. **Service Optimization**:
   - Identify services in transaction path
   - Focus scaling on relevant services only
   - Optimize resource allocation

4. **AWS Best Practices**:
   - Get architect recommendations
   - Follow AWS scaling patterns
   - Implement high availability

## Key Features

### Merchant-Specific Analysis

- Only analyzes services in the merchant's transaction path
- Filters scaling recommendations to relevant services
- Calculates costs only for merchant's services
- Provides merchant-specific AWS recommendations

### Excel Data Integration

- Reads merchant transaction paths from Sheet 1
- Reads service infrastructure from Sheet 2
- Handles service name normalization
- Supports flexible Excel structure

### Intelligent Filtering

- Automatically filters to merchant's transaction path
- Only scales services that are actually used
- Reduces unnecessary infrastructure costs
- Focuses recommendations on relevant services

## Error Handling

All endpoints return consistent error responses:

```json
{
  "result": "error",
  "error": "Error message here",
  "merchantId": "M1001"
}
```

Common errors:
- Missing `merchantId`
- Merchant not found in transaction paths
- Excel file not found or malformed
- Service not found in infrastructure data
- Invalid sale season multiplier

## Integration Notes

- The service integrates with:
  - `LLMService`: For generating AWS architect recommendations
  - `ChatSessionService`: For conversation management
  - Apache POI: For reading Excel files

- The service reads from `devops_infra_sample.xlsx` located in:
  - Classpath (src/main/resources/)
  - File system root directory
  - Workspace root directory

- All analysis results include both raw metrics and LLM-generated recommendations for better understanding.

- The system automatically normalizes service names between transaction paths and infrastructure data.

## Frontend Integration Guide

### Recommended UI Components

1. **TPS Dashboard**: Display current vs projected TPS with visual charts
2. **Scaling Table**: Show services needing scaling with before/after instance counts
3. **Cost Breakdown**: Visual cost comparison with charts
4. **Transaction Path Diagram**: Visual flow diagram showing service dependencies
5. **AWS Recommendations Panel**: Expandable sections for each recommendation category
6. **Chat Interface**: Natural language query interface with conversation history

### Sample React Component Structure

```javascript
// TPS Analysis Component
<TPSAnalysis 
  merchantId="M1001"
  saleSeasonMultiplier={5}
  onAnalysisComplete={(data) => {
    // Update UI with analysis results
  }}
/>

// Scaling Recommendations Component
<ScalingRecommendations 
  merchantId="M1001"
  recommendations={scalingData}
/>

// Cost Estimate Component
<CostEstimate 
  merchantId="M1001"
  costAnalysis={costData}
/>

// Transaction Path Visualization
<TransactionPathDiagram 
  merchantId="M1001"
  paths={transactionPaths}
/>
```

### API Integration Example

```javascript
// Fetch TPS Analysis
const fetchTPSAnalysis = async (merchantId, multiplier = 4) => {
  const response = await fetch(
    `http://localhost:8080/devops/tps-analysis/${merchantId}?saleSeasonMultiplier=${multiplier}`
  );
  const data = await response.json();
  return data.data;
};

// Chat Interface
const sendDevOpsQuery = async (merchantId, query, sessionId = null) => {
  const response = await fetch('http://localhost:8080/devops/chat', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      merchantId,
      query,
      sessionId
    })
  });
  const data = await response.json();
  return data;
};
```

## Best Practices

1. **Use Chat Endpoint for Natural Language**: Prefer `/devops/chat` for user queries
2. **Use Specific Endpoints for Dashboards**: Use `/devops/dashboard` for comprehensive views
3. **Cache Merchant Transaction Paths**: Transaction paths don't change frequently
4. **Show Loading States**: Analysis can take a few seconds
5. **Display Recommendations Prominently**: AWS recommendations are valuable insights
6. **Visualize Transaction Paths**: Use diagrams to show service dependencies
7. **Highlight Cost Impact**: Make cost increases visible and clear
8. **Allow Multiplier Adjustment**: Let users adjust sale season multiplier

