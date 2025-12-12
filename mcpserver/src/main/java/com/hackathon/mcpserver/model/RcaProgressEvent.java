package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RcaProgressEvent {
    private String eventType; // STEP_STARTED, STEP_COMPLETED, DATA_FETCHED, LLM_QUERY, ERROR
    private String step; // TRANSACTION_FETCH, LOGS_FETCH, CODE_FETCH, CONFIG_FETCH, LLM_ANALYSIS, etc.
    private String message;
    private Object data; // Additional data for the step
    private Integer progress; // 0-100
    private Long timestamp;
    
    public RcaProgressEvent(String eventType, String step, String message) {
        this.eventType = eventType;
        this.step = step;
        this.message = message;
        this.timestamp = System.currentTimeMillis();
    }
    
    public RcaProgressEvent(String eventType, String step, String message, Integer progress) {
        this.eventType = eventType;
        this.step = step;
        this.message = message;
        this.progress = progress;
        this.timestamp = System.currentTimeMillis();
    }
}

