#!/usr/bin/env python3
"""
Codebase Indexing Script for ChromaDB

This script indexes your codebase into ChromaDB for semantic code search.
It recursively scans source directories, extracts code, and creates embeddings.

Requirements:
- Python 3.8+
- chromadb: pip install chromadb
- ChromaDB server running on localhost:8000 (or configure below)

Usage:
    python index_codebase.py [options]

Options:
    --codebase-path PATH    Path to codebase root (default: current directory)
    --collection-name NAME  ChromaDB collection name (default: code-collection)
    --host HOST            ChromaDB host (default: localhost)
    --port PORT            ChromaDB port (default: 8000)
    --chunk-size SIZE      Code chunk size in lines (default: 50)
    --exclude-dirs DIRS    Comma-separated directories to exclude
    --file-extensions EXTS Comma-separated file extensions to include
    --dry-run              Show what would be indexed without actually indexing
"""

import os
import sys
import argparse
import re
from pathlib import Path
from typing import List, Dict, Tuple, Optional
import chromadb
from chromadb.config import Settings

# Default configuration
DEFAULT_COLLECTION_NAME = "code-collection"
DEFAULT_HOST = "localhost"
DEFAULT_PORT = 8000
DEFAULT_CHUNK_SIZE = 50

# Default file extensions to index
DEFAULT_EXTENSIONS = {
    '.java', '.js', '.jsx', '.ts', '.tsx', '.py', '.go', '.rs', '.cpp', '.c', 
    '.h', '.hpp', '.cs', '.php', '.rb', '.swift', '.kt', '.scala', '.clj',
    '.sql', '.sh', '.bash', '.yaml', '.yml', '.json', '.xml', '.html', '.css',
    '.vue', '.svelte', '.dart', '.r', '.m', '.mm'
}

# Default directories to exclude
DEFAULT_EXCLUDE_DIRS = {
    'target', 'build', 'node_modules', '.git', '.svn', '.hg', '.idea', '.vscode',
    'dist', 'out', 'bin', 'obj', '__pycache__', '.pytest_cache', '.gradle',
    'venv', 'env', '.venv', 'vendor', 'bower_components', '.next', '.nuxt'
}

# Language detection patterns
LANGUAGE_PATTERNS = {
    'java': r'\.java$',
    'javascript': r'\.(js|jsx)$',
    'typescript': r'\.(ts|tsx)$',
    'python': r'\.py$',
    'go': r'\.go$',
    'rust': r'\.rs$',
    'cpp': r'\.(cpp|cxx|cc)$',
    'c': r'\.c$',
    'csharp': r'\.cs$',
    'php': r'\.php$',
    'ruby': r'\.rb$',
    'swift': r'\.swift$',
    'kotlin': r'\.kt$',
    'scala': r'\.scala$',
    'sql': r'\.sql$',
    'shell': r'\.(sh|bash)$',
    'yaml': r'\.(yaml|yml)$',
    'json': r'\.json$',
    'xml': r'\.xml$',
    'html': r'\.html$',
    'css': r'\.css$'
}


def detect_language(file_path: str) -> str:
    """Detect programming language from file extension."""
    ext = Path(file_path).suffix.lower()
    for lang, pattern in LANGUAGE_PATTERNS.items():
        if re.search(pattern, file_path, re.IGNORECASE):
            return lang
    return 'unknown'


def should_exclude_path(path: Path, exclude_dirs: set) -> bool:
    """Check if a path should be excluded."""
    parts = path.parts
    for part in parts:
        if part in exclude_dirs:
            return True
    return False


def is_binary_file(file_path: str) -> bool:
    """Check if a file is binary."""
    try:
        with open(file_path, 'rb') as f:
            chunk = f.read(8192)
            if b'\0' in chunk:
                return True
            # Check for common binary extensions
            binary_exts = {'.class', '.jar', '.war', '.ear', '.zip', '.tar', 
                          '.gz', '.png', '.jpg', '.jpeg', '.gif', '.ico',
                          '.pdf', '.exe', '.dll', '.so', '.dylib', '.woff',
                          '.woff2', '.ttf', '.eot', '.otf'}
            return Path(file_path).suffix.lower() in binary_exts
    except Exception:
        return True


def chunk_code(content: str, chunk_size: int = DEFAULT_CHUNK_SIZE) -> List[Tuple[str, int, int]]:
    """
    Split code into chunks.
    Returns list of (chunk_text, start_line, end_line) tuples.
    """
    lines = content.split('\n')
    chunks = []
    
    for i in range(0, len(lines), chunk_size):
        chunk_lines = lines[i:i + chunk_size]
        chunk_text = '\n'.join(chunk_lines)
        start_line = i + 1
        end_line = min(i + chunk_size, len(lines))
        chunks.append((chunk_text, start_line, end_line))
    
    return chunks


def extract_code_metadata(file_path: str, content: str, language: str) -> Dict:
    """Extract metadata from code file."""
    metadata = {
        'file_path': file_path,
        'language': language,
        'line_count': len(content.split('\n'))
    }
    
    # Try to extract class/function names for Java files
    if language == 'java':
        class_match = re.search(r'public\s+(?:class|interface|enum)\s+(\w+)', content)
        if class_match:
            metadata['class_name'] = class_match.group(1)
    
    # Try to extract function names for JavaScript/TypeScript
    elif language in ['javascript', 'typescript']:
        func_match = re.search(r'(?:export\s+)?(?:async\s+)?function\s+(\w+)', content)
        if func_match:
            metadata['function_name'] = func_match.group(1)
    
    # Try to extract class names for Python
    elif language == 'python':
        class_match = re.search(r'class\s+(\w+)', content)
        if class_match:
            metadata['class_name'] = class_match.group(1)
    
    return metadata


def scan_codebase(
    root_path: str,
    file_extensions: set,
    exclude_dirs: set,
    chunk_size: int = DEFAULT_CHUNK_SIZE
) -> List[Dict]:
    """
    Scan codebase and prepare documents for indexing.
    Returns list of document dictionaries.
    """
    documents = []
    root = Path(root_path).resolve()
    
    print(f"Scanning codebase: {root}")
    print(f"Including extensions: {', '.join(sorted(file_extensions))}")
    print(f"Excluding directories: {', '.join(sorted(exclude_dirs))}")
    print()
    
    file_count = 0
    chunk_count = 0
    
    for file_path in root.rglob('*'):
        # Skip if excluded
        if should_exclude_path(file_path, exclude_dirs):
            continue
        
        # Skip if not a file
        if not file_path.is_file():
            continue
        
        # Skip if extension not in allowed list
        if file_path.suffix.lower() not in file_extensions:
            continue
        
        # Skip binary files
        if is_binary_file(str(file_path)):
            continue
        
        try:
            # Read file content
            with open(file_path, 'r', encoding='utf-8', errors='ignore') as f:
                content = f.read()
            
            # Skip empty files
            if not content.strip():
                continue
            
            # Detect language
            language = detect_language(str(file_path))
            
            # Get relative path
            rel_path = str(file_path.relative_to(root))
            
            # Chunk code if file is large
            if len(content.split('\n')) > chunk_size * 2:
                chunks = chunk_code(content, chunk_size)
                for chunk_text, start_line, end_line in chunks:
                    chunk_id = f"{rel_path}:{start_line}-{end_line}"
                    chunk_metadata = extract_code_metadata(rel_path, chunk_text, language)
                    chunk_metadata['start_line'] = start_line
                    chunk_metadata['end_line'] = end_line
                    chunk_metadata['is_chunk'] = True
                    
                    documents.append({
                        'id': chunk_id,
                        'document': chunk_text,
                        'metadata': chunk_metadata
                    })
                    chunk_count += 1
            else:
                # Index entire file
                file_id = rel_path
                file_metadata = extract_code_metadata(rel_path, content, language)
                file_metadata['is_chunk'] = False
                
                documents.append({
                    'id': file_id,
                    'document': content,
                    'metadata': file_metadata
                })
                chunk_count += 1
            
            file_count += 1
            if file_count % 100 == 0:
                print(f"Processed {file_count} files, {chunk_count} documents...", end='\r')
        
        except Exception as e:
            print(f"\nWarning: Error processing {file_path}: {e}", file=sys.stderr)
            continue
    
    print(f"\n\nScan complete: {file_count} files, {chunk_count} documents")
    return documents


def index_documents(
    documents: List[Dict],
    collection_name: str,
    host: str = DEFAULT_HOST,
    port: int = DEFAULT_PORT,
    dry_run: bool = False
):
    """Index documents into ChromaDB."""
    if dry_run:
        print(f"\nDRY RUN: Would index {len(documents)} documents to collection '{collection_name}'")
        print(f"Sample documents:")
        for i, doc in enumerate(documents[:5]):
            print(f"  {i+1}. {doc['id']} ({doc['metadata'].get('language', 'unknown')})")
        if len(documents) > 5:
            print(f"  ... and {len(documents) - 5} more")
        return
    
    print(f"\nConnecting to ChromaDB at {host}:{port}...")
    
    try:
        # Connect to ChromaDB
        client = chromadb.HttpClient(host=host, port=port)
        
        # Get or create collection
        try:
            collection = client.get_collection(name=collection_name)
            print(f"Using existing collection: {collection_name}")
        except Exception:
            collection = client.create_collection(
                name=collection_name,
                metadata={"description": "Codebase index for semantic search"}
            )
            print(f"Created new collection: {collection_name}")
        
        # Batch insert documents
        batch_size = 100
        total = len(documents)
        
        print(f"Indexing {total} documents in batches of {batch_size}...")
        
        for i in range(0, total, batch_size):
            batch = documents[i:i + batch_size]
            
            ids = [doc['id'] for doc in batch]
            docs = [doc['document'] for doc in batch]
            metadatas = [doc['metadata'] for doc in batch]
            
            collection.add(
                ids=ids,
                documents=docs,
                metadatas=metadatas
            )
            
            print(f"Indexed {min(i + batch_size, total)}/{total} documents...", end='\r')
        
        print(f"\n\nSuccessfully indexed {total} documents!")
        
        # Get collection info
        count = collection.count()
        print(f"Collection now contains {count} total documents")
        
    except Exception as e:
        print(f"\nError indexing documents: {e}", file=sys.stderr)
        sys.exit(1)


def main():
    parser = argparse.ArgumentParser(
        description='Index codebase into ChromaDB for semantic search',
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__
    )
    
    parser.add_argument(
        '--codebase-path',
        type=str,
        default='.',
        help=f'Path to codebase root (default: current directory)'
    )
    
    parser.add_argument(
        '--collection-name',
        type=str,
        default=DEFAULT_COLLECTION_NAME,
        help=f'ChromaDB collection name (default: {DEFAULT_COLLECTION_NAME})'
    )
    
    parser.add_argument(
        '--host',
        type=str,
        default=DEFAULT_HOST,
        help=f'ChromaDB host (default: {DEFAULT_HOST})'
    )
    
    parser.add_argument(
        '--port',
        type=int,
        default=DEFAULT_PORT,
        help=f'ChromaDB port (default: {DEFAULT_PORT})'
    )
    
    parser.add_argument(
        '--chunk-size',
        type=int,
        default=DEFAULT_CHUNK_SIZE,
        help=f'Code chunk size in lines (default: {DEFAULT_CHUNK_SIZE})'
    )
    
    parser.add_argument(
        '--exclude-dirs',
        type=str,
        help='Comma-separated directories to exclude (default: target,build,node_modules,.git,etc.)'
    )
    
    parser.add_argument(
        '--file-extensions',
        type=str,
        help='Comma-separated file extensions to include (default: .java,.js,.py,etc.)'
    )
    
    parser.add_argument(
        '--dry-run',
        action='store_true',
        help='Show what would be indexed without actually indexing'
    )
    
    args = parser.parse_args()
    
    # Parse exclude directories
    if args.exclude_dirs:
        exclude_dirs = set(d.strip() for d in args.exclude_dirs.split(','))
    else:
        exclude_dirs = DEFAULT_EXCLUDE_DIRS.copy()
    
    # Parse file extensions
    if args.file_extensions:
        file_extensions = set(ext.strip() for ext in args.file_extensions.split(','))
        # Ensure extensions start with dot
        file_extensions = {ext if ext.startswith('.') else f'.{ext}' for ext in file_extensions}
    else:
        file_extensions = DEFAULT_EXTENSIONS.copy()
    
    # Validate codebase path
    codebase_path = Path(args.codebase_path).resolve()
    if not codebase_path.exists():
        print(f"Error: Codebase path does not exist: {codebase_path}", file=sys.stderr)
        sys.exit(1)
    
    if not codebase_path.is_dir():
        print(f"Error: Codebase path is not a directory: {codebase_path}", file=sys.stderr)
        sys.exit(1)
    
    # Scan codebase
    documents = scan_codebase(
        str(codebase_path),
        file_extensions,
        exclude_dirs,
        args.chunk_size
    )
    
    if not documents:
        print("No documents found to index. Check your file extensions and exclude directories.")
        sys.exit(1)
    
    # Index documents
    index_documents(
        documents,
        args.collection_name,
        args.host,
        args.port,
        args.dry_run
    )


if __name__ == '__main__':
    main()

