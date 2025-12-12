# Chat System Explanation - How MCP Server Handles Chatbot Interface

## Overview

The MCP Server now includes a **unified chat endpoint** (`/mcp/chat`) that intelligently routes user requests to appropriate services. This eliminates the need for the frontend to know which specific endpoint to call.

## Key Components

### 1. Chat Endpoint (`/mcp/chat`)
- **Single entry point** for all chatbot interactions
- Accepts natural language messages
- Automatically routes to appropriate services
- Maintains conversation context through sessions

### 2. ChatOrchestrationService
- **Intelligent routing** based on message content
- Analyzes user intent using pattern matching and context
- Routes to appropriate services:
  - `rca` - Root Cause Analysis
  - `query` - Database queries
  - `log_search` - Log searches
  - `code_search` - Code searches
  - `schema` - Schema information
  - `analyze` - Data analysis
  - `general` - General queries

### 3. ChatSessionService
- **Session management** for conversation context
- Stores conversation history (last 20 messages)
- Provides context for follow-up questions
- Sessions expire after 30 minutes of inactivity

## How It Works

### First Message (No Session)

**User sends:**
```json
{
  "message": "Find RCA for transaction TXN20240101123456"
}
```

**Server:**
1. Creates a new session (generates `sessionId`)
2. Analyzes message to determine intent → detects "RCA" + "transaction"
3. Routes to `RcaOrchestrationService`
4. Extracts transaction ID from message
5. Performs RCA analysis
6. Returns response with `sessionId` and results

**Response:**
```json
{
  "result": "success",
  "response": "Root cause: Gateway timeout...",
  "sessionId": "abc123-session-id",
  "actionType": "rca",
  "data": { /* RCA results */ }
}
```

### Follow-up Questions (With Session)

**User sends:**
```json
{
  "message": "What about the gateway status?",
  "sessionId": "abc123-session-id"
}
```

**Server:**
1. Retrieves conversation history using `sessionId`
2. Understands context:
   - Previous message was about transaction TXN20240101123456
   - "gateway" refers to the transaction's gateway
3. Routes to appropriate service (might query gateway status or provide more RCA details)
4. Uses conversation context to understand the question
5. Returns response maintaining the same `sessionId`

**Response:**
```json
{
  "result": "success",
  "response": "The gateway was active but experiencing high latency...",
  "sessionId": "abc123-session-id",
  "actionType": "query",
  "data": { /* Gateway status data */ }
}
```

### Another Follow-up

**User sends:**
```json
{
  "message": "Show me the related logs",
  "sessionId": "abc123-session-id"
}
```

**Server:**
1. Retrieves conversation history
2. Understands "related logs" means logs for transaction TXN20240101123456
3. Routes to log search service with transaction context
4. Returns relevant logs

## Intelligent Routing

The system uses pattern matching and context analysis to determine intent:

### Pattern Detection

- **RCA**: Detects keywords like "rca", "root cause", "why did", "analyze transaction"
- **Log Search**: Detects "log", "error log", "search log"
- **Code Search**: Detects "code", "source", "implementation", "how does it work"
- **Query**: Detects "query", "search", "find", "show", "get", "list"
- **Schema**: Detects "schema", "structure", "table", "column"
- **Analysis**: Detects "analyze", "insight", "trend", "pattern"

### Context-Aware Routing

For follow-up questions:
- Short messages (< 10 words) with existing context → treated as follow-ups
- References to previous messages are understood
- Transaction IDs, gateway names, etc. are remembered from context

## Example Conversation Flow

```
User: "Find RCA for transaction TXN123456"
Bot:  [Routes to RCA] "Root cause: Gateway timeout occurred..."
      [sessionId: abc123]

User: "What about the gateway?"
Bot:  [Routes to Query] "The gateway was active but..."
      [sessionId: abc123] ← Same session

User: "Show me the logs"
Bot:  [Routes to Log Search] "Found 15 log entries..."
      [sessionId: abc123] ← Same session

User: "Explain in simple terms"
Bot:  [Routes to LLM Analysis] "In simple terms, the payment failed because..."
      [sessionId: abc123] ← Same session
```

## Benefits for Frontend

1. ✅ **Single Endpoint**: No need to know which endpoint to call
2. ✅ **Intelligent Routing**: Server figures out what user wants
3. ✅ **Context Management**: Follow-up questions work naturally
4. ✅ **Simpler Integration**: Just send messages, get responses
5. ✅ **Better UX**: Natural conversation flow

## Frontend Implementation

### Basic Usage

```javascript
let sessionId = null;

async function sendMessage(userMessage) {
  const response = await fetch('http://localhost:8080/mcp/chat', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      message: userMessage,
      sessionId: sessionId // null for first message
    })
  });
  
  const data = await response.json();
  
  // Store sessionId for follow-up questions
  if (data.sessionId) {
    sessionId = data.sessionId;
  }
  
  return data;
}
```

### React Example

```javascript
const [messages, setMessages] = useState([]);
const [sessionId, setSessionId] = useState(null);

const handleSend = async (userMessage) => {
  // Add user message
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
    
    // Replace loading with response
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
  }
};
```

## Session Management

- **Automatic Creation**: Sessions are created automatically on first message
- **Session Expiry**: Sessions expire after 30 minutes of inactivity
- **History Limit**: Last 20 messages are kept per session
- **New Conversation**: Start new conversation by not providing `sessionId`

## Action Types

The response includes `actionType` to help frontend display appropriate UI:

- `rca` → Show RCA details, transaction info, gateway status
- `query` → Show query results in table format
- `log_search` → Show logs in log viewer
- `code_search` → Show code snippets with syntax highlighting
- `schema` → Show schema information
- `analyze` → Show analysis results
- `general` → Show general response

## Error Handling

Errors are returned in the same format:
```json
{
  "result": "error",
  "error": "Failed to process your request: Transaction not found",
  "sessionId": "abc123-session-id"
}
```

Always check `result === "error"` before processing.

## Summary

The chat system provides a **unified, intelligent interface** that:
- Routes requests automatically based on content
- Maintains conversation context for follow-ups
- Simplifies frontend integration
- Provides natural conversation flow

**Frontend only needs to:**
1. Send messages to `/mcp/chat`
2. Store and pass `sessionId` for follow-ups
3. Display responses based on `actionType`

No need to know which specific endpoint to call - the server handles routing intelligently!

