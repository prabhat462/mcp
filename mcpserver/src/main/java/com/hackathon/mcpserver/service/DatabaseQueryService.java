package com.hackathon.mcpserver.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseQueryService {

    private final JdbcTemplate jdbcTemplate;
    private final QueryBuilderService queryBuilderService;

    public List<Map<String, Object>> executeQuery(String userPrompt) {
        try {
            String sqlQuery = queryBuilderService.buildQuery(userPrompt);
            log.info("Generated SQL: {}", sqlQuery);
            
            List<Map<String, Object>> results = jdbcTemplate.queryForList(sqlQuery);
            return results;
        } catch (Exception e) {
            log.error("Error executing query", e);
            throw new RuntimeException("Failed to execute query: " + e.getMessage(), e);
        }
    }

    public List<Map<String, Object>> executeRawQuery(String sqlQuery) {
        try {
            log.info("Executing SQL: {}", sqlQuery);
            return jdbcTemplate.queryForList(sqlQuery);
        } catch (Exception e) {
            log.error("Error executing raw query", e);
            throw new RuntimeException("Failed to execute query: " + e.getMessage(), e);
        }
    }
}

