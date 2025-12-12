package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.TableSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueryBuilderService {

    private final SchemaDiscoveryService schemaDiscoveryService;
    private final LLMService llmService;

    public String buildQuery(String userPrompt) {
        Map<String, TableSchema> schemaMap = schemaDiscoveryService.getSchemaMap();
        String schemaDescription = schemaDiscoveryService.getSchemaDescription();

        // First, try to identify tables and columns from the prompt
        List<String> relevantTables = identifyRelevantTables(userPrompt, schemaMap);
        
        if (relevantTables.isEmpty()) {
            // Use LLM to help identify relevant tables
            relevantTables = identifyTablesWithLLM(userPrompt, schemaDescription);
        }

        // Build query based on identified tables
        return constructSQLQuery(userPrompt, relevantTables, schemaMap);
    }

    private List<String> identifyRelevantTables(String prompt, Map<String, TableSchema> schemaMap) {
        String lowerPrompt = prompt.toLowerCase();
        List<String> relevantTables = new ArrayList<>();

        for (String tableName : schemaMap.keySet()) {
            if (lowerPrompt.contains(tableName.toLowerCase())) {
                relevantTables.add(schemaMap.get(tableName).getTableName());
            }
        }

        return relevantTables;
    }

    private List<String> identifyTablesWithLLM(String prompt, String schemaDescription) {
        String llmPrompt = String.format(
            "Given the following database schema:\n\n%s\n\n" +
            "User query: %s\n\n" +
            "Identify which tables are relevant to answer this query. " +
            "Return only a comma-separated list of table names, nothing else.",
            schemaDescription, prompt
        );

        try {
            String response = llmService.generateResponse(llmPrompt);
            return Arrays.stream(response.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Error identifying tables with LLM", e);
            return Collections.emptyList();
        }
    }

    private String constructSQLQuery(String prompt, List<String> tables, Map<String, TableSchema> schemaMap) {
        if (tables.isEmpty()) {
            return "SELECT * FROM (SELECT 1) AS no_tables_found";
        }

        // Build JOIN clauses
        StringBuilder query = new StringBuilder();
        Set<String> joinedTables = new HashSet<>();
        
        // Determine query type
        String queryType = determineQueryType(prompt);
        
        if (queryType.equals("SELECT")) {
            query.append("SELECT ");
            
            // Identify columns from prompt or use *
            String columns = identifyColumns(prompt, tables, schemaMap);
            query.append(columns);
            
            query.append(" FROM ").append(tables.get(0));
            joinedTables.add(tables.get(0));
            
            // Add JOINs for related tables
            for (int i = 1; i < tables.size(); i++) {
                String joinClause = buildJoinClause(tables.get(0), tables.get(i), schemaMap);
                if (joinClause != null && !joinedTables.contains(tables.get(i))) {
                    query.append(" ").append(joinClause);
                    joinedTables.add(tables.get(i));
                }
            }
            
            // Add WHERE clause
            String whereClause = buildWhereClause(prompt, tables, schemaMap);
            if (whereClause != null && !whereClause.isEmpty()) {
                query.append(" WHERE ").append(whereClause);
            }
            
            // Add ORDER BY if mentioned
            String orderBy = extractOrderBy(prompt);
            if (orderBy != null) {
                query.append(" ORDER BY ").append(orderBy);
            }
            
            // Add LIMIT if mentioned
            Integer limit = extractLimit(prompt);
            if (limit != null) {
                query.append(" LIMIT ").append(limit);
            }
        } else {
            // For other query types, use LLM to generate
            return generateQueryWithLLM(prompt, tables, schemaMap);
        }

        return query.toString();
    }

    private String determineQueryType(String prompt) {
        String lower = prompt.toLowerCase();
        if (lower.contains("insert") || lower.contains("add") || lower.contains("create")) {
            return "INSERT";
        } else if (lower.contains("update") || lower.contains("modify") || lower.contains("change")) {
            return "UPDATE";
        } 
        return "SELECT";
    }

    private String identifyColumns(String prompt, List<String> tables, Map<String, TableSchema> schemaMap) {
        // Try to identify specific columns from prompt
        List<String> columns = new ArrayList<>();
        
        for (String tableName : tables) {
            TableSchema schema = schemaMap.get(tableName.toLowerCase());
            if (schema != null) {
                for (var column : schema.getColumns()) {
                    String colName = column.getColumnName().toLowerCase();
                    if (prompt.toLowerCase().contains(colName)) {
                        columns.add(tableName + "." + column.getColumnName());
                    }
                }
            }
        }
        
        if (columns.isEmpty()) {
            // If no specific columns found, use all columns from first table or *
            if (!tables.isEmpty()) {
                TableSchema schema = schemaMap.get(tables.get(0).toLowerCase());
                if (schema != null && schema.getColumns().size() <= 10) {
                    return schema.getColumns().stream()
                        .map(c -> tables.get(0) + "." + c.getColumnName())
                        .collect(Collectors.joining(", "));
                }
            }
            return "*";
        }
        
        return String.join(", ", columns);
    }

    private String buildJoinClause(String table1, String table2, Map<String, TableSchema> schemaMap) {
        TableSchema schema1 = schemaMap.get(table1.toLowerCase());
        TableSchema schema2 = schemaMap.get(table2.toLowerCase());
        
        if (schema1 == null || schema2 == null) {
            return null;
        }
        
        // Check if table1 has FK to table2
        for (var fk : schema1.getForeignKeys()) {
            if (fk.getReferencedTableName().equalsIgnoreCase(table2)) {
                return String.format("LEFT JOIN %s ON %s.%s = %s.%s",
                    table2, table1, fk.getColumnName(),
                    table2, fk.getReferencedColumnName());
            }
        }
        
        // Check if table2 has FK to table1
        for (var fk : schema2.getForeignKeys()) {
            if (fk.getReferencedTableName().equalsIgnoreCase(table1)) {
                return String.format("LEFT JOIN %s ON %s.%s = %s.%s",
                    table2, table2, fk.getColumnName(),
                    table1, fk.getReferencedColumnName());
            }
        }
        
        return null;
    }

    private String buildWhereClause(String prompt, List<String> tables, Map<String, TableSchema> schemaMap) {
        List<String> conditions = new ArrayList<>();
        
        // Extract conditions from prompt using simple patterns
        Pattern pattern = Pattern.compile("(\\w+)\\s*(=|>|<|>=|<=|like|contains)\\s*['\"]?([^'\"]+)['\"]?", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(prompt);
        
        while (matcher.find()) {
            String column = matcher.group(1);
            String operator = matcher.group(2);
            String value = matcher.group(3);
            
            // Find which table this column belongs to
            String tableName = findTableForColumn(column, tables, schemaMap);
            if (tableName != null) {
                if (operator.equalsIgnoreCase("like") || operator.equalsIgnoreCase("contains")) {
                    conditions.add(String.format("%s.%s LIKE '%%%s%%'", tableName, column, value));
                } else {
                    conditions.add(String.format("%s.%s %s '%s'", tableName, column, operator, value));
                }
            }
        }
        
        // If no conditions found, try LLM
        if (conditions.isEmpty()) {
            return extractWhereClauseWithLLM(prompt, tables, schemaMap);
        }
        
        return String.join(" AND ", conditions);
    }

    private String findTableForColumn(String column, List<String> tables, Map<String, TableSchema> schemaMap) {
        for (String tableName : tables) {
            TableSchema schema = schemaMap.get(tableName.toLowerCase());
            if (schema != null) {
                for (var col : schema.getColumns()) {
                    if (col.getColumnName().equalsIgnoreCase(column)) {
                        return tableName;
                    }
                }
            }
        }
        return tables.isEmpty() ? null : tables.get(0);
    }

    private String extractWhereClauseWithLLM(String prompt, List<String> tables, Map<String, TableSchema> schemaMap) {
        StringBuilder schemaInfo = new StringBuilder();
        for (String table : tables) {
            TableSchema schema = schemaMap.get(table.toLowerCase());
            if (schema != null) {
                schemaInfo.append("Table: ").append(table).append("\n");
                schemaInfo.append("Columns: ");
                schemaInfo.append(schema.getColumns().stream()
                    .map(c -> c.getColumnName() + "(" + c.getDataType() + ")")
                    .collect(Collectors.joining(", ")));
                schemaInfo.append("\n");
            }
        }
        
        String llmPrompt = String.format(
            "Given the schema:\n%s\n\nUser query: %s\n\n" +
            "Generate a SQL WHERE clause (without the WHERE keyword) based on the query. " +
            "Return only the WHERE conditions, nothing else.",
            schemaInfo.toString(), prompt
        );
        
        try {
            return llmService.generateResponse(llmPrompt);
        } catch (Exception e) {
            log.error("Error extracting WHERE clause with LLM", e);
            return "";
        }
    }

    private String extractOrderBy(String prompt) {
        Pattern pattern = Pattern.compile("order\\s+by\\s+(\\w+)(?:\\s+(asc|desc))?", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(prompt);
        if (matcher.find()) {
            String column = matcher.group(1);
            String direction = matcher.group(2);
            return column + (direction != null ? " " + direction.toUpperCase() : "");
        }
        return null;
    }

    private Integer extractLimit(String prompt) {
        Pattern pattern = Pattern.compile("(?:limit|top|first)\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(prompt);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return null;
    }

    private String generateQueryWithLLM(String prompt, List<String> tables, Map<String, TableSchema> schemaMap) {
        String schemaDescription = schemaDiscoveryService.getSchemaDescription();
        String llmPrompt = String.format(
            "Given the following database schema:\n\n%s\n\n" +
            "User query: %s\n\n" +
            "Generate a valid SQL query. Return only the SQL query, nothing else.",
            schemaDescription, prompt
        );
        
        try {
            return llmService.generateResponse(llmPrompt);
        } catch (Exception e) {
            log.error("Error generating query with LLM", e);
            return "SELECT * FROM " + (tables.isEmpty() ? "unknown_table" : tables.get(0));
        }
    }
}

