package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RcaRequest {
    private String transactionId;
    private String prompt; // e.g., "find the RCA for this transaction"
    private Integer maxIterations; // Maximum number of LLM iterations (default: 3)
    private Boolean includeCode; // Whether to include code context (default: true)
    private Boolean includeLogs; // Whether to include logs (default: true)
    private Boolean includeConfigs; // Whether to include configs (default: true)
}

