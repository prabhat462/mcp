# Quick Start Guide

## Prerequisites

1. **Java 17+** installed
2. **Maven 3.6+** installed
3. **MySQL 8.0+** running
4. **ChromaDB** running (optional for code search)
5. **LLM API** accessible (Ollama, OpenAI, etc.)

## Step 1: Configure the Application

Copy the example configuration and update with your values:

```bash
cp src/main/resources/application-example.yml src/main/resources/application.yml
```

Edit `src/main/resources/application.yml` with your database and service credentials.

## Step 2: Build the Project

```bash
mvn clean install
```

## Step 3: Run the Application

```bash
mvn spring-boot:run
```

Or if you built a JAR:

```bash
java -jar target/mcp-server-1.0.0.jar
```

The server will start on `http://localhost:8080`

## Step 4: Test the API

### Get Database Schema

```bash
curl http://localhost:8080/mcp/schema
```

### Query Database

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

## Step 5: Set Up ChromaDB (Optional)

If you want to use code search functionality:

1. **Install ChromaDB on Mac:**
   ```bash
   pip install chromadb
   ```

2. **Start ChromaDB server:**
   ```bash
   chroma run --host localhost --port 8000
   ```

3. **Create a collection and add your code documents** (see `MAC_SETUP.md` or `EXAMPLES.md`)
4. The server will automatically search this collection when you use the code-search endpoint

For detailed Mac setup instructions, see `MAC_SETUP.md`.

## Troubleshooting

### Database Connection Issues

- Verify MySQL is running: `mysql -u root -p`
- Check connection string in `application.yml`
- Ensure database exists and user has proper permissions

### ChromaDB Connection Issues

- Verify ChromaDB is running: `curl http://localhost:8000/api/v1/heartbeat`
- Check host and port in `application.yml` (default: localhost:8000)
- Ensure the collection name matches your ChromaDB collection

### LLM API Issues

- For Ollama: Ensure it's running: `curl http://localhost:11434/api/tags`
- For OpenAI: Set API key in environment or configuration
- Check API URL format matches your LLM provider

## Next Steps

- See `EXAMPLES.md` for more detailed usage examples
- Check `README.md` for full documentation
- Customize the query builder logic in `QueryBuilderService.java`
- Add custom LLM integration in `LLMService.java`

