# Quick Setup Guide: Codebase to Vector Database

This is a condensed guide for quickly setting up codebase indexing. For detailed requirements, see `VECTOR_DB_SETUP_REQUIREMENTS.md`.

## Prerequisites Checklist

- [ ] Python 3.8+ installed (`python3 --version`)
- [ ] pip installed (`pip3 --version`)
- [ ] ChromaDB installed (`pip install chromadb`)
- [ ] Java 17+ installed (for your Spring Boot app)
- [ ] Maven 3.6+ installed (for your Spring Boot app)

## Quick Setup (5 minutes)

### Step 1: Install ChromaDB

```bash
pip install chromadb
```

### Step 2: Start ChromaDB Server

**Option A: Direct Run (Development)**
```bash
chroma run --host localhost --port 8000
```

**Option B: Docker (Production)**
```bash
docker run -d --name chromadb -p 8000:8000 chromadb/chroma
```

**Option C: Background Process (macOS/Linux)**
```bash
nohup chroma run --host localhost --port 8000 > /tmp/chromadb.log 2>&1 &
```

### Step 3: Verify ChromaDB is Running

```bash
curl http://localhost:8000/api/v1/heartbeat
```

Should return: `{"nanosecond heartbeat": ...}`

### Step 4: Index Your Codebase

```bash
# Basic usage (indexes current directory)
python index_codebase.py

# Index specific directory
python index_codebase.py --codebase-path /path/to/your/codebase

# Custom collection name
python index_codebase.py --collection-name my-code-collection

# Dry run (see what would be indexed)
python index_codebase.py --dry-run

# Custom file extensions
python index_codebase.py --file-extensions .java,.js,.py

# Exclude specific directories
python index_codebase.py --exclude-dirs target,build,node_modules
```

### Step 5: Verify Indexing

```bash
# Query ChromaDB directly
curl -X POST "http://localhost:8000/api/v1/collections/code-collection/query" \
  -H "Content-Type: application/json" \
  -d '{
    "query_texts": ["user service"],
    "n_results": 5
  }'
```

### Step 6: Start Your Application

```bash
mvn spring-boot:run
```

### Step 7: Test Code Search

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

## Windows-Specific Notes

### Install Python
1. Download from [python.org](https://www.python.org/downloads/)
2. During installation, check "Add Python to PATH"
3. Verify: `python --version`

### Install ChromaDB
```powershell
pip install chromadb
```

### Start ChromaDB
```powershell
# In a new PowerShell window
chroma run --host localhost --port 8000
```

### Run Indexing Script
```powershell
python index_codebase.py --codebase-path C:\Users\prabh\Desktop\hackathon
```

## Common Issues

### "chroma: command not found"
- **Solution**: Use full path or add to PATH
- **Windows**: `python -m chromadb run --host localhost --port 8000`
- **macOS/Linux**: `python3 -m chromadb run --host localhost --port 8000`

### "Port 8000 already in use"
- **Solution 1**: Find and kill the process
  ```bash
  # Windows
  netstat -ano | findstr :8000
  taskkill /PID <PID> /F
  
  # macOS/Linux
  lsof -i :8000
  kill -9 <PID>
  ```
- **Solution 2**: Use different port
  ```bash
  chroma run --host localhost --port 8001
  # Then update application.yml: chromadb.port: 8001
  ```

### "Connection refused"
- **Solution**: Ensure ChromaDB is running
  ```bash
  curl http://localhost:8000/api/v1/heartbeat
  ```

### "No module named 'chromadb'"
- **Solution**: Reinstall ChromaDB
  ```bash
  pip uninstall chromadb
  pip install chromadb
  ```

## Configuration

### Application Configuration (`application.yml`)

```yaml
chromadb:
  host: localhost
  port: 8000
  scheme: http
  collection-name: code-collection
```

### Environment Variables (Alternative)

```bash
export CHROMADB_HOST=localhost
export CHROMADB_PORT=8000
export CHROMADB_COLLECTION=code-collection
```

## Indexing Options

### Full Indexing (Recommended First Time)
```bash
python index_codebase.py --codebase-path .
```

### Incremental Indexing (After Code Changes)
```bash
# Re-run the script - it will update existing documents
python index_codebase.py --codebase-path .
```

### Selective Indexing
```bash
# Only Java files
python index_codebase.py --file-extensions .java

# Exclude test files
python index_codebase.py --exclude-dirs target,test,__tests__
```

## Performance Tips

1. **Large Codebases**: Use smaller chunk sizes
   ```bash
   python index_codebase.py --chunk-size 30
   ```

2. **Faster Indexing**: Exclude unnecessary directories
   ```bash
   python index_codebase.py --exclude-dirs target,build,node_modules,.git
   ```

3. **Memory Issues**: Index in smaller batches (modify script if needed)

## Next Steps

- See `VECTOR_DB_SETUP_REQUIREMENTS.md` for detailed requirements
- See `EXAMPLES.md` for usage examples
- See `README.md` for API documentation

