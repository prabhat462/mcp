package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DevOpsRequest {
    private String merchantId; // Required - merchant ID for analysis
    private String query; // User query/question
    private String sessionId; // Optional - for conversation context
    private Integer saleSeasonMultiplier; // Optional - expected TPS multiplier for sale season (default: 3-5x)
    private Map<String, Object> metadata; // Optional metadata
}

