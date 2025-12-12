# MCP Server - Spring Boot

A Model Context Protocol (MCP) server built with Spring Boot that integrates MySQL database, ChromaDB vector database, and LLM for intelligent data querying and code analysis.

## Features

- **Database Schema Discovery**: Automatically discovers table schemas, columns, and relationships from MySQL
- **Intelligent Query Building**: Generates SQL queries from natural language prompts
- **Vector Code Search**: Searches relevant code snippets from ChromaDB vector database
- **LLM Integration**: Sends concise data to LLM for analysis and insights
- **MCP Protocol Support**: RESTful API endpoints following MCP patterns

## Prerequisites

- Java 17 or higher
- Maven 3.6+
- MySQL 8.0+
- ChromaDB (running on port 8000 by default)
- LLM API (Ollama, OpenAI, or compatible)

## Configuration

Edit `src/main/resources/application.yml` or set environment variables:

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/your_database
    username: your_username
    password: your_password

chromadb:
  host: localhost
  port: 8000
  scheme: http
  collection-name: code-collection

llm:
  api-url: http://localhost:11434/api/generate
  model: llama2
```

## Building and Running

```bash
# Build the project
mvn clean install

# Run the application
mvn spring-boot:run
```

The server will start on port 8080 by default.

## API Endpoints

### 1. Query Database
```bash
POST /mcp/query
Content-Type: application/json

{
  "method": "query",
  "params": {
    "prompt": "Show me all users with email containing @example.com"
  }
}
```

### 2. Query with Analysis
```bash
POST /mcp/query-with-analysis
Content-Type: application/json

{
  "method": "query_with_analysis",
  "params": {
    "prompt": "Find all orders from last month"
  }
}
```

### 3. Get Schema
```bash
GET /mcp/schema
```

### 4. Search Code
```bash
POST /mcp/code-search
Content-Type: application/json

{
  "method": "code_search",
  "params": {
    "query": "authentication middleware"
  }
}
```

### 5. Analyze Data
```bash
POST /mcp/analyze
Content-Type: application/json

{
  "method": "analyze",
  "params": {
    "context": "Data to analyze...",
    "prompt": "Provide insights on this data"
  }
}
```

### 6. List Tools
```bash
POST /mcp/tools/list
```

## How It Works

1. **Schema Discovery**: The service automatically discovers all tables, columns, data types, primary keys, and foreign keys from your MySQL database.

2. **Query Building**: When you provide a natural language prompt:
   - The system identifies relevant tables
   - Analyzes relationships between tables
   - Generates appropriate JOIN clauses
   - Builds WHERE conditions
   - Constructs a valid SQL query

3. **Code Search**: Searches ChromaDB vector database for relevant code snippets based on your query.

4. **LLM Analysis**: Sends query results and code context to LLM for intelligent analysis and insights.

## ChromaDB Collection Structure

Your ChromaDB collection should have documents with the following structure:

- **documents**: Array of code strings
- **metadatas**: Array of metadata objects with:
  - `file_path`: Path to the source file
  - `description`: Description of the code
  - `language`: Programming language
- **embeddings**: Vector embeddings for semantic search (optional, ChromaDB can generate automatically)

Example document structure:
```json
{
  "ids": ["doc1"],
  "documents": ["public class UserService { ... }"],
  "metadatas": [{
    "file_path": "src/main/java/Example.java",
    "description": "Service class for user operations",
    "language": "java"
  }]
}
```

## Example Usage

```bash
# Query database
curl -X POST http://localhost:8080/mcp/query \
  -H "Content-Type: application/json" \
  -d '{
    "method": "query",
    "params": {
      "prompt": "Get all users who have placed orders in the last 30 days"
    }
  }'

# Get schema information
curl http://localhost:8080/mcp/schema

# Search for code
curl -X POST http://localhost:8080/mcp/code-search \
  -H "Content-Type: application/json" \
  -d '{
    "method": "code_search",
    "params": {
      "query": "database connection pooling"
    }
  }'
```

## License

MIT

