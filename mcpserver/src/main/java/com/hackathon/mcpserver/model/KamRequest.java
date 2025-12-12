package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class KamRequest {
    private String merchantId; // Required - merchant ID for KAM context
    private String query; // User query/question
    private String sessionId; // Optional - for conversation context
    private Map<String, Object> metadata; // Optional metadata
}

