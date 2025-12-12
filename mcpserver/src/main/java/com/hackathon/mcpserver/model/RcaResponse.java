package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RcaResponse {
    private String transactionId;
    private Map<String, Object> transactionDetails;
    private List<Map<String, Object>> relatedLogs;
    private String codeContext;
    private Map<String, Object> merchantConfigs;
    private Map<String, Object> relatedData;
    private String rcaAnalysis;
    private Integer iterations;
    private List<String> dataFetched; // Track what data was fetched
    private List<String> llmQueries; // Track LLM queries made
}

