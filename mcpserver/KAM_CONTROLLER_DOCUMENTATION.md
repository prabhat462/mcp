# Key Account Manager (KAM) Controller Documentation

## Overview

The KAM Controller provides a specialized interface for Key Account Managers to manage merchants, analyze performance metrics, and optimize configurations. It focuses on:

- **Success Rate (SR) Analysis**: Understanding merchant transaction success rates
- **Margin Analysis**: Analyzing revenue, fees, and profit margins
- **Decline Analysis**: Identifying why success rates are going down
- **Configuration Recommendations**: Suggesting config changes to improve performance

## Architecture

### Components

1. **KamController** (`/kam/*`): Main REST controller for KAM endpoints
2. **KamOrchestrationService**: Intelligent routing service that processes queries and routes to appropriate analysis services
3. **KamAnalysisService**: Core analysis service for success rates, margins, and recommendations
4. **KamRequest/KamResponse**: Request/response models for KAM operations

### Key Features

- **Merchant-Centric**: All operations require `merchantId` for context
- **Intelligent Routing**: Automatically determines query intent and routes accordingly
- **Session Management**: Maintains conversation context for follow-up questions
- **Comprehensive Analysis**: Combines database queries, LLM analysis, and code context

## API Endpoints

### 1. Main Chat Endpoint

**Endpoint**: `POST /kam/chat`

**Description**: Unified chat interface for KAM queries. Accepts merchant ID and user query, intelligently routes to appropriate analysis.

**Request**:
```json
{
  "merchantId": "MERCHANT123",
  "query": "Why is my success rate going down?",
  "sessionId": "optional-session-id"
}
```

**Response**:
```json
{
  "result": "success",
  "response": "Based on analysis, your success rate has declined by 5%...",
  "merchantId": "MERCHANT123",
  "sessionId": "session-id",
  "actionType": "sr_decline_analysis",
  "data": {
    "comparison": { ... },
    "recommendations": "..."
  }
}
```

**Query Examples**:
- "What is my success rate?"
- "Show me margins for last 30 days"
- "Why is success rate declining?"
- "Recommend config changes to improve SR"
- "Analyze gateway performance"
- "What are the top failure reasons?"

### 2. Success Rate Analysis

**Endpoint**: `GET /kam/success-rate/{merchantId}`

**Query Parameters**:
- `days` (optional): Number of days to analyze (default: 30)

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "MERCHANT123",
    "metrics": {
      "totalTransactions": 10000,
      "successfulTransactions": 9500,
      "failedTransactions": 500,
      "successRate": 95.0,
      "periodDays": 30,
      "trend": [ ... ],
      "failureReasons": [ ... ],
      "gatewayMetrics": [ ... ]
    },
    "insights": "Your success rate is 95% which is above industry average..."
  }
}
```

### 3. Margin Analysis

**Endpoint**: `GET /kam/margins/{merchantId}`

**Query Parameters**:
- `days` (optional): Number of days to analyze (default: 30)

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "MERCHANT123",
    "metrics": {
      "totalRevenue": 100000.00,
      "totalFees": 5000.00,
      "totalMargin": 95000.00,
      "marginPercentage": 95.0,
      "avgMarginPerTransaction": 9.50,
      "transactionCount": 10000,
      "trend": [ ... ],
      "gatewayMargins": [ ... ]
    },
    "insights": "Your margin percentage is healthy at 95%..."
  }
}
```

### 4. Success Rate Decline Analysis

**Endpoint**: `GET /kam/success-rate-decline/{merchantId}`

**Query Parameters**:
- `days` (optional): Number of days to analyze (default: 30)

**Description**: Analyzes why success rate is declining by comparing current period with previous period.

**Response**:
```json
{
  "result": "success",
  "data": {
    "comparison": {
      "currentSuccessRate": 90.0,
      "previousSuccessRate": 95.0,
      "decline": 5.0,
      "declinePercentage": 5.26,
      "failureTrend": [ ... ],
      "gatewayChanges": [ ... ]
    },
    "merchantConfigs": { ... },
    "codeContext": "...",
    "recommendations": "1. Consider switching primary gateway from GatewayA to GatewayB..."
  }
}
```

### 5. Configuration Recommendations

**Endpoint**: `GET /kam/config-recommendations/{merchantId}`

**Description**: Generates specific configuration recommendations to improve success rates.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "MERCHANT123",
    "currentConfigs": { ... },
    "recommendations": "1. Update gateway routing priority...",
    "successRateAnalysis": { ... },
    "gatewayMetrics": [ ... ]
  }
}
```

### 6. Dashboard Summary

**Endpoint**: `GET /kam/dashboard/{merchantId}`

**Query Parameters**:
- `days` (optional): Number of days to analyze (default: 30)

**Description**: Comprehensive dashboard combining success rate, margins, and decline analysis.

**Response**:
```json
{
  "result": "success",
  "data": {
    "merchantId": "MERCHANT123",
    "periodDays": 30,
    "successRate": { ... },
    "margins": { ... },
    "declineAnalysis": { ... }
  }
}
```

## Intelligent Routing

The KAM controller uses pattern matching and context analysis to route queries:

### Action Types

1. **success_rate_analysis**: Queries about success rates, SR percentages
2. **margin_analysis**: Queries about margins, revenue, fees, profits
3. **sr_decline_analysis**: Queries about declining success rates, why SR is going down
4. **config_recommendation**: Queries about configuration changes, optimizations
5. **gateway_analysis**: Queries about gateway performance
6. **failure_analysis**: Queries about failures, errors, issues
7. **query**: General database queries
8. **general**: Fallback for other queries

### Pattern Detection

- **Success Rate**: "success rate", "sr", "success percentage"
- **Margin**: "margin", "profit", "revenue", "fee", "commission"
- **Decline**: "decline", "decrease", "drop", "going down", "why down"
- **Config**: "config", "configuration", "recommend", "suggest", "improve"
- **Gateway**: "gateway", "payment gateway", "pg"
- **Failure**: "failure", "fail", "error", "issue", "problem"

## Analysis Capabilities

### Success Rate Analysis

- Calculates total, successful, and failed transactions
- Computes success rate percentage
- Provides daily trend breakdown
- Analyzes failure reasons breakdown
- Compares gateway-wise success rates
- Generates LLM-powered insights

### Margin Analysis

- Calculates total revenue and fees
- Computes margin and margin percentage
- Provides average margin per transaction
- Shows daily margin trend
- Compares gateway-wise margins
- Generates optimization insights

### Decline Analysis

- Compares current vs previous period success rates
- Identifies decline percentage
- Analyzes failure reason trends
- Tracks gateway performance changes
- Reviews merchant configurations
- Considers routing code context
- Generates actionable recommendations

### Configuration Recommendations

- Reviews current merchant configurations
- Analyzes success rate patterns
- Evaluates gateway performance
- Considers routing logic from codebase
- Provides specific, actionable recommendations:
  - Gateway routing changes
  - Retry configurations
  - Timeout settings
  - Gateway priority adjustments
  - Other optimizations

## Database Schema Assumptions

The service tries multiple table/column name variations to work with different schemas:

### Transaction Tables
- `transactions`, `transaction`, `payment`, `payment_transaction`, `txn`

### Status Fields
- `status`, `transaction_status`, `state`, `payment_status`

### Success Values
- `SUCCESS`, `success`, `SUCCEEDED`, `COMPLETED`, `completed`, `APPROVED`, `approved`

### Amount/Fee Fields
- Amount: `amount`, `transaction_amount`, `value`, `total_amount`
- Fee: `fee`, `transaction_fee`, `commission`, `charge`, `mcp_fee`

### Merchant Config Tables
- `merchant_config`, `merchant_configuration`, `merchant_settings`, `partner_config`, `config`

### Merchant Tables
- `merchant`, `merchants`, `partner`, `partners`

## Usage Examples

### Example 1: Check Success Rate

```bash
curl -X POST http://localhost:8080/kam/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "MERCHANT123",
    "query": "What is my success rate for the last 30 days?"
  }'
```

### Example 2: Analyze Decline

```bash
curl -X POST http://localhost:8080/kam/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "MERCHANT123",
    "query": "Why is my success rate going down?"
  }'
```

### Example 3: Get Config Recommendations

```bash
curl -X POST http://localhost:8080/kam/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "MERCHANT123",
    "query": "What config changes should I make to improve success rate?"
  }'
```

### Example 4: Margin Analysis

```bash
curl -X GET "http://localhost:8080/kam/margins/MERCHANT123?days=30"
```

### Example 5: Dashboard

```bash
curl -X GET "http://localhost:8080/kam/dashboard/MERCHANT123?days=30"
```

## Session Management

The KAM controller uses session management for conversation context:

- Sessions are keyed by `merchantId_sessionId`
- Maintains conversation history (last 20 messages)
- Enables follow-up questions with context
- Sessions expire after 30 minutes of inactivity

### Follow-up Example

```bash
# First query
curl -X POST http://localhost:8080/kam/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "MERCHANT123",
    "query": "What is my success rate?"
  }'
# Response includes sessionId

# Follow-up query
curl -X POST http://localhost:8080/kam/chat \
  -H "Content-Type: application/json" \
  -d '{
    "merchantId": "MERCHANT123",
    "query": "What about margins?",
    "sessionId": "session-id-from-previous-response"
  }'
```

## Key Account Manager Perspective

The controller is designed from a KAM's perspective with focus on:

1. **Increasing Success Rates**: 
   - Identify decline causes
   - Recommend gateway routing changes
   - Suggest retry/timeout optimizations

2. **Improving Margins**:
   - Analyze revenue vs fees
   - Compare gateway margins
   - Identify optimization opportunities

3. **Helping Merchants**:
   - Understand why SR is declining
   - Provide actionable config recommendations
   - Explain failure patterns
   - Suggest gateway optimizations

## Error Handling

All endpoints return consistent error responses:

```json
{
  "result": "error",
  "error": "Error message here",
  "merchantId": "MERCHANT123"
}
```

Common errors:
- Missing `merchantId`
- Merchant not found
- Database query failures
- LLM service unavailable

## Integration Notes

- The service integrates with:
  - `DatabaseQueryService`: For querying transaction data
  - `LLMService`: For generating insights and recommendations
  - `VectorDatabaseService`: For code context retrieval
  - `ChatSessionService`: For conversation management

- The service is designed to work with flexible database schemas by trying multiple table/column name variations.

- All analysis results include both raw metrics and LLM-generated insights for better understanding.

