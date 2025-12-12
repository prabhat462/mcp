# RCA (Root Cause Analysis) Flow Documentation

## Overview

The RCA flow is an **iterative, multi-step process** that automatically fetches transaction details, logs, code, configurations, and related data, then uses an LLM to analyze and determine the root cause. The LLM can request additional information if needed, and the system will fetch it and refine the analysis.

## Flow Diagram

```
User Request: "find the RCA for this transaction"
    ↓
Step 1: Fetch Transaction Details from Database
    ↓
Step 2: Extract Key Information (merchant_id, transaction_type, timestamp, status)
    ↓
Step 3: Fetch Related Logs (from OpenSearch, ±5 minutes around transaction time)
    ↓
Step 4: Fetch Relevant Code (from ChromaDB, based on transaction type/status)
    ↓
Step 5: Fetch Merchant Configurations (from database)
    ↓
Step 6: Fetch Related Data (recent transactions, etc.)
    ↓
Step 7: Send All Data to LLM for Initial Analysis
    ↓
Step 8: Check if LLM Needs More Information
    ├─ YES → Fetch Additional Data → Send to LLM → Repeat
    └─ NO → Finalize RCA Analysis
    ↓
Return Complete RCA Response
```

## API Endpoints

### 1. Full RCA Endpoint

```bash
POST /mcp/rca
Content-Type: application/json

{
  "transactionId": "TXN123456",
  "prompt": "find the RCA for this transaction",
  "maxIterations": 3,
  "includeCode": true,
  "includeLogs": true,
  "includeConfigs": true
}
```

### 2. Simple RCA Endpoint

```bash
POST /mcp/rca/simple
Content-Type: application/json

{
  "transactionId": "TXN123456",
  "prompt": "find the RCA for this transaction"
}
```

## Detailed Flow Steps

### Step 1: Fetch Transaction Details

The system queries the database to find the transaction:

- Tries multiple table names: `transactions`, `transaction`, `payment`, `payment_transaction`, `txn`
- Tries multiple ID fields: `transaction_id`, `id`, `external_id`
- Returns full transaction record

**Example SQL:**
```sql
SELECT * FROM transactions 
WHERE transaction_id = 'TXN123456' 
   OR id = 'TXN123456' 
LIMIT 1
```

### Step 2: Extract Key Information

From the transaction record, extracts:
- **Merchant ID**: From fields like `merchant_id`, `merchantId`, `merchant`, `merchant_code`, `partner_id`
- **Transaction Type**: From `type`, `transaction_type`, `payment_type`, `txn_type`, `operation_type`
- **Timestamp**: From `created_at`, `timestamp`, `transaction_time`, `created_time`, `date`
- **Status**: From `status`, `transaction_status`, `state`, `payment_status`

### Step 3: Fetch Related Logs

Queries OpenSearch for logs related to the transaction:
- Time range: ±5 minutes around transaction time
- Search query includes: transaction ID, merchant ID, status
- Returns up to 100 log entries

**Example:**
```java
logService.fetchLogs(
    query: "TXN123456 OR MERCHANT001 OR failed",
    startTime: "2024-01-01T12:00:00Z",
    endTime: "2024-01-01T12:10:00Z",
    size: 100
)
```

### Step 4: Fetch Relevant Code

Searches ChromaDB for code related to the transaction:
- Query built from: transaction type + status + keywords
- Returns top 10 relevant code snippets

**Example Query:**
```
"payment failed transaction processing"
```

### Step 5: Fetch Merchant Configurations

Queries database for merchant-specific configurations:
- Tries tables: `merchant_config`, `merchant_configuration`, `merchant_settings`, `partner_config`, `config`
- Also fetches merchant details from `merchant`, `merchants`, `partner`, `partners`

**Example:**
```sql
SELECT * FROM merchant_config 
WHERE merchant_id = 'MERCHANT001'
```

### Step 6: Fetch Related Data

Fetches additional context:
- Recent transactions for the same merchant
- Related records that might provide context

### Step 7: Initial LLM Analysis

Builds a comprehensive context and sends to LLM:

**Context includes:**
- Transaction details (formatted)
- Related logs (with timestamps, levels, messages)
- Relevant code snippets
- Merchant configurations
- Related data

**Prompt:**
```
find the RCA for this transaction

Please analyze the transaction details, related logs, code, and configurations provided above. 
Identify the root cause of any issues. 
If you need additional information (like specific configuration values, related records, or code details), 
please explicitly request it by stating: 'NEED_MORE_DATA: [description of what you need]'. 
Otherwise, provide a comprehensive RCA analysis.
```

### Step 8: Iterative Refinement

The system checks if the LLM response contains requests for more data:

**Detection:**
- Looks for: `NEED_MORE_DATA:`, "need more", "require additional", "missing information", "need to know"
- Extracts what data is needed

**Additional Data Fetching:**
- **Configurations**: Fetches more merchant configs if requested
- **Related Transactions**: Fetches similar transactions if requested
- **Code**: Fetches more code snippets if requested
- **Logs**: Fetches more logs if requested

**Refinement:**
- Sends additional data to LLM with previous analysis
- LLM refines its analysis
- Process repeats (up to `maxIterations` times, default: 3)

**Example Iteration:**

**LLM Response 1:**
```
Based on the transaction details, I can see the transaction failed. 
However, I NEED_MORE_DATA: merchant payment gateway configuration to understand 
why the gateway rejected this transaction.
```

**System Action:**
- Detects `NEED_MORE_DATA`
- Fetches payment gateway configuration
- Sends to LLM with refined prompt

**LLM Response 2:**
```
Now I have the gateway configuration. The transaction failed because the merchant's 
gateway account has a daily limit of $10,000 and this transaction would exceed it. 
The root cause is: Merchant daily limit configuration issue.
```

**System Action:**
- No more data requests detected
- Finalizes analysis

## Response Structure

```json
{
  "result": "success",
  "data": {
    "transactionId": "TXN123456",
    "transactionDetails": {
      "id": "TXN123456",
      "merchant_id": "MERCHANT001",
      "amount": 1000.00,
      "status": "failed",
      "created_at": "2024-01-01T12:05:00Z"
    },
    "relatedLogs": [
      {
        "timestamp": "2024-01-01T12:05:01Z",
        "level": "ERROR",
        "message": "Payment gateway rejected transaction",
        "service": "payment-service"
      }
    ],
    "codeContext": "Relevant code snippets...",
    "merchantConfigs": {
      "merchant_config": [...],
      "merchant_details": {...}
    },
    "relatedData": {
      "recent_transactions": [...]
    },
    "rcaAnalysis": "Root cause: Merchant daily limit exceeded...",
    "iterations": 2,
    "dataFetched": [
      "Transaction details",
      "Related logs (15 entries)",
      "Relevant code snippets",
      "Merchant configurations",
      "Related transaction data",
      "payment gateway configuration"
    ],
    "llmQueries": [
      "Initial analysis prompt...",
      "Refined analysis with gateway config..."
    ]
  }
}
```

## Example Usage

### Frontend Request

```javascript
// User clicks "Find RCA" button for a transaction
const response = await fetch('http://localhost:8080/mcp/rca/simple', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({
    transactionId: 'TXN123456',
    prompt: 'find the RCA for this transaction'
  })
});

const result = await response.json();
console.log(result.data.rcaAnalysis); // Final RCA analysis
console.log(result.data.iterations); // Number of LLM iterations
console.log(result.data.dataFetched); // What data was fetched
```

### cURL Example

```bash
curl -X POST http://localhost:8080/mcp/rca/simple \
  -H "Content-Type: application/json" \
  -d '{
    "transactionId": "TXN123456",
    "prompt": "find the RCA for this transaction"
  }'
```

## Configuration

The RCA flow can be customized:

```json
{
  "transactionId": "TXN123456",
  "prompt": "find the RCA for this transaction",
  "maxIterations": 3,        // Max LLM iterations (default: 3)
  "includeCode": true,       // Include code context (default: true)
  "includeLogs": true,       // Include logs (default: true)
  "includeConfigs": true     // Include configs (default: true)
}
```

## How LLM Requests More Data

The LLM can request additional data by including:

1. **Explicit Request:**
   ```
   NEED_MORE_DATA: merchant payment gateway configuration
   ```

2. **Implicit Request (detected by keywords):**
   - "configuration" or "config" → fetches more configs
   - "related transaction" or "similar transaction" → fetches related transactions
   - "code" or "implementation" → fetches more code
   - "log" or "error log" → fetches more logs

## Benefits

1. **Automatic Data Gathering**: Fetches all relevant data automatically
2. **Iterative Refinement**: LLM can request more information as needed
3. **Comprehensive Analysis**: Combines transaction, logs, code, and configs
4. **Transparent Process**: Tracks what data was fetched and how many iterations
5. **Flexible**: Can include/exclude different data sources

## Database Schema Requirements

For optimal RCA, your database should have:

- **Transaction table**: `transactions`, `transaction`, `payment`, etc.
- **Merchant config table**: `merchant_config`, `merchant_configuration`, etc.
- **Merchant table**: `merchant`, `merchants`, `partner`, etc.

The system will try multiple table/field names automatically.

## Log Format Requirements

OpenSearch logs should have:
- `@timestamp` or `timestamp` field
- `level` or `severity` field
- `message` or `log` field
- `service` or `application` field

## Code Search Requirements

ChromaDB collection should have code documents with:
- Code snippets in `documents`
- Metadata with `file_path`, `description`, `language`

