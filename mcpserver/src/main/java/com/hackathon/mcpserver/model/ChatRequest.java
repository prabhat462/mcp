package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {
    private String message;
    private String sessionId; // Optional - if provided, maintains conversation context
    private Map<String, Object> metadata; // Optional metadata (e.g., transactionId, merchantId)
}

