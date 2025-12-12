package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LogEntry {
    private String id;
    private String timestamp;
    private String level;
    private String message;
    private String service;
    private String logger;
    private String thread;
    private Map<String, Object> metadata;
    private String source;
}

