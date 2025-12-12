package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    private String result; // "success" or "error"
    private String response; // The actual response message
    private String sessionId; // Session ID for follow-up questions
    private String actionType; // Type of action performed (e.g., "query", "rca", "log_search", "code_search")
    private Object data; // Additional data (query results, RCA results, etc.)
    private Map<String, Object> metadata; // Additional metadata
    private String error; // Error message if result is "error"
    private List<ChatMessage> conversationHistory; // Optional: recent conversation history
}

