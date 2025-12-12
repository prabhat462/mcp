package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class McpRequest {
    private String method;
    private Params params;
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Params {
        private String prompt;
        private String query;
        private String context;
    }
}

