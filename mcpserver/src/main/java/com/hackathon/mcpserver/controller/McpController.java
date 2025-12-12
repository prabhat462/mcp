package com.hackathon.mcpserver.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hackathon.mcpserver.model.ChatRequest;
import com.hackathon.mcpserver.model.ChatResponse;
import com.hackathon.mcpserver.model.LogEntry;
import com.hackathon.mcpserver.model.McpRequest;
import com.hackathon.mcpserver.model.McpResponse;
import com.hackathon.mcpserver.model.RcaRequest;
import com.hackathon.mcpserver.model.RcaResponse;
import com.hackathon.mcpserver.model.RcaProgressEvent;
import com.hackathon.mcpserver.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/mcp")
@RequiredArgsConstructor
@Slf4j
public class McpController {

    private final DatabaseQueryService databaseQueryService;
    private final VectorDatabaseService vectorDatabaseService;
    private final SchemaDiscoveryService schemaDiscoveryService;
    private final LLMService llmService;
    private final LogService logService;
    private final RcaOrchestrationService rcaOrchestrationService;
    private final ChatOrchestrationService chatOrchestrationService;

    @PostMapping("/query")
    public ResponseEntity<McpResponse> queryDatabase(@RequestBody McpRequest request) {
        try {
            String prompt = request.getParams().getPrompt();
            List<Map<String, Object>> results = databaseQueryService.executeQuery(prompt);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(results);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing query", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/query-with-analysis")
    public ResponseEntity<McpResponse> queryWithAnalysis(@RequestBody McpRequest request) {
        try {
            String prompt = request.getParams().getPrompt();
            
            // Execute database query
            List<Map<String, Object>> results = databaseQueryService.executeQuery(prompt);
            
            // Get relevant code from vector DB
            String codeContext = vectorDatabaseService.getConciseCodeContext(prompt, 5);
            
            // Prepare data for LLM
            StringBuilder dataForLLM = new StringBuilder();
            dataForLLM.append("Query Results:\n");
            dataForLLM.append(results.toString()).append("\n\n");
            dataForLLM.append("Relevant Code Context:\n");
            dataForLLM.append(codeContext);
            
            // Send to LLM for analysis
            String analysis = llmService.analyzeData(
                dataForLLM.toString(),
                "Analyze the query results and provide insights."
            );
            
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("queryResults", results);
            responseData.put("codeContext", codeContext);
            responseData.put("analysis", analysis);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(responseData);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing query with analysis", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @GetMapping("/schema")
    public ResponseEntity<McpResponse> getSchema() {
        try {
            String schemaDescription = schemaDiscoveryService.getSchemaDescription();
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(schemaDescription);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching schema", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/code-search")
    public ResponseEntity<McpResponse> searchCode(@RequestBody McpRequest request) {
        try {
            String query = request.getParams().getQuery() != null ? 
                request.getParams().getQuery() : 
                request.getParams().getPrompt();
            
            String codeContext = vectorDatabaseService.getConciseCodeContext(query, 10);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(codeContext);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error searching code", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/analyze")
    public ResponseEntity<McpResponse> analyzeData(@RequestBody McpRequest request) {
        try {
            String data = request.getParams().getContext();
            String analysisPrompt = request.getParams().getPrompt();
            
            String analysis = llmService.analyzeData(data, analysisPrompt);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(analysis);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error analyzing data", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/tools/list")
    public ResponseEntity<Map<String, Object>> listTools() {
        Map<String, Object> tools = new HashMap<>();
        
        Map<String, Object> queryTool = new HashMap<>();
        queryTool.put("name", "query");
        queryTool.put("description", "Query the database using natural language");
        queryTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "prompt", Map.of("type", "string", "description", "Natural language query")
            )
        ));
        
        Map<String, Object> codeSearchTool = new HashMap<>();
        codeSearchTool.put("name", "code_search");
        codeSearchTool.put("description", "Search for relevant code in vector database");
        codeSearchTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "query", Map.of("type", "string", "description", "Code search query")
            )
        ));
        
        Map<String, Object> logSearchTool = new HashMap<>();
        logSearchTool.put("name", "log_search");
        logSearchTool.put("description", "Search logs from OpenSearch");
        logSearchTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "query", Map.of("type", "string", "description", "Search query for logs"),
                "level", Map.of("type", "string", "description", "Log level (ERROR, WARN, INFO, DEBUG)"),
                "service", Map.of("type", "string", "description", "Service name"),
                "startTime", Map.of("type", "string", "description", "Start time (ISO format)"),
                "endTime", Map.of("type", "string", "description", "End time (ISO format)"),
                "size", Map.of("type", "integer", "description", "Number of results")
            )
        ));
        
        tools.put("query", queryTool);
        tools.put("code_search", codeSearchTool);
        tools.put("log_search", logSearchTool);
        tools.put("schema", Map.of(
            "name", "schema",
            "description", "Get database schema information"
        ));
        
        return ResponseEntity.ok(tools);
    }

    @PostMapping("/logs/search")
    public ResponseEntity<McpResponse> searchLogs(@RequestBody Map<String, Object> request) {
        try {
            String query = (String) request.get("query");
            String level = (String) request.get("level");
            String service = (String) request.get("service");
            String startTime = (String) request.get("startTime");
            String endTime = (String) request.get("endTime");
            Integer size = request.get("size") != null ? 
                (request.get("size") instanceof Integer ? (Integer) request.get("size") : 
                 Integer.parseInt(request.get("size").toString())) : null;

            List<LogEntry> logs = logService.fetchLogs(query, level, service, startTime, endTime, size);
            
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("logs", logs);
            responseData.put("count", logs.size());
            responseData.put("summary", logService.getLogSummary(logs));
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(responseData);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error searching logs", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @GetMapping("/logs/recent")
    public ResponseEntity<McpResponse> getRecentLogs(
            @RequestParam(defaultValue = "60") int minutes,
            @RequestParam(required = false) Integer size) {
        try {
            List<LogEntry> logs = logService.fetchRecentLogs(minutes, size);
            
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("logs", logs);
            responseData.put("count", logs.size());
            responseData.put("summary", logService.getLogSummary(logs));
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(responseData);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching recent logs", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @GetMapping("/logs/level/{level}")
    public ResponseEntity<McpResponse> getLogsByLevel(
            @PathVariable String level,
            @RequestParam(required = false) Integer size) {
        try {
            List<LogEntry> logs = logService.fetchLogsByLevel(level, size);
            
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("logs", logs);
            responseData.put("count", logs.size());
            responseData.put("summary", logService.getLogSummary(logs));
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(responseData);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching logs by level", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @GetMapping("/logs/service/{service}")
    public ResponseEntity<McpResponse> getLogsByService(
            @PathVariable String service,
            @RequestParam(required = false) Integer size) {
        try {
            List<LogEntry> logs = logService.fetchLogsByService(service, size);
            
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("logs", logs);
            responseData.put("count", logs.size());
            responseData.put("summary", logService.getLogSummary(logs));
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(responseData);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error fetching logs by service", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/rca")
    public ResponseEntity<McpResponse> performRca(@RequestBody RcaRequest request) {
        try {
            log.info("RCA request received for transaction: {}", request.getTransactionId());
            
            RcaResponse rcaResponse = rcaOrchestrationService.performRca(request);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(rcaResponse);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error performing RCA", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @PostMapping("/rca/simple")
    public ResponseEntity<McpResponse> performSimpleRca(@RequestBody Map<String, Object> request) {
        try {
            String transactionId = (String) request.get("transactionId");
            String prompt = (String) request.getOrDefault("prompt", "find the RCA for this transaction");
            
            if (transactionId == null || transactionId.isEmpty()) {
                McpResponse response = new McpResponse();
                response.setResult("error");
                response.setError("transactionId is required");
                return ResponseEntity.ok(response);
            }
            
            RcaRequest rcaRequest = new RcaRequest();
            rcaRequest.setTransactionId(transactionId);
            rcaRequest.setPrompt(prompt);
            rcaRequest.setMaxIterations((Integer) request.getOrDefault("maxIterations", 3));
            rcaRequest.setIncludeCode((Boolean) request.getOrDefault("includeCode", true));
            rcaRequest.setIncludeLogs((Boolean) request.getOrDefault("includeLogs", true));
            rcaRequest.setIncludeConfigs((Boolean) request.getOrDefault("includeConfigs", true));
            
            RcaResponse rcaResponse = rcaOrchestrationService.performRca(rcaRequest);
            
            McpResponse response = new McpResponse();
            response.setResult("success");
            response.setData(rcaResponse);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error performing simple RCA", e);
            McpResponse response = new McpResponse();
            response.setResult("error");
            response.setError(e.getMessage());
            return ResponseEntity.ok(response);
        }
    }

    @GetMapping(value = "/rca/stream/{transactionId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter performRcaWithStream(@PathVariable String transactionId,
                                          @RequestParam(required = false, defaultValue = "find the RCA for this transaction") String prompt,
                                          @RequestParam(required = false, defaultValue = "3") Integer maxIterations,
                                          @RequestParam(required = false, defaultValue = "true") Boolean includeCode,
                                          @RequestParam(required = false, defaultValue = "true") Boolean includeLogs,
                                          @RequestParam(required = false, defaultValue = "true") Boolean includeConfigs) {
        SseEmitter emitter = new SseEmitter(300000L); // 5 minutes timeout

        RcaRequest request = new RcaRequest();
        request.setTransactionId(transactionId);
        request.setPrompt(prompt);
        request.setMaxIterations(maxIterations);
        request.setIncludeCode(includeCode);
        request.setIncludeLogs(includeLogs);
        request.setIncludeConfigs(includeConfigs);

        // Run RCA in a separate thread to avoid blocking
        new Thread(() -> {
            try {
                RcaResponse response = rcaOrchestrationService.performRca(request, event -> {
                    try {
                        ObjectMapper mapper = new ObjectMapper();
                        String json = mapper.writeValueAsString(event);
                        emitter.send(SseEmitter.event()
                            .name(event.getEventType())
                            .data(json));
                    } catch (Exception e) {
                        log.error("Error sending SSE event", e);
                        emitter.completeWithError(e);
                    }
                });

                // Send final response
                ObjectMapper mapper = new ObjectMapper();
                String finalJson = mapper.writeValueAsString(response);
                emitter.send(SseEmitter.event()
                    .name("COMPLETE")
                    .data(finalJson));
                emitter.complete();
            } catch (Exception e) {
                log.error("Error in RCA stream", e);
                emitter.completeWithError(e);
            }
        }).start();

        return emitter;
    }

    @PostMapping(value = "/rca/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter performRcaWithStreamPost(@RequestBody RcaRequest request) {
        SseEmitter emitter = new SseEmitter(300000L); // 5 minutes timeout

        // Run RCA in a separate thread to avoid blocking
        new Thread(() -> {
            try {
                RcaResponse response = rcaOrchestrationService.performRca(request, event -> {
                    try {
                        ObjectMapper mapper = new ObjectMapper();
                        String json = mapper.writeValueAsString(event);
                        emitter.send(SseEmitter.event()
                            .name(event.getEventType())
                            .data(json));
                    } catch (Exception e) {
                        log.error("Error sending SSE event", e);
                        emitter.completeWithError(e);
                    }
                });

                // Send final response
                ObjectMapper mapper = new ObjectMapper();
                String finalJson = mapper.writeValueAsString(response);
                emitter.send(SseEmitter.event()
                    .name("COMPLETE")
                    .data(finalJson));
                emitter.complete();
            } catch (Exception e) {
                log.error("Error in RCA stream", e);
                emitter.completeWithError(e);
            }
        }).start();

        return emitter;
    }

    /**
     * Unified Chat Endpoint - Intelligent routing for chatbot interface
     * 
     * This endpoint accepts natural language messages and automatically routes them
     * to the appropriate service (query, RCA, log search, code search, etc.)
     * Supports conversation context through sessionId for follow-up questions.
     * 
     * @param request Chat request with message and optional sessionId
     * @return Chat response with intelligent routing result
     */
    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        try {
            log.info("Chat request received: sessionId={}, message={}", 
                request.getSessionId(), 
                request.getMessage() != null ? request.getMessage().substring(0, Math.min(100, request.getMessage().length())) : "null");
            
            ChatResponse response = chatOrchestrationService.processMessage(request);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Error processing chat request", e);
            ChatResponse errorResponse = new ChatResponse();
            errorResponse.setResult("error");
            errorResponse.setError("Failed to process your message: " + e.getMessage());
            errorResponse.setSessionId(request.getSessionId());
            return ResponseEntity.ok(errorResponse);
        }
    }
}

