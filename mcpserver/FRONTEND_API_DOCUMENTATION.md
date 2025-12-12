# Frontend API Documentation - MCP Server

## Table of Contents

1. [Overview](#overview)
2. [Base URL & Authentication](#base-url--authentication)
3. [API Endpoints](#api-endpoints)
   - [Chat Interface (Unified Endpoint) ⭐ RECOMMENDED](#chat-interface-unified-endpoint--recommended-for-chatbot-ui)
   - [Database Query APIs](#database-query-apis)
   - [Schema Discovery APIs](#schema-discovery-apis)
   - [Code Search APIs](#code-search-apis)
   - [Log Search APIs](#log-search-apis)
   - [RCA (Root Cause Analysis) APIs](#rca-root-cause-analysis-apis)
   - [LLM Analysis APIs](#llm-analysis-apis)
   - [Tools & Utilities](#tools--utilities)
4. [Real-time Updates (SSE)](#real-time-updates-sse)
5. [Error Handling](#error-handling)
6. [UI/UX Design Considerations](#uiux-design-considerations)
7. [Feature Matrix](#feature-matrix)
8. [Integration Examples](#integration-examples)

---

## Overview

The MCP Server provides a comprehensive API for **Payment Aggregator** platforms (like PayU) to:
- **Intelligent Transaction Queries**: Natural language queries for payment transactions, merchants, and gateways
- **Code Search**: Semantic search in payment processing codebase using ChromaDB
- **Log Analysis**: Search and analyze payment gateway logs from OpenSearch
- **Root Cause Analysis**: Automated RCA for failed transactions - identify why payments failed, which gateway was used, gateway availability, and related issues
- **LLM Integration**: AI-powered analysis of payment failures and transaction patterns

**Base URL**: `http://localhost:8080/mcp`

**Content-Type**: `application/json` (for POST requests)

**Domain Context**: Payment Aggregator Platform
- Transactions, Payments, Refunds
- Payment Gateways (Razorpay, Stripe, PayU, etc.)
- Merchants and Merchant Configurations
- Gateway Routing and Failover
- Transaction Status and Error Codes

---

## Base URL & Authentication

Currently, the API does not require authentication. All endpoints are publicly accessible.

**Base URL**: `http://localhost:8080/mcp`

**Headers**:
```javascript
{
  "Content-Type": "application/json"
}
```

---

## API Endpoints

### Chat Interface (Unified Endpoint) ⭐ **RECOMMENDED FOR CHATBOT UI**

#### 0. Chat Endpoint (Intelligent Routing)

**Endpoint**: `POST /mcp/chat`

**Description**: **This is the primary endpoint for chatbot interfaces.** It accepts natural language messages and automatically routes them to the appropriate service (query, RCA, log search, code search, etc.). The server intelligently determines the user's intent and handles follow-up questions through session management.

**Key Features**:
- **Intelligent Routing**: Automatically determines which service to call based on message content
- **Session Management**: Maintains conversation context for follow-up questions
- **Context-Aware**: Understands references to previous messages in the conversation
- **No Need to Know Specific Endpoints**: Frontend just sends messages, server handles routing

**Request Body**:
```json
{
  "message": "Find RCA for transaction TXN20240101123456",
  "sessionId": "optional-session-id-for-context"
}
```

**Response** (Success):
```json
{
  "result": "success",
  "response": "Root cause: Gateway timeout occurred. The transaction TXN20240101123456 failed because Razorpay gateway did not respond within the 30-second timeout period...",
  "sessionId": "abc123-session-id",
  "actionType": "rca",
  "data": {
    "transactionId": "TXN20240101123456",
    "rcaAnalysis": "...",
    "transactionDetails": {...},
    "relatedLogs": [...]
  },
  "conversationHistory": [
    {
      "role": "user",
      "content": "Find RCA for transaction TXN20240101123456",
      "timestamp": "2024-01-01T12:00:00",
      "actionType": null
    },
    {
      "role": "assistant",
      "content": "Root cause: Gateway timeout...",
      "timestamp": "2024-01-01T12:00:05",
      "actionType": "rca"
    }
  ]
}
```

**Response** (Error):
```json
{
  "result": "error",
  "error": "Failed to process your request: Transaction not found",
  "sessionId": "abc123-session-id"
}
```

**How It Works**:

1. **First Message**: User sends a message without `sessionId` (or with null)
   ```json
   {
     "message": "Find RCA for transaction TXN20240101123456"
   }
   ```
   - Server creates a new session
   - Analyzes message to determine intent (RCA in this case)
   - Routes to RCA service
   - Returns response with `sessionId`

2. **Follow-up Questions**: User sends follow-up with `sessionId`
   ```json
   {
     "message": "What about the gateway status?",
     "sessionId": "abc123-session-id"
   }
   ```
   - Server retrieves conversation history
   - Understands context (previous RCA about transaction)
   - Routes appropriately (might query gateway status or provide more details)
   - Maintains conversation context

**Supported Action Types** (automatically detected):
- `rca` - Root Cause Analysis for transactions
- `query` - Database queries
- `log_search` - Log searches
- `code_search` - Code searches
- `schema` - Schema information
- `analyze` - Data analysis
- `general` - General queries

**Example Usage**:
```javascript
// Initialize chat session
let sessionId = null;

async function sendChatMessage(message) {
  const response = await fetch('http://localhost:8080/mcp/chat', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      message: message,
      sessionId: sessionId // null for first message, then use returned sessionId
    })
  });
  
  const data = await response.json();
  
  // Store sessionId for follow-up questions
  if (data.sessionId) {
    sessionId = data.sessionId;
  }
  
  // Display response
  displayMessage(data.response);
  
  // Show action type and data if available
  if (data.actionType === 'rca' && data.data) {
    displayRcaDetails(data.data);
  } else if (data.actionType === 'query' && data.data) {
    displayQueryResults(data.data);
  }
  
  return data;
}

// Usage examples:
// First message - no sessionId needed
await sendChatMessage("Find RCA for transaction TXN20240101123456");

// Follow-up question - uses sessionId for context
await sendChatMessage("What about the gateway status?");
await sendChatMessage("Show me the related logs");
await sendChatMessage("Explain the failure reason in simple terms");
```

**Chatbot UI Integration**:
```javascript
// React example
const [messages, setMessages] = useState([]);
const [sessionId, setSessionId] = useState(null);

const handleSendMessage = async (userMessage) => {
  // Add user message to UI
  setMessages(prev => [...prev, { role: 'user', content: userMessage }]);
  
  // Show loading
  setMessages(prev => [...prev, { role: 'assistant', content: '...', loading: true }]);
  
  try {
    const response = await fetch('http://localhost:8080/mcp/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        message: userMessage,
        sessionId: sessionId
      })
    });
    
    const data = await response.json();
    
    // Update sessionId
    if (data.sessionId) {
      setSessionId(data.sessionId);
    }
    
    // Replace loading message with actual response
    setMessages(prev => {
      const newMessages = [...prev];
      newMessages[newMessages.length - 1] = {
        role: 'assistant',
        content: data.response,
        actionType: data.actionType,
        data: data.data
      };
      return newMessages;
    });
  } catch (error) {
    // Handle error
    setMessages(prev => {
      const newMessages = [...prev];
      newMessages[newMessages.length - 1] = {
        role: 'assistant',
        content: 'Error: ' + error.message
      };
      return newMessages;
    });
  }
};
```

**Session Management**:
- Sessions are automatically created on first message
- Sessions expire after 30 minutes of inactivity
- Session history is maintained (last 20 messages)
- Follow-up questions use conversation context automatically
- You can start a new conversation by not providing `sessionId`

**Benefits for Frontend**:
1. ✅ **Single Endpoint**: No need to know which specific endpoint to call
2. ✅ **Intelligent Routing**: Server figures out what the user wants
3. ✅ **Context Management**: Follow-up questions work naturally
4. ✅ **Simpler Integration**: Just send messages, get responses
5. ✅ **Better UX**: Natural conversation flow

---

### Database Query APIs

#### 1. Query Database (Natural Language)

**Endpoint**: `POST /mcp/query`

**Description**: Converts natural language prompts into SQL queries for payment transaction data. Perfect for querying transactions, merchants, gateways, and payment-related data.

**Request Body**:
```json
{
  "method": "query",
  "params": {
    "prompt": "Show me all failed transactions from merchant M12345 in the last 24 hours"
  }
}
```

**Response** (Success):
```json
{
  "result": "success",
  "data": [
    {
      "transaction_id": "TXN20240101123456",
      "merchant_id": "M12345",
      "amount": 1000.00,
      "currency": "INR",
      "status": "FAILED",
      "gateway": "razorpay",
      "failure_reason": "INSUFFICIENT_FUNDS",
      "created_at": "2024-01-01T12:00:00Z"
    }
  ]
}
```

**Response** (Error):
```json
{
  "result": "error",
  "error": "Failed to execute query: Table 'transactions' doesn't exist"
}
```

**Payment Domain Examples**:
- "Show all successful transactions above 10000 INR today"
- "Find transactions that failed due to gateway timeout"
- "Get all refunds processed for merchant M12345"
- "Show active payment gateways for merchant M12345"
- "Find transactions routed to Razorpay that failed"

**UI Considerations**:
- Show loading state while query executes
- Display results in a transaction table/grid format
- Support pagination for large result sets
- Show query execution time
- Display generated SQL query (for debugging)
- Color-code transaction status (SUCCESS=green, FAILED=red, PENDING=yellow)
- Show gateway icons/logos
- Display amount with currency formatting

**Example Usage**:
```javascript
async function queryTransactions(prompt) {
  const response = await fetch('http://localhost:8080/mcp/query', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      method: 'query',
      params: { prompt }
    })
  });
  return await response.json();
}

// Usage examples:
// queryTransactions("Show failed transactions from Razorpay gateway")
// queryTransactions("Get all pending refunds for merchant M12345")
// queryTransactions("Find transactions where gateway was down")
```

---

#### 2. Query with Analysis

**Endpoint**: `POST /mcp/query-with-analysis`

**Description**: Executes a payment transaction query, searches for relevant payment processing code, and sends everything to LLM for analysis. Perfect for analyzing payment patterns, gateway performance, and failure trends.

**Request Body**:
```json
{
  "method": "query_with_analysis",
  "params": {
    "prompt": "Find all failed transactions from Razorpay gateway in the last week"
  }
}
```

**Response**:
```json
{
  "result": "success",
  "data": {
    "queryResults": [
      { 
        "transaction_id": "TXN20240101123456",
        "merchant_id": "M12345",
        "amount": 1000.00,
        "gateway": "razorpay",
        "status": "FAILED",
        "failure_reason": "GATEWAY_TIMEOUT",
        "created_at": "2024-01-01T12:00:00Z"
      }
    ],
    "codeContext": "Relevant code snippets:\n\n[1] PaymentGatewayService.java - Razorpay integration...",
    "analysis": "Based on the query results, there were 45 failed transactions from Razorpay in the last week. The primary failure reason is GATEWAY_TIMEOUT (60%), followed by INSUFFICIENT_FUNDS (25%). The analysis suggests potential gateway connectivity issues or high load during peak hours..."
  }
}
```

**Payment Domain Examples**:
- "Analyze failed transactions by gateway"
- "Find payment gateway performance metrics"
- "Analyze refund patterns for merchant M12345"
- "Compare success rates across different gateways"

**UI Considerations**:
- Three-section layout: Transaction Results, Payment Code Context, Analysis
- Show loading states for each section
- Collapsible sections for code context
- Highlight key insights in analysis (failure rates, gateway performance)
- Show gateway-specific metrics and charts
- Display failure reason breakdown

---

### Schema Discovery APIs

#### 3. Get Database Schema

**Endpoint**: `GET /mcp/schema`

**Description**: Returns complete payment aggregator database schema including transaction tables, merchant tables, gateway configurations, and their relationships.

**Request**: No body required

**Response**:
```json
{
  "result": "success",
  "data": "Table: transactions\nColumns:\n  - transaction_id (varchar) [PRIMARY KEY] [NOT NULL]\n  - merchant_id (varchar) [NOT NULL]\n  - amount (decimal) [NOT NULL]\n  - currency (varchar)\n  - status (varchar) [NOT NULL]\n  - gateway (varchar)\n  - failure_reason (varchar)\n  - created_at (timestamp)\nForeign Keys:\n  - merchant_id -> merchants.merchant_id\n  - gateway -> payment_gateways.gateway_code\n\nTable: merchants\nColumns:\n  - merchant_id (varchar) [PRIMARY KEY]\n  - merchant_name (varchar)\n  - active_gateways (json)\n  - routing_config (json)\n\nTable: payment_gateways\nColumns:\n  - gateway_code (varchar) [PRIMARY KEY]\n  - gateway_name (varchar)\n  - status (varchar)\n  - is_active (boolean)\n..."
}
```

**Response** (Formatted):
The data is a string containing formatted schema information. You can parse it or display as-is.

**Payment Domain Tables Typically Include**:
- `transactions` - Payment transaction records
- `merchants` - Merchant information and configurations
- `payment_gateways` - Gateway details and status
- `gateway_routing` - Gateway routing rules
- `refunds` - Refund transaction records
- `merchant_gateway_config` - Merchant-specific gateway settings
- `transaction_logs` - Detailed transaction logs

**UI Considerations**:
- Visual schema diagram (ER diagram) showing payment flow
- Expandable/collapsible table nodes
- Show relationships with lines/arrows (merchants → transactions → gateways)
- Search/filter tables
- Export schema as image/PDF
- Color-code by table type (transactions, merchants, gateways)
- Highlight key payment flow relationships

**Example Usage**:
```javascript
async function getPaymentSchema() {
  const response = await fetch('http://localhost:8080/mcp/schema');
  const data = await response.json();
  return data.data; // String containing payment schema description
}

// Use this to understand payment data structure:
// - Transaction fields and relationships
// - Merchant configurations
// - Gateway routing rules
// - Refund processing structure
```

---

### Code Search APIs

#### 4. Search Code

**Endpoint**: `POST /mcp/code-search`

**Description**: Searches for relevant payment processing code snippets in ChromaDB vector database. Useful for finding gateway integration code, payment routing logic, failure handling, and transaction processing code.

**Request Body**:
```json
{
  "method": "code_search",
  "params": {
    "query": "razorpay gateway payment processing"
  }
}
```

**Alternative** (using prompt):
```json
{
  "method": "code_search",
  "params": {
    "prompt": "payment gateway timeout handling"
  }
}
```

**Response**:
```json
{
  "result": "success",
  "data": "Relevant code snippets:\n\n[1] src/payment/gateway/RazorpayGatewayService.java (Score: 0.95)\nDescription: Razorpay payment gateway integration and processing\nCode:\npublic class RazorpayGatewayService {\n  public PaymentResponse processPayment(PaymentRequest request) {\n    // Gateway API call\n    // Error handling\n    // Timeout management\n  }\n}\n\n[2] src/payment/routing/GatewayRouter.java (Score: 0.87)\nDescription: Payment gateway routing and failover logic\n..."
}
```

**Payment Domain Code Search Examples**:
- "razorpay payment processing"
- "gateway failover logic"
- "transaction failure handling"
- "merchant gateway configuration"
- "payment retry mechanism"
- "refund processing code"
- "gateway timeout handling"

**UI Considerations**:
- Code viewer with syntax highlighting
- Show relevance scores
- File path breadcrumbs (highlight payment/gateway directories)
- Line numbers
- Copy code button
- Filter by language
- Show code snippets in cards/list
- Expandable code blocks
- Highlight gateway-specific code sections

---

### Log Search APIs

#### 5. Search Logs

**Endpoint**: `POST /mcp/logs/search`

**Description**: Searches payment gateway and transaction processing logs in OpenSearch. Essential for debugging payment failures, gateway issues, and transaction processing errors.

**Request Body**:
```json
{
  "query": "razorpay gateway timeout",
  "level": "ERROR",
  "service": "payment-service",
  "startTime": "2024-01-01T00:00:00Z",
  "endTime": "2024-01-01T23:59:59Z",
  "size": 50
}
```

**All fields are optional** except you should provide at least one filter.

**Response**:
```json
{
  "result": "success",
  "data": {
    "logs": [
      {
        "id": "log-123",
        "timestamp": "2024-01-01T12:00:00Z",
        "level": "ERROR",
        "message": "Razorpay gateway timeout for transaction TXN20240101123456",
        "service": "payment-service",
        "logger": "com.payu.gateway.RazorpayGatewayService",
        "thread": "payment-worker-1",
        "metadata": {
          "transaction_id": "TXN20240101123456",
          "gateway": "razorpay",
          "merchant_id": "M12345",
          "timeout_duration": "30s",
          "exception": "GatewayTimeoutException",
          "stackTrace": "..."
        },
        "source": "payment-server-01"
      }
    ],
    "count": 1,
    "summary": "Total logs: 1\n\nLog levels:\n  ERROR: 1\n\nServices:\n  payment-service: 1"
  }
}
```

**Payment Domain Log Search Examples**:
- Search by transaction ID: `"query": "TXN20240101123456"`
- Search by gateway: `"query": "razorpay", "service": "payment-service"`
- Search gateway errors: `"level": "ERROR", "query": "gateway"`
- Search payment failures: `"query": "payment failed", "level": "ERROR"`
- Search by merchant: `"query": "merchant M12345"`

**UI Considerations**:
- Log viewer with color-coding by level (ERROR=red, WARN=yellow, INFO=blue, DEBUG=gray)
- Time range picker (critical for payment transaction analysis)
- Level filter chips/buttons
- Service dropdown/autocomplete (payment-service, gateway-service, etc.)
- Gateway filter dropdown (Razorpay, Stripe, PayU, etc.)
- Transaction ID search/link
- Log table with sortable columns
- Expandable rows for full log details (show transaction_id, gateway, merchant_id)
- Export logs as CSV/JSON
- Real-time log streaming option
- Log aggregation charts (gateway error rates, service breakdown)
- Link logs to transaction details
- Highlight payment-related metadata (transaction_id, gateway, amount)

---

#### 6. Get Recent Logs

**Endpoint**: `GET /mcp/logs/recent?minutes=60&size=50`

**Description**: Gets recent payment gateway and transaction processing logs. Useful for monitoring real-time payment issues.

**Query Parameters**:
- `minutes` (optional, default: 60): Number of minutes to look back
- `size` (optional): Number of results

**Response**: Same format as `/mcp/logs/search`

**UI Considerations**:
- Quick filter buttons (Last 15 min, 1 hour, 24 hours)
- Auto-refresh option (critical for payment monitoring)
- Live indicator when streaming
- Gateway status indicators
- Transaction failure alerts
- Real-time dashboard for payment health

---

#### 7. Get Logs by Level

**Endpoint**: `GET /mcp/logs/level/{level}?size=100`

**Description**: Gets payment logs filtered by level. Useful for finding all payment errors or warnings.

**Path Parameters**:
- `level`: Log level (ERROR, WARN, INFO, DEBUG)

**Query Parameters**:
- `size` (optional): Number of results

**Response**: Same format as `/mcp/logs/search`

**Payment Use Cases**:
- `ERROR`: Find all payment failures, gateway errors
- `WARN`: Gateway timeouts, retry attempts, rate limits
- `INFO`: Successful payments, gateway responses
- `DEBUG`: Detailed payment processing steps

---

#### 8. Get Logs by Service

**Endpoint**: `GET /mcp/logs/service/{service}?size=100`

**Description**: Gets logs filtered by payment service name.

**Path Parameters**:
- `service`: Service name (e.g., `payment-service`, `gateway-service`, `routing-service`)

**Query Parameters**:
- `size` (optional): Number of results

**Response**: Same format as `/mcp/logs/search`

**Payment Services Typically Include**:
- `payment-service`: Core payment processing
- `gateway-service`: Gateway integration layer
- `routing-service`: Gateway routing and failover
- `refund-service`: Refund processing
- `merchant-service`: Merchant management

---

### RCA (Root Cause Analysis) APIs

#### 9. Perform RCA (Standard)

**Endpoint**: `POST /mcp/rca`

**Description**: Performs complete Root Cause Analysis for a **failed payment transaction**. Analyzes why the transaction failed, which gateway was used, gateway availability, merchant configurations, and related payment processing issues.

**Request Body**:
```json
{
  "transactionId": "TXN20240101123456",
  "prompt": "find the RCA for this failed payment transaction",
  "maxIterations": 3,
  "includeCode": true,
  "includeLogs": true,
  "includeConfigs": true
}
```

**Response**:
```json
{
  "result": "success",
  "data": {
    "transactionId": "TXN20240101123456",
    "transactionDetails": {
      "transaction_id": "TXN20240101123456",
      "merchant_id": "M12345",
      "amount": 1000.00,
      "currency": "INR",
      "status": "FAILED",
      "gateway": "razorpay",
      "failure_reason": "GATEWAY_TIMEOUT",
      "created_at": "2024-01-01T12:05:00Z"
    },
    "relatedLogs": [
      {
        "timestamp": "2024-01-01T12:05:01Z",
        "level": "ERROR",
        "message": "Razorpay gateway timeout after 30 seconds",
        "service": "payment-service",
        "metadata": {
          "transaction_id": "TXN20240101123456",
          "gateway": "razorpay",
          "timeout_duration": "30s"
        }
      }
    ],
    "codeContext": "Relevant payment processing code snippets...",
    "merchantConfigs": {
      "merchant_config": [
        {
          "merchant_id": "M12345",
          "active_gateways": ["razorpay", "stripe", "payu"],
          "routing_config": {
            "primary_gateway": "razorpay",
            "failover_enabled": true,
            "timeout": 30
          }
        }
      ],
      "merchant_details": {
        "merchant_id": "M12345",
        "merchant_name": "Acme Corp",
        "daily_limit": 1000000.00
      }
    },
    "relatedData": {
      "recent_transactions": [
        {
          "transaction_id": "TXN20240101123455",
          "status": "SUCCESS",
          "gateway": "razorpay",
          "created_at": "2024-01-01T12:04:00Z"
        }
      ],
      "gateway_status": {
        "razorpay": {
          "status": "ACTIVE",
          "response_time": "2.5s",
          "success_rate": "98.5%"
        }
      }
    },
    "rcaAnalysis": "Root cause: Gateway timeout occurred. The transaction TXN20240101123456 failed because Razorpay gateway did not respond within the 30-second timeout period. Analysis shows:\n1. Gateway was active but experiencing high latency (2.5s average response time)\n2. Transaction occurred during peak hours (12:05 PM)\n3. No failover was triggered despite failover being enabled\n4. Recent transactions from same merchant succeeded, indicating intermittent gateway issue\n\nRecommendation: Implement automatic failover to secondary gateway (Stripe) when timeout occurs, or increase timeout for Razorpay during peak hours.",
    "iterations": 2,
    "dataFetched": [
      "Transaction details",
      "Related logs (15 entries)",
      "Relevant payment processing code snippets",
      "Merchant configurations",
      "Gateway routing configuration",
      "Related transaction data",
      "Gateway status and availability"
    ],
    "llmQueries": [
      "Initial analysis prompt...",
      "Refined analysis with gateway status and routing config..."
    ]
  }
}
```

**UI Considerations**:
- Multi-step progress indicator
- Show each data source being fetched (transaction, logs, gateway status, merchant config)
- Display analysis in readable format with payment-specific insights
- Show iteration count
- Expandable sections for logs, code, merchant configs, gateway status
- Export RCA report as PDF (include transaction details, gateway info)
- Share/print functionality
- **Payment-specific UI elements**:
  - Transaction status badge (FAILED/SUCCESS/PENDING)
  - Gateway logo/icon
  - Amount with currency
  - Failure reason highlight
  - Gateway availability indicator
  - Merchant configuration summary
  - Related transactions timeline
  - Gateway performance metrics

---

#### 10. Perform RCA (Simple)

**Endpoint**: `POST /mcp/rca/simple`

**Description**: Simplified RCA endpoint for payment transaction failure analysis with fewer required parameters.

**Request Body**:
```json
{
  "transactionId": "TXN20240101123456",
  "prompt": "find the RCA for this failed payment transaction"
}
```

**Response**: Same as `/mcp/rca`

**Payment Use Cases**:
- Quick RCA for failed transactions
- Analyze why payment was rejected
- Check gateway availability and routing
- Understand merchant configuration impact

---

#### 11. Perform RCA with Real-time Progress (SSE)

**Endpoint**: `GET /mcp/rca/stream/{transactionId}`

**Description**: Performs payment transaction RCA with Server-Sent Events for real-time progress updates. Shows step-by-step analysis of why payment failed, which gateway was used, and related issues.

**Path Parameters**:
- `transactionId`: Payment transaction ID (e.g., "TXN20240101123456")

**Query Parameters**:
- `prompt` (optional, default: "find the RCA for this failed payment transaction")
- `maxIterations` (optional, default: 3)
- `includeCode` (optional, default: true): Include payment processing code
- `includeLogs` (optional, default: true): Include gateway and payment logs
- `includeConfigs` (optional, default: true): Include merchant and gateway configs

**Response**: Server-Sent Events stream

**Event Types**:
- `STEP_STARTED`: A step has started
- `STEP_COMPLETED`: A step has completed
- `DATA_FETCHED`: Data has been retrieved
- `LLM_QUERY`: LLM is processing
- `ERROR`: An error occurred
- `COMPLETE`: Final result ready

**Event Format**:
```json
{
  "eventType": "STEP_STARTED",
  "step": "TRANSACTION_FETCH",
  "message": "Fetching payment transaction details from database...",
  "progress": 10,
  "timestamp": 1704110400000,
  "data": {
    "transaction_id": "TXN20240101123456",
    "status": "FAILED",
    "gateway": "razorpay"
  }
}
```

**Payment-Specific Progress Steps**:
1. **TRANSACTION_FETCH** (10-20%): Fetching payment transaction details
2. **LOGS_FETCH** (25-35%): Fetching gateway and payment service logs
3. **CODE_FETCH** (40-50%): Searching payment processing code
4. **CONFIG_FETCH** (55-65%): Fetching merchant and gateway configurations
5. **LLM_ANALYSIS** (70-80%): Analyzing payment failure with LLM
6. **LLM_ITERATION** (80-95%): Refining analysis with additional data
7. **FINALIZATION** (100%): RCA complete

**UI Considerations**:
- Progress bar (0-100%)
- Step-by-step indicator with payment-specific steps
- Real-time event log showing gateway, transaction, merchant info
- Animated transitions between steps
- Success/error indicators
- Final result display when COMPLETE event received
- **Payment-specific UI**:
  - Show transaction amount and currency
  - Display gateway being analyzed
  - Show merchant name/ID
  - Highlight failure reason
  - Gateway status indicators
  - Merchant configuration summary

**Example Usage**:
```javascript
const transactionId = 'TXN20240101123456';
const eventSource = new EventSource(
  `http://localhost:8080/mcp/rca/stream/${transactionId}?prompt=find%20the%20RCA%20for%20this%20failed%20payment`
);

eventSource.addEventListener('STEP_STARTED', (event) => {
  const progress = JSON.parse(event.data);
  updateProgressBar(progress.progress);
  addToEventLog(progress);
  // Show payment-specific info if available
  if (progress.data?.gateway) {
    showGatewayInfo(progress.data.gateway);
  }
});

eventSource.addEventListener('COMPLETE', (event) => {
  const result = JSON.parse(event.data);
  displayPaymentRcaResult(result);
  eventSource.close();
});
```

---

#### 12. Perform RCA with Real-time Progress (POST)

**Endpoint**: `POST /mcp/rca/stream`

**Description**: Same as GET but with POST body for more complex payment transaction RCA requests.

**Request Body**:
```json
{
  "transactionId": "TXN20240101123456",
  "prompt": "find the RCA for this failed payment transaction - analyze gateway availability and routing",
  "maxIterations": 3,
  "includeCode": true,
  "includeLogs": true,
  "includeConfigs": true
}
```

**Response**: Server-Sent Events stream (same as GET endpoint)

**Payment-Specific Prompts**:
- "Why did this payment transaction fail?"
- "Analyze gateway availability and routing for this transaction"
- "Check if gateway was down when this transaction was processed"
- "Find why payment was rejected and which gateway was used"

---

### LLM Analysis APIs

#### 13. Analyze Data

**Endpoint**: `POST /mcp/analyze`

**Description**: Sends payment transaction data to LLM for analysis with a custom prompt. Useful for analyzing payment patterns, gateway performance, failure trends, and merchant behavior.

**Request Body**:
```json
{
  "method": "analyze",
  "params": {
    "context": "Gateway performance data: Razorpay - Success: 95%, Timeout: 3%, Rejected: 2%. Stripe - Success: 98%, Timeout: 1%, Rejected: 1%. PayU - Success: 92%, Timeout: 5%, Rejected: 3%",
    "prompt": "What are the trends in gateway performance? Which gateway should be prioritized for routing?"
  }
}
```

**Response**:
```json
{
  "result": "success",
  "data": "The gateway performance analysis shows Stripe has the highest success rate (98%) with minimal timeouts (1%). Razorpay follows with 95% success rate but has slightly higher timeout rate (3%). PayU has the lowest success rate (92%) with highest timeout rate (5%). Recommendation: Prioritize Stripe as primary gateway, use Razorpay as secondary, and consider reviewing PayU integration for timeout issues..."
}
```

**Payment Domain Analysis Examples**:
- "Analyze payment failure patterns by gateway"
- "Compare gateway success rates and identify issues"
- "Analyze merchant transaction trends"
- "Identify peak failure times and gateway performance"
- "Analyze refund patterns and reasons"

**UI Considerations**:
- Input area for payment data context (transaction data, gateway metrics, etc.)
- Prompt input field with payment-specific suggestions
- Loading indicator during analysis
- Formatted output display with payment insights
- Copy to clipboard
- Regenerate analysis option
- **Payment-specific features**:
  - Gateway comparison charts
  - Failure rate visualization
  - Merchant performance metrics
  - Time-based analysis (peak hours, days)

---

### Tools & Utilities

#### 14. List Available Tools

**Endpoint**: `POST /mcp/tools/list`

**Description**: Returns list of all available MCP tools with their schemas.

**Request Body**: None required (but POST method)

**Response**:
```json
{
  "query": {
    "name": "query",
    "description": "Query the database using natural language",
    "inputSchema": {
      "type": "object",
      "properties": {
        "prompt": {
          "type": "string",
          "description": "Natural language query"
        }
      }
    }
  },
  "code_search": {
    "name": "code_search",
    "description": "Search for relevant code in vector database",
    "inputSchema": {
      "type": "object",
      "properties": {
        "query": {
          "type": "string",
          "description": "Code search query"
        }
      }
    }
  },
  "log_search": {
    "name": "log_search",
    "description": "Search logs from OpenSearch",
    "inputSchema": {
      "type": "object",
      "properties": {
        "query": { "type": "string" },
        "level": { "type": "string" },
        "service": { "type": "string" },
        "startTime": { "type": "string" },
        "endTime": { "type": "string" },
        "size": { "type": "integer" }
      }
    }
  },
  "schema": {
    "name": "schema",
    "description": "Get database schema information"
  }
}
```

**UI Considerations**:
- Tool catalog/gallery
- Tool cards with descriptions
- Input form generation from schema
- Tool usage examples
- Search/filter tools

---

## Real-time Updates (SSE)

### Server-Sent Events (SSE) Support

The RCA endpoints support Server-Sent Events for real-time progress updates.

**Connection**:
```javascript
const eventSource = new EventSource('http://localhost:8080/mcp/rca/stream/TXN123456');
```

**Event Handling**:
```javascript
// Step started
eventSource.addEventListener('STEP_STARTED', (event) => {
  const data = JSON.parse(event.data);
  // data.step, data.message, data.progress
});

// Step completed
eventSource.addEventListener('STEP_COMPLETED', (event) => {
  const data = JSON.parse(event.data);
  // Update UI
});

// Data fetched
eventSource.addEventListener('DATA_FETCHED', (event) => {
  const data = JSON.parse(event.data);
  // Show what data was fetched
});

// LLM query
eventSource.addEventListener('LLM_QUERY', (event) => {
  const data = JSON.parse(event.data);
  // Show LLM is processing
});

// Error
eventSource.addEventListener('ERROR', (event) => {
  const data = JSON.parse(event.data);
  // Show error message
});

// Complete
eventSource.addEventListener('COMPLETE', (event) => {
  const result = JSON.parse(event.data);
  // Display final result
  eventSource.close();
});

// Connection error
eventSource.onerror = (error) => {
  console.error('SSE error:', error);
  eventSource.close();
};
```

**Progress Steps**:
1. INITIALIZATION (0%)
2. TRANSACTION_FETCH (10-20%)
3. LOGS_FETCH (25-35%)
4. CODE_FETCH (40-50%)
5. CONFIG_FETCH (55-65%)
6. LLM_ANALYSIS (70-80%)
7. LLM_ITERATION (80-95%)
8. FINALIZATION (100%)

---

## Error Handling

### Standard Error Response

All endpoints return errors in this format:

```json
{
  "result": "error",
  "error": "Error message describing what went wrong"
}
```

### HTTP Status Codes

- `200 OK`: Request successful (even if business logic error)
- `400 Bad Request`: Invalid request format
- `500 Internal Server Error`: Server error

### Error Types

1. **Database Errors**: Connection issues, query failures
2. **OpenSearch Errors**: Connection issues, index not found
3. **ChromaDB Errors**: Connection issues, collection not found
4. **LLM Errors**: API failures, timeout
5. **Validation Errors**: Missing required fields, invalid format

### UI Error Handling

```javascript
async function handleApiCall(endpoint, body) {
  try {
    const response = await fetch(endpoint, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    
    const data = await response.json();
    
    if (data.result === 'error') {
      // Show error message to user
      showError(data.error);
      return null;
    }
    
    return data.data;
  } catch (error) {
    // Network error
    showError('Network error: ' + error.message);
    return null;
  }
}
```

---

## UI/UX Design Considerations

### 1. Payment Transaction Query Interface

**Components Needed**:
- Natural language input field (payment-focused)
- Query history (payment queries)
- Transaction results table with pagination
- SQL query display (optional)
- Export button (CSV/JSON)
- Execution time indicator
- Transaction status filters
- Gateway filter
- Merchant filter

**Layout Suggestions**:
```
┌─────────────────────────────────────┐
│ Payment Transaction Query           │
│ [Find failed transactions from...] │
│ [Gateway: All ▼] [Status: All ▼]   │
│ [Search] [Advanced Filters]         │
├─────────────────────────────────────┤
│ Query History                       │
│ • Failed Razorpay transactions      │
│ • Transactions above 10k INR        │
│ • Merchant M12345 refunds           │
├─────────────────────────────────────┤
│ Results (50 transactions)           │
│ Txn ID    Gateway  Amount  Status   │
│ TXN123... Razorpay ₹1,000  FAILED   │
│ [< Previous] [1] [2] [3] [Next >]  │
└─────────────────────────────────────┘
```

### 2. Payment Schema Viewer

**Components Needed**:
- Visual ER diagram (payment flow)
- Table list with search
- Relationship lines (merchants → transactions → gateways)
- Table details panel
- Export options
- Payment flow visualization

**Layout Suggestions**:
```
┌──────────────┬──────────────────────┐
│ Table List   │ Payment Schema       │
│ [Search...]  │                      │
│ • transactions│ [merchants]───[txns]│
│ • merchants  │       │       │     │
│ • gateways   │       └───[gateways] │
│ • refunds    │                      │
│ • routing    │  [refunds]───[txns]  │
└──────────────┴──────────────────────┘
```

### 3. Payment Code Search Interface

**Components Needed**:
- Search input (payment-focused)
- Language filter
- Gateway filter (Razorpay, Stripe, etc.)
- Results list with code snippets
- Syntax highlighting
- File path display (highlight payment/gateway dirs)
- Relevance scores

**Layout Suggestions**:
```
┌─────────────────────────────────────┐
│ Search: [razorpay payment]          │
│ [Language: Java ▼] [Gateway: All ▼] │
├─────────────────────────────────────┤
│ Results (10 found)                  │
│ ┌─────────────────────────────────┐│
│ │ RazorpayGatewayService.java     ││
│ │ (Score: 0.95)                   ││
│ │ public class RazorpayGateway... ││
│ │   processPayment() { ... }      ││
│ └─────────────────────────────────┘│
└─────────────────────────────────────┘
```

### 4. Payment Log Viewer

**Components Needed**:
- Time range picker
- Level filter chips
- Service filter (payment-service, gateway-service)
- Gateway filter (Razorpay, Stripe, PayU)
- Transaction ID search
- Log table with color coding
- Log detail panel (show transaction_id, gateway, amount)
- Export button

**Layout Suggestions**:
```
┌─────────────────────────────────────┐
│ Filters: [Last 1 hour ▼] [ERROR]   │
│ [Gateway: Razorpay ▼] [Txn: ...]   │
│ [Service: payment-service ▼]        │
├─────────────────────────────────────┤
│ Payment Logs (1,234 entries)        │
│ Time    Level  Gateway  Txn ID     │
│ 12:00:00 ERROR Razorpay TXN123...   │
│         Gateway timeout             │
│ 12:00:01 WARN  Stripe   TXN124...   │
│         Rate limit exceeded         │
└─────────────────────────────────────┘
```

### 5. Payment RCA Analysis Interface

**Components Needed**:
- Transaction ID input (payment transaction)
- Progress indicator
- Step-by-step status (payment-specific steps)
- Event log (show gateway, merchant info)
- Results display (tabs: Analysis, Transaction, Logs, Code, Gateway Config, Merchant Config)
- Export report (PDF with payment details)
- Gateway status indicator
- Merchant info panel

**Layout Suggestions**:
```
┌─────────────────────────────────────┐
│ Payment Transaction RCA             │
│ Txn ID: [TXN20240101123456] [Analyze]│
│ Amount: ₹1,000 | Gateway: Razorpay  │
│ Status: FAILED | Merchant: M12345   │
├─────────────────────────────────────┤
│ Progress: [████████░░] 80%          │
│ Steps: [✓] [✓] [✓] [●] [ ] [ ]     │
│ Current: Fetching gateway configs   │
├─────────────────────────────────────┤
│ Event Log                            │
│ 12:00:00 Starting payment RCA...    │
│ 12:00:01 Fetched transaction        │
│ 12:00:02 Fetched Razorpay logs      │
│ 12:00:03 Checking gateway status    │
├─────────────────────────────────────┤
│ Results                              │
│ [Analysis] [Transaction] [Logs]      │
│ [Code] [Gateway] [Merchant]          │
│ Root cause: Gateway timeout -       │
│ Razorpay did not respond in 30s     │
└─────────────────────────────────────┘
```

### 6. Color Scheme Recommendations

- **Success**: Green (#10B981)
- **Error**: Red (#EF4444)
- **Warning**: Yellow (#F59E0B)
- **Info**: Blue (#3B82F6)
- **Log Levels**:
  - ERROR: Red
  - WARN: Yellow/Orange
  - INFO: Blue
  - DEBUG: Gray

### 7. Loading States

- **Skeleton loaders** for tables/lists
- **Spinner** for buttons
- **Progress bars** for long operations
- **Shimmer effect** for cards

### 8. Responsive Design

- **Desktop**: Full feature set, multi-column layouts
- **Tablet**: Simplified layouts, collapsible panels
- **Mobile**: Single column, bottom sheets for details

### 9. Chatbot Interface (Recommended) ⭐

**Components Needed**:
- Chat message input field
- Message history/chat log
- Session management (automatic)
- Loading indicators
- Action type indicators (show what action was performed)
- Rich data display for different action types

**Layout Suggestions**:
```
┌─────────────────────────────────────┐
│ Chat Interface                      │
├─────────────────────────────────────┤
│ [User] Find RCA for TXN123456      │
│ [Bot]  Analyzing transaction...    │
│        [Loading...]                 │
│ [Bot]  Root cause: Gateway timeout │
│        [Action: RCA] [View Details] │
├─────────────────────────────────────┤
│ [User] What about the gateway?      │
│ [Bot]  Gateway was active but...    │
│        [Action: Query]              │
├─────────────────────────────────────┤
│ [Type your message...] [Send]       │
└─────────────────────────────────────┘
```

**Follow-up Question Handling**:

The chat endpoint automatically handles follow-up questions through session management:

**Example Conversation Flow**:

1. **User**: "Find RCA for transaction TXN20240101123456"
   - Server creates session, routes to RCA service
   - Returns RCA analysis with `sessionId`

2. **User**: "What about the gateway status?" (follow-up)
   - Server uses `sessionId` to get conversation context
   - Understands "gateway" refers to the transaction's gateway from previous message
   - Routes to appropriate service (query gateway status or provide more RCA details)

3. **User**: "Show me the related logs" (follow-up)
   - Server understands "related logs" means logs for the transaction from step 1
   - Routes to log search with transaction context

4. **User**: "Explain the failure reason in simple terms" (follow-up)
   - Server understands this is about the RCA from step 1
   - Uses LLM to simplify the technical explanation

**Key Points**:
- ✅ **No need to specify transaction IDs in follow-ups** - server remembers context
- ✅ **Natural language follow-ups work** - "What about...", "Show me...", "Explain..."
- ✅ **Session automatically maintained** - just pass `sessionId` back
- ✅ **Context-aware responses** - server understands references to previous messages

**Implementation Tips**:
1. Store `sessionId` from first response
2. Always include `sessionId` in subsequent messages
3. Display action type to show what the server did
4. Show rich data (tables, charts) based on `actionType`
5. Handle errors gracefully with retry options

---

## Feature Matrix

| Feature | Endpoint | Real-time | Payment Use Case |
|---------|----------|-----------|------------------|
| **Chat Interface (Unified)** | `/mcp/chat` | No | **⭐ RECOMMENDED: Single endpoint for chatbot UI with intelligent routing** |
| Natural Language Query | `/mcp/query` | No | Query payment transactions, merchants, gateways |
| Query with Analysis | `/mcp/query-with-analysis` | No | Analyze payment patterns + AI insights |
| Schema Discovery | `/mcp/schema` | No | Explore payment database structure |
| Code Search | `/mcp/code-search` | No | Find payment processing code |
| Log Search | `/mcp/logs/search` | No | Search payment gateway logs |
| Recent Logs | `/mcp/logs/recent` | No | Monitor real-time payment issues |
| Logs by Level | `/mcp/logs/level/{level}` | No | Find payment errors/warnings |
| Logs by Service | `/mcp/logs/service/{service}` | No | Filter payment service logs |
| RCA Analysis | `/mcp/rca` | No | Analyze failed payment transactions |
| RCA with Progress | `/mcp/rca/stream` | **Yes (SSE)** | Real-time payment failure analysis |
| LLM Analysis | `/mcp/analyze` | No | Analyze gateway performance, failure trends |
| List Tools | `/mcp/tools/list` | No | Discover available payment tools |

---

## Integration Examples

### React Hook for RCA with Progress

```javascript
import { useState, useEffect } from 'react';

function useRcaAnalysis(transactionId) {
  const [progress, setProgress] = useState(0);
  const [currentStep, setCurrentStep] = useState(null);
  const [events, setEvents] = useState([]);
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    if (!transactionId) return;

    const eventSource = new EventSource(
      `http://localhost:8080/mcp/rca/stream/${transactionId}`
    );

    eventSource.addEventListener('STEP_STARTED', (e) => {
      const data = JSON.parse(e.data);
      setCurrentStep(data);
      setProgress(data.progress || 0);
      setEvents(prev => [...prev, data]);
    });

    eventSource.addEventListener('STEP_COMPLETED', (e) => {
      const data = JSON.parse(e.data);
      setProgress(data.progress || 0);
      setEvents(prev => [...prev, data]);
    });

    eventSource.addEventListener('COMPLETE', (e) => {
      const data = JSON.parse(e.data);
      setResult(data);
      eventSource.close();
    });

    eventSource.addEventListener('ERROR', (e) => {
      const data = JSON.parse(e.data);
      setError(data.message);
      eventSource.close();
    });

    eventSource.onerror = () => {
      setError('Connection error');
      eventSource.close();
    };

    return () => eventSource.close();
  }, [transactionId]);

  return { progress, currentStep, events, result, error };
}
```

### Vue.js Composition API Example

```javascript
import { ref, onMounted, onUnmounted } from 'vue';

export function useRcaStream(transactionId) {
  const progress = ref(0);
  const events = ref([]);
  const result = ref(null);
  const error = ref(null);
  let eventSource = null;

  onMounted(() => {
    eventSource = new EventSource(
      `http://localhost:8080/mcp/rca/stream/${transactionId}`
    );

    eventSource.addEventListener('STEP_STARTED', (e) => {
      const data = JSON.parse(e.data);
      progress.value = data.progress || 0;
      events.value.push(data);
    });

    eventSource.addEventListener('COMPLETE', (e) => {
      result.value = JSON.parse(e.data);
      eventSource.close();
    });
  });

  onUnmounted(() => {
    if (eventSource) eventSource.close();
  });

  return { progress, events, result, error };
}
```

### Angular Service Example

```typescript
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

@Injectable({
  providedIn: 'root'
})
export class McpService {
  private baseUrl = 'http://localhost:8080/mcp';

  performRcaWithProgress(transactionId: string): Observable<any> {
    return new Observable(observer => {
      const eventSource = new EventSource(
        `${this.baseUrl}/rca/stream/${transactionId}`
      );

      eventSource.addEventListener('STEP_STARTED', (event: any) => {
        observer.next(JSON.parse(event.data));
      });

      eventSource.addEventListener('COMPLETE', (event: any) => {
        observer.next(JSON.parse(event.data));
        observer.complete();
        eventSource.close();
      });

      eventSource.onerror = (error) => {
        observer.error(error);
        eventSource.close();
      };
    });
  }
}
```

---

## Best Practices

### 1. Error Handling
- Always check `result === 'error'` in responses
- Show user-friendly error messages
- Log errors for debugging
- Provide retry mechanisms

### 2. Loading States
- Show loading indicators for all async operations
- Use skeleton loaders for better UX
- Disable buttons during operations

### 3. Data Caching
- Cache schema information (rarely changes)
- Cache recent queries
- Implement pagination for large datasets

### 4. Performance
- Debounce search inputs
- Lazy load large result sets
- Use virtual scrolling for tables
- Compress SSE events if needed

### 5. Accessibility
- Keyboard navigation support
- Screen reader friendly
- ARIA labels for interactive elements
- High contrast mode support

---

## Testing

### Test Endpoints

Use these test payment transaction IDs and queries:

```javascript
// Test payment transaction IDs
const testTransactions = [
  'TXN20240101123456',
  'TXN20240101123457',
  'TXN20240101123458'
];

// Test payment queries
const testQueries = [
  'Show all failed transactions from Razorpay gateway',
  'Find transactions above 10000 INR from last month',
  'Get error logs from payment service for gateway Razorpay',
  'Show all refunds for merchant M12345',
  'Find transactions where gateway was down',
  'Get all pending transactions',
  'Show gateway performance metrics'
];

// Test merchant IDs
const testMerchants = [
  'M12345',
  'M67890',
  'M11111'
];

// Test gateways
const testGateways = [
  'razorpay',
  'stripe',
  'payu',
  'paytm'
];
```

---

## Support & Documentation

- **API Base URL**: `http://localhost:8080/mcp`
- **Documentation**: See `RCA_FLOW.md`, `RCA_PROGRESS.md`, `LOGS_API.md`
- **Examples**: See `EXAMPLES.md`

---

## Version Information

- **API Version**: 1.0.0
- **Last Updated**: 2024-01-01
- **Compatibility**: Spring Boot 3.2.0, Java 17+

---

**Note**: This documentation is comprehensive and should provide everything needed for frontend development and UI design. For specific implementation questions, refer to the code examples or contact the backend team.

