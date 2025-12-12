# Log Fetching API Documentation

The MCP server includes OpenSearch integration for fetching and searching logs.

## Configuration

Add OpenSearch configuration to `application.yml`:

```yaml
opensearch:
  host: localhost
  port: 9200
  scheme: http
  username:  # Optional, for authenticated OpenSearch
  password:   # Optional, for authenticated OpenSearch
  log-index: logs-*  # Index pattern (supports wildcards)
  default-size: 100   # Default number of results
```

## API Endpoints

### 1. Search Logs

Search logs with various filters:

```bash
POST /mcp/logs/search
Content-Type: application/json

{
  "query": "error occurred",
  "level": "ERROR",
  "service": "user-service",
  "startTime": "2024-01-01T00:00:00Z",
  "endTime": "2024-01-01T23:59:59Z",
  "size": 50
}
```

**Parameters:**
- `query` (optional): Text search in message, logger, service, and metadata fields
- `level` (optional): Filter by log level (ERROR, WARN, INFO, DEBUG, etc.)
- `service` (optional): Filter by service name
- `startTime` (optional): Start time in ISO 8601 format
- `endTime` (optional): End time in ISO 8601 format
- `size` (optional): Number of results to return (default: 100)

**Response:**
```json
{
  "result": "success",
  "data": {
    "logs": [
      {
        "id": "log-id-123",
        "timestamp": "2024-01-01T12:00:00Z",
        "level": "ERROR",
        "message": "Database connection failed",
        "service": "user-service",
        "logger": "com.example.UserService",
        "thread": "main",
        "metadata": {
          "exception": "ConnectionException",
          "stackTrace": "..."
        },
        "source": "server-01"
      }
    ],
    "count": 1,
    "summary": "Total logs: 1\n\nLog levels:\n  ERROR: 1\n\nServices:\n  user-service: 1"
  }
}
```

### 2. Get Recent Logs

Fetch logs from the last N minutes:

```bash
GET /mcp/logs/recent?minutes=60&size=50
```

**Parameters:**
- `minutes` (optional, default: 60): Number of minutes to look back
- `size` (optional): Number of results to return

### 3. Get Logs by Level

Fetch logs filtered by level:

```bash
GET /mcp/logs/level/ERROR?size=100
```

**Parameters:**
- `level` (path parameter): Log level (ERROR, WARN, INFO, DEBUG)
- `size` (optional): Number of results to return

### 4. Get Logs by Service

Fetch logs filtered by service:

```bash
GET /mcp/logs/service/user-service?size=100
```

**Parameters:**
- `service` (path parameter): Service name
- `size` (optional): Number of results to return

## Example Usage

### Search for errors in the last hour

```bash
curl -X POST http://localhost:8080/mcp/logs/search \
  -H "Content-Type: application/json" \
  -d '{
    "level": "ERROR",
    "size": 50
  }'
```

### Search for specific error message

```bash
curl -X POST http://localhost:8080/mcp/logs/search \
  -H "Content-Type: application/json" \
  -d '{
    "query": "database connection",
    "level": "ERROR",
    "size": 20
  }'
```

### Get recent logs from specific service

```bash
curl "http://localhost:8080/mcp/logs/service/user-service?size=50"
```

### Get logs with time range

```bash
curl -X POST http://localhost:8080/mcp/logs/search \
  -H "Content-Type: application/json" \
  -d '{
    "startTime": "2024-01-01T00:00:00Z",
    "endTime": "2024-01-01T23:59:59Z",
    "level": "WARN",
    "size": 100
  }'
```

## OpenSearch Index Structure

Your OpenSearch index should have documents with the following structure:

```json
{
  "@timestamp": "2024-01-01T12:00:00Z",
  "level": "ERROR",
  "message": "Error message here",
  "service": "user-service",
  "logger": "com.example.UserService",
  "thread": "main",
  "metadata": {
    "custom_field": "value"
  },
  "source": "server-01"
}
```

### Common Log Formats Supported

The service supports various log formats:
- **@timestamp** or **timestamp**: Timestamp field
- **level** or **severity**: Log level
- **message** or **log**: Log message
- **service** or **application**: Service name
- **logger** or **logger_name**: Logger name
- **thread** or **thread_name**: Thread name
- **source** or **host**: Source server/host

## Integration with LLM

You can combine log fetching with LLM analysis:

```bash
# Fetch logs
LOGS=$(curl -X POST http://localhost:8080/mcp/logs/search \
  -H "Content-Type: application/json" \
  -d '{"level": "ERROR", "size": 10}')

# Analyze with LLM
curl -X POST http://localhost:8080/mcp/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "context": "'"$LOGS"'",
    "prompt": "What are the common error patterns in these logs?"
  }'
```

