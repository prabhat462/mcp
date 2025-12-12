# Usage Examples

## Setting Up ChromaDB Collection

Before using the code search functionality, you need to create a collection in ChromaDB and add code documents:

### Using Python Client (Recommended)

```python
import chromadb

# Initialize ChromaDB client
client = chromadb.Client()

# Create or get collection
collection = client.create_collection(
    name="code-collection",
    metadata={"description": "Code snippets for semantic search"}
)

# Add code documents
collection.add(
    documents=[
        "public class UserService { public User findById(Long id) { return userRepository.findById(id); } }"
    ],
    metadatas=[{
        "file_path": "src/main/java/com/example/UserService.java",
        "description": "Service class for user operations",
        "language": "java"
    }],
    ids=["user-service-1"]
)
```

### Using REST API

```bash
# Create collection
curl -X POST "http://localhost:8000/api/v1/collections" \
  -H "Content-Type: application/json" \
  -d '{
    "name": "code-collection",
    "metadata": {"description": "Code snippets for semantic search"}
  }'

# Add documents
curl -X POST "http://localhost:8000/api/v1/collections/code-collection/add" \
  -H "Content-Type: application/json" \
  -d '{
    "ids": ["user-service-1"],
    "documents": ["public class UserService { public User findById(Long id) { return userRepository.findById(id); } }"],
    "metadatas": [{
      "file_path": "src/main/java/com/example/UserService.java",
      "description": "Service class for user operations",
      "language": "java"
    }]
  }'
```

### Installing ChromaDB

```bash
# Using pip
pip install chromadb

# Or using Docker
docker run -d -p 8000:8000 chromadb/chroma
```

## Example API Calls

### 1. Simple Database Query

```bash
curl -X POST http://localhost:8080/mcp/query \
  -H "Content-Type: application/json" \
  -d '{
    "method": "query",
    "params": {
      "prompt": "Show me all users"
    }
  }'
```

### 2. Complex Query with JOINs

```bash
curl -X POST http://localhost:8080/mcp/query \
  -H "Content-Type: application/json" \
  -d '{
    "method": "query",
    "params": {
      "prompt": "Get all orders with customer names and order dates"
    }
  }'
```

### 3. Query with Filters

```bash
curl -X POST http://localhost:8080/mcp/query \
  -H "Content-Type: application/json" \
  -d '{
    "method": "query",
    "params": {
      "prompt": "Find users where email contains @gmail.com and status is active"
    }
  }'
```

### 4. Query with Analysis

```bash
curl -X POST http://localhost:8080/mcp/query-with-analysis \
  -H "Content-Type: application/json" \
  -d '{
    "method": "query_with_analysis",
    "params": {
      "prompt": "Show me sales data for the last month"
    }
  }'
```

### 5. Search Code

```bash
curl -X POST http://localhost:8080/mcp/code-search \
  -H "Content-Type: application/json" \
  -d '{
    "method": "code_search",
    "params": {
      "query": "authentication service"
    }
  }'
```

### 6. Get Database Schema

```bash
curl http://localhost:8080/mcp/schema
```

### 7. Analyze Data

```bash
curl -X POST http://localhost:8080/mcp/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "method": "analyze",
    "params": {
      "context": "Sales data: Q1: $100k, Q2: $150k, Q3: $200k",
      "prompt": "What are the trends in this sales data?"
    }
  }'
```

## Example Database Schema

For testing, you can create a sample database:

```sql
CREATE DATABASE testdb;

USE testdb;

CREATE TABLE users (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL,
    email VARCHAR(100) NOT NULL,
    status VARCHAR(20) DEFAULT 'active',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE orders (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    total_amount DECIMAL(10, 2) NOT NULL,
    order_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE products (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    category VARCHAR(50)
);

CREATE TABLE order_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    FOREIGN KEY (order_id) REFERENCES orders(id),
    FOREIGN KEY (product_id) REFERENCES products(id)
);
```

## Integration with LLM

The server is configured to work with Ollama by default. To use a different LLM:

1. **OpenAI**: Set `llm.api-url` to `https://api.openai.com/v1/chat/completions` and adjust the request format in `LLMService`
2. **Anthropic Claude**: Set appropriate API endpoint and adjust request format
3. **Custom LLM**: Modify `LLMService.java` to match your LLM's API format

## Environment Variables

You can also configure using environment variables:

```bash
export DB_NAME=testdb
export DB_USERNAME=root
export DB_PASSWORD=yourpassword
export CHROMADB_HOST=localhost
export CHROMADB_PORT=8000
export CHROMADB_COLLECTION=code-collection
export LLM_API_URL=http://localhost:11434/api/generate
export LLM_MODEL=llama2
```

