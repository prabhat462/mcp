# Mac Setup Guide for ChromaDB

This guide helps you set up ChromaDB on your Mac for use with the MCP server.

## Option 1: Install ChromaDB via pip (Recommended)

### Prerequisites
- Python 3.8+ installed
- pip package manager

### Installation Steps

1. **Install ChromaDB:**
   ```bash
   pip install chromadb
   ```

2. **Start ChromaDB Server:**
   ```bash
   chroma run --host localhost --port 8000
   ```

   The server will start on `http://localhost:8000`

3. **Verify it's running:**
   ```bash
   curl http://localhost:8000/api/v1/heartbeat
   ```

   You should see: `{"nanosecond heartbeat": ...}`

## Option 2: Using Docker (Alternative)

If you prefer Docker:

1. **Pull ChromaDB image:**
   ```bash
   docker pull chromadb/chroma
   ```

2. **Run ChromaDB container:**
   ```bash
   docker run -d \
     --name chromadb \
     -p 8000:8000 \
     chromadb/chroma
   ```

3. **Verify it's running:**
   ```bash
   curl http://localhost:8000/api/v1/heartbeat
   ```

## Option 3: Using Homebrew (If Available)

If ChromaDB is available via Homebrew in the future:

```bash
brew install chromadb
chroma run --host localhost --port 8000
```

## Creating Your First Collection

Once ChromaDB is running, create a collection using Python:

```python
import chromadb

# Connect to local ChromaDB
client = chromadb.HttpClient(host="localhost", port=8000)

# Create collection
collection = client.create_collection(
    name="code-collection",
    metadata={"description": "Code snippets for semantic search"}
)

# Add some test code
collection.add(
    documents=[
        "public class UserService { public User findById(Long id) { return userRepository.findById(id); } }",
        "public interface UserRepository extends JpaRepository<User, Long> { }"
    ],
    metadatas=[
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
    ],
    ids=["user-service-1", "user-repository-1"]
)

print("Collection created and populated!")
```

## Running ChromaDB as a Background Service (macOS)

To run ChromaDB in the background on Mac:

### Using launchd (Recommended for macOS)

1. **Create a plist file** at `~/Library/LaunchAgents/com.chromadb.plist`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>Label</key>
    <string>com.chromadb</string>
    <key>ProgramArguments</key>
    <array>
        <string>/usr/local/bin/chroma</string>
        <string>run</string>
        <string>--host</string>
        <string>localhost</string>
        <string>--port</string>
        <string>8000</string>
    </array>
    <key>RunAtLoad</key>
    <true/>
    <key>KeepAlive</key>
    <true/>
    <key>StandardOutPath</key>
    <string>/tmp/chromadb.log</string>
    <key>StandardErrorPath</key>
    <string>/tmp/chromadb.error.log</string>
</dict>
</plist>
```

2. **Load the service:**
   ```bash
   launchctl load ~/Library/LaunchAgents/com.chromadb.plist
   ```

3. **Start the service:**
   ```bash
   launchctl start com.chromadb
   ```

4. **Check status:**
   ```bash
   launchctl list | grep chromadb
   ```

### Using nohup (Simple Alternative)

```bash
nohup chroma run --host localhost --port 8000 > /tmp/chromadb.log 2>&1 &
```

## Verifying MCP Server Connection

Once ChromaDB is running, test the connection from your MCP server:

```bash
# Test ChromaDB connection
curl http://localhost:8000/api/v1/heartbeat

# Test MCP server code search endpoint
curl -X POST http://localhost:8080/mcp/code-search \
  -H "Content-Type: application/json" \
  -d '{
    "method": "code_search",
    "params": {
      "query": "user service"
    }
  }'
```

## Troubleshooting

### Port Already in Use

If port 8000 is already in use:

1. **Find what's using the port:**
   ```bash
   lsof -i :8000
   ```

2. **Kill the process:**
   ```bash
   kill -9 <PID>
   ```

3. **Or use a different port** and update `application.yml`:
   ```yaml
   chromadb:
     port: 8001
   ```

### ChromaDB Not Starting

1. **Check Python version:**
   ```bash
   python3 --version  # Should be 3.8+
   ```

2. **Reinstall ChromaDB:**
   ```bash
   pip uninstall chromadb
   pip install chromadb
   ```

3. **Check logs:**
   ```bash
   tail -f /tmp/chromadb.log
   ```

### Connection Refused

If you get "Connection refused" errors:

1. **Verify ChromaDB is running:**
   ```bash
   ps aux | grep chroma
   ```

2. **Check firewall settings** (macOS firewall shouldn't block localhost)

3. **Test with curl:**
   ```bash
   curl -v http://localhost:8000/api/v1/heartbeat
   ```

## Configuration for MCP Server

Your `application.yml` should have:

```yaml
chromadb:
  host: localhost
  port: 8000
  scheme: http
  collection-name: code-collection
```

This is already the default, so no changes needed if ChromaDB is running on the default port!

## Next Steps

1. Start ChromaDB server
2. Create your code collection (see examples above)
3. Start your MCP server: `mvn spring-boot:run`
4. Test code search functionality

For more details, see `EXAMPLES.md` and `README.md`.

