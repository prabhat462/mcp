# Requirements for Converting Codebase into Vector Database (Local Machine)

## Overview

This document outlines all requirements for converting your codebase into a vector database using ChromaDB on a local machine. This enables semantic code search capabilities in your application.

## System Requirements

### 1. Operating System
- **Windows**: Windows 10/11 (64-bit)
- **macOS**: macOS 10.14+ (Mojave or later)
- **Linux**: Ubuntu 18.04+, Debian 10+, or similar distributions

### 2. Hardware Requirements

#### Minimum Requirements
- **CPU**: 2 cores
- **RAM**: 4 GB
- **Storage**: 2 GB free space (for ChromaDB and embeddings)
- **Network**: Local network access (for ChromaDB server)

#### Recommended Requirements
- **CPU**: 4+ cores (for faster embedding generation)
- **RAM**: 8 GB+ (for large codebases)
- **Storage**: 10 GB+ free space (depends on codebase size)
- **Network**: Local network access

### 3. Software Prerequisites

#### Required Software

1. **Python 3.8 or higher**
   - Windows: Download from [python.org](https://www.python.org/downloads/)
   - macOS: `brew install python3` or download from python.org
   - Linux: `sudo apt-get install python3 python3-pip`

   Verify installation:
   ```bash
   python3 --version  # Should show 3.8+
   pip3 --version
   ```

2. **ChromaDB**
   - Install via pip: `pip install chromadb`
   - Or via Docker: `docker pull chromadb/chroma`

3. **Java 17+** (for your Spring Boot application)
   - Already required for your MCP server

4. **Maven 3.6+** (for building the application)
   - Already required for your MCP server

#### Optional but Recommended

1. **Docker** (alternative to local Python installation)
   - For running ChromaDB in a containerized environment

2. **Git** (for version control)
   - Usually pre-installed on most systems

## ChromaDB Installation Options

### Option 1: Python Installation (Recommended for Development)

```bash
# Install ChromaDB
pip install chromadb

# Verify installation
python3 -c "import chromadb; print('ChromaDB installed successfully')"
```

**Pros:**
- Easy to install and update
- Direct Python API access
- Good for development and testing

**Cons:**
- Requires Python environment
- May have dependency conflicts

### Option 2: Docker Installation (Recommended for Production)

```bash
# Pull ChromaDB image
docker pull chromadb/chroma

# Run ChromaDB container
docker run -d \
  --name chromadb \
  -p 8000:8000 \
  -v chromadb-data:/chroma/chroma \
  chromadb/chroma
```

**Pros:**
- Isolated environment
- Easy to manage and restart
- Consistent across different systems
- Data persistence with volumes

**Cons:**
- Requires Docker installation
- Slightly more complex setup

### Option 3: ChromaDB Server Mode

```bash
# Install ChromaDB
pip install chromadb

# Start ChromaDB server
chroma run --host localhost --port 8000
```

**Pros:**
- HTTP API access
- Can be accessed from multiple applications
- Production-ready

**Cons:**
- Requires keeping server running
- Needs process management

## Configuration Requirements

### 1. Application Configuration

Your `application.yml` should have ChromaDB settings:

```yaml
chromadb:
  host: localhost
  port: 8000
  scheme: http
  collection-name: code-collection
```

Or via environment variables:
```bash
export CHROMADB_HOST=localhost
export CHROMADB_PORT=8000
export CHROMADB_SCHEME=http
export CHROMADB_COLLECTION=code-collection
```

### 2. ChromaDB Collection Structure

The collection should store documents with this structure:

```json
{
  "ids": ["unique-id-1", "unique-id-2"],
  "documents": [
    "public class UserService { ... }",
    "public interface UserRepository { ... }"
  ],
  "metadatas": [
    {
      "file_path": "src/main/java/com/example/UserService.java",
      "description": "Service class for user operations",
      "language": "java"
    },
    {
      "file_path": "src/main/java/com/example/UserRepository.java",
      "description": "Repository interface for user data access",
      "language": "java"
    }
  ]
}
```

## Codebase Indexing Requirements

### 1. Code Parsing Requirements

To index your codebase, you need to:

1. **Traverse the codebase directory structure**
   - Recursively scan source directories
   - Identify code files by extension (.java, .js, .py, etc.)

2. **Extract code content**
   - Read file contents
   - Optionally parse and chunk code (functions, classes, methods)
   - Handle binary files and exclude patterns

3. **Generate metadata**
   - File path
   - Programming language
   - Description (optional, can be auto-generated)
   - Line numbers (for code chunks)

4. **Generate embeddings**
   - ChromaDB can auto-generate embeddings using default models
   - Or you can provide pre-computed embeddings
   - Default embedding model: `all-MiniLM-L6-v2` (384 dimensions)

### 2. File Filtering Requirements

You should exclude:
- Binary files (.class, .jar, .war, .png, .jpg, etc.)
- Build artifacts (target/, build/, node_modules/, etc.)
- Version control files (.git/, .svn/, etc.)
- Configuration files (unless needed)
- Large files (>1MB typically)

### 3. Code Chunking Strategy

For better search results, consider:

- **Function-level chunking**: Index individual functions/methods
- **Class-level chunking**: Index entire classes
- **File-level chunking**: Index entire files (for small files)
- **Context-aware chunking**: Include surrounding context

## Storage Requirements

### Disk Space Estimation

For a typical Java codebase:
- **Small codebase** (< 10K LOC): ~50-100 MB
- **Medium codebase** (10K-100K LOC): ~100-500 MB
- **Large codebase** (> 100K LOC): ~500 MB - 2 GB

Storage includes:
- ChromaDB database files
- Embedding vectors (typically 384-1536 dimensions per document)
- Metadata and indexes

### Memory Requirements

- **ChromaDB server**: ~500 MB - 2 GB RAM
- **Embedding generation**: ~1-4 GB RAM (depends on batch size)
- **Application**: ~1-2 GB RAM (your Spring Boot app)

## Network Requirements

### Local Network
- ChromaDB runs on `localhost:8000` by default
- No external network access required
- Firewall should allow localhost connections

### Port Requirements
- **8000**: ChromaDB HTTP API (default)
- **8080**: Your Spring Boot application (default)
- Ensure ports are not in use by other applications

## Process Requirements

### Step-by-Step Process

1. **Install ChromaDB**
   ```bash
   pip install chromadb
   ```

2. **Start ChromaDB Server**
   ```bash
   chroma run --host localhost --port 8000
   ```

3. **Create Collection**
   - Use Python script or REST API
   - Collection name: `code-collection` (or as configured)

4. **Index Codebase**
   - Run indexing script (see `index_codebase.py` in this repo)
   - Or use manual Python script
   - Or use REST API calls

5. **Verify Indexing**
   ```bash
   curl -X POST "http://localhost:8000/api/v1/collections/code-collection/query" \
     -H "Content-Type: application/json" \
     -d '{"query_texts": ["user service"], "n_results": 5}'
   ```

6. **Start Application**
   ```bash
   mvn spring-boot:run
   ```

## Performance Considerations

### Indexing Performance

- **Small codebase** (< 10K files): 5-15 minutes
- **Medium codebase** (10K-50K files): 15-60 minutes
- **Large codebase** (> 50K files): 1-4 hours

Factors affecting performance:
- Number of files
- File sizes
- Embedding model (default is fast)
- CPU cores (embeddings can be parallelized)
- Network latency (if ChromaDB is remote)

### Search Performance

- **Query latency**: 50-200ms (typical)
- **Throughput**: 10-100 queries/second (depends on hardware)
- **Result quality**: Depends on embedding model and chunking strategy

## Security Requirements

### Local Development
- ChromaDB runs on localhost (not exposed to network)
- No authentication required (default)
- Data stored locally

### Production Considerations
- Add authentication if exposing ChromaDB
- Use HTTPS instead of HTTP
- Restrict network access
- Encrypt sensitive code if needed
- Regular backups of ChromaDB data

## Troubleshooting Requirements

### Common Issues and Solutions

1. **Port Already in Use**
   ```bash
   # Find process using port 8000
   netstat -ano | findstr :8000  # Windows
   lsof -i :8000                 # macOS/Linux
   
   # Kill process or use different port
   ```

2. **Python/ChromaDB Not Found**
   ```bash
   # Verify Python installation
   python3 --version
   
   # Reinstall ChromaDB
   pip uninstall chromadb
   pip install chromadb
   ```

3. **Connection Refused**
   - Verify ChromaDB is running: `curl http://localhost:8000/api/v1/heartbeat`
   - Check firewall settings
   - Verify host/port in configuration

4. **Out of Memory**
   - Reduce batch size when indexing
   - Index in smaller chunks
   - Increase available RAM
   - Use smaller embedding model

## Maintenance Requirements

### Regular Tasks

1. **Update Index**
   - Re-index when codebase changes significantly
   - Incremental updates for small changes
   - Schedule periodic full re-indexing

2. **Monitor Storage**
   - Check disk space usage
   - Clean up old collections if needed
   - Archive old indexes

3. **Performance Monitoring**
   - Monitor query latency
   - Check ChromaDB server health
   - Review search result quality

## Next Steps

1. Review and install all prerequisites
2. Set up ChromaDB (choose installation method)
3. Configure application settings
4. Run indexing script to populate vector database
5. Test code search functionality
6. Integrate with your application

For detailed setup instructions, see:
- `MAC_SETUP.md` - macOS-specific setup
- `QUICKSTART.md` - Quick start guide
- `EXAMPLES.md` - Usage examples
- `index_codebase.py` - Automated indexing script

