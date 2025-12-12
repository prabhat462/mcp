package com.hackathon.mcpserver.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hackathon.mcpserver.model.CodeResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.*;

@Service
@Slf4j
public class VectorDatabaseService {

    private final WebClient chromaDBClient;
    private final ObjectMapper objectMapper;

    public VectorDatabaseService(@Qualifier("chromaDBClient") WebClient chromaDBClient, ObjectMapper objectMapper) {
        this.chromaDBClient = chromaDBClient;
        this.objectMapper = objectMapper;
    }

    @Value("${chromadb.collection-name:code-collection}")
    private String collectionName;

    public List<CodeResult> searchRelevantCode(String query, int maxResults) {
        return vectorSearch(query, maxResults);
    }

    public List<CodeResult> vectorSearch(String query, int maxResults) {
        try {
            // Build ChromaDB query request
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("query_texts", Collections.singletonList(query));
            requestBody.put("n_results", maxResults);
            requestBody.put("include", Arrays.asList("documents", "metadatas", "distances"));

            String url = String.format("/api/v1/collections/%s/query", collectionName);

            String response = chromaDBClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(30))
                .block();

            if (response == null || response.isEmpty()) {
                log.warn("Empty response from ChromaDB");
                return new ArrayList<>();
            }

            JsonNode jsonResponse = objectMapper.readTree(response);
            return parseChromaDBResponse(jsonResponse);

        } catch (Exception e) {
            log.error("Error performing vector search in ChromaDB", e);
            return new ArrayList<>();
        }
    }

    public List<CodeResult> vectorSearchWithEmbeddings(List<Float> queryEmbedding, int maxResults) {
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("query_embeddings", Collections.singletonList(queryEmbedding));
            requestBody.put("n_results", maxResults);
            requestBody.put("include", Arrays.asList("documents", "metadatas", "distances"));

            String url = String.format("/api/v1/collections/%s/query", collectionName);

            String response = chromaDBClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(30))
                .block();

            if (response == null || response.isEmpty()) {
                log.warn("Empty response from ChromaDB");
                return new ArrayList<>();
            }

            JsonNode jsonResponse = objectMapper.readTree(response);
            return parseChromaDBResponse(jsonResponse);

        } catch (Exception e) {
            log.error("Error performing vector search with embeddings in ChromaDB", e);
            return new ArrayList<>();
        }
    }

    private List<CodeResult> parseChromaDBResponse(JsonNode jsonResponse) {
        List<CodeResult> results = new ArrayList<>();

        try {
            JsonNode ids = jsonResponse.get("ids");
            JsonNode documents = jsonResponse.get("documents");
            JsonNode metadatas = jsonResponse.get("metadatas");
            JsonNode distances = jsonResponse.get("distances");

            if (ids == null || !ids.isArray() || ids.size() == 0) {
                return results;
            }

            // ChromaDB returns arrays of arrays - first array is for each query, second is results
            JsonNode firstQueryResults = ids.get(0);
            JsonNode firstQueryDocuments = documents != null && documents.isArray() ? documents.get(0) : null;
            JsonNode firstQueryMetadatas = metadatas != null && metadatas.isArray() ? metadatas.get(0) : null;
            JsonNode firstQueryDistances = distances != null && distances.isArray() ? distances.get(0) : null;

            if (firstQueryResults == null || !firstQueryResults.isArray()) {
                return results;
            }

            for (int i = 0; i < firstQueryResults.size(); i++) {
                CodeResult codeResult = new CodeResult();

                // Get document (code)
                if (firstQueryDocuments != null && firstQueryDocuments.isArray() && i < firstQueryDocuments.size()) {
                    String document = firstQueryDocuments.get(i).asText();
                    codeResult.setCode(document);
                }

                // Get metadata
                if (firstQueryMetadatas != null && firstQueryMetadatas.isArray() && i < firstQueryMetadatas.size()) {
                    JsonNode metadata = firstQueryMetadatas.get(i);
                    if (metadata != null && metadata.isObject()) {
                        if (metadata.has("file_path")) {
                            codeResult.setFilePath(metadata.get("file_path").asText());
                        }
                        if (metadata.has("description")) {
                            codeResult.setDescription(metadata.get("description").asText());
                        }
                        if (metadata.has("language")) {
                            codeResult.setLanguage(metadata.get("language").asText());
                        }
                    }
                }

                // Get distance (convert to score - lower distance = higher score)
                if (firstQueryDistances != null && firstQueryDistances.isArray() && i < firstQueryDistances.size()) {
                    double distance = firstQueryDistances.get(i).asDouble();
                    // Convert distance to score (1 / (1 + distance) for similarity score)
                    double score = 1.0 / (1.0 + distance);
                    codeResult.setScore(score);
                } else {
                    codeResult.setScore(1.0);
                }

                results.add(codeResult);
            }

        } catch (Exception e) {
            log.error("Error parsing ChromaDB response", e);
        }

        return results;
    }

    public String getConciseCodeContext(String query, int maxResults) {
        List<CodeResult> results = vectorSearch(query, maxResults);
        
        if (results.isEmpty()) {
            return "No relevant code found.";
        }
        
        StringBuilder context = new StringBuilder();
        context.append("Relevant code snippets:\n\n");
        
        for (int i = 0; i < results.size(); i++) {
            CodeResult result = results.get(i);
            context.append(String.format("[%d] %s (Score: %.2f)\n", 
                i + 1, 
                result.getFilePath() != null ? result.getFilePath() : "Unknown", 
                result.getScore() != null ? result.getScore() : 0.0));
            
            if (result.getDescription() != null) {
                context.append("Description: ").append(result.getDescription()).append("\n");
            }
            
            if (result.getCode() != null) {
                // Truncate code if too long
                String code = result.getCode();
                if (code.length() > 500) {
                    code = code.substring(0, 500) + "...";
                }
                context.append("Code:\n").append(code).append("\n");
            }
            context.append("\n");
        }
        
        return context.toString();
    }

    public boolean checkCollectionExists() {
        try {
            String url = String.format("/api/v1/collections/%s", collectionName);
            String response = chromaDBClient.get()
                .uri(url)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .block();
            return response != null && !response.isEmpty();
        } catch (Exception e) {
            log.warn("Collection {} does not exist or is not accessible", collectionName, e);
            return false;
        }
    }
}
