package com.hackathon.mcpserver.service;

import com.hackathon.mcpserver.model.ColumnInfo;
import com.hackathon.mcpserver.model.ForeignKey;
import com.hackathon.mcpserver.model.TableSchema;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SchemaDiscoveryService {

    private final JdbcTemplate jdbcTemplate;

    public List<TableSchema> discoverAllSchemas() {
        List<String> tableNames = getTableNames();
        List<TableSchema> schemas = new ArrayList<>();

        for (String tableName : tableNames) {
            TableSchema schema = discoverTableSchema(tableName);
            schemas.add(schema);
        }

        return schemas;
    }

    public TableSchema discoverTableSchema(String tableName) {
        List<ColumnInfo> columns = getColumns(tableName);
        List<ForeignKey> foreignKeys = getForeignKeys(tableName);
        List<String> primaryKeys = getPrimaryKeys(tableName);

        return new TableSchema(tableName, columns, foreignKeys, primaryKeys);
    }

    public String getSchemaDescription() {
        List<TableSchema> schemas = discoverAllSchemas();
        StringBuilder description = new StringBuilder();

        for (TableSchema schema : schemas) {
            description.append("Table: ").append(schema.getTableName()).append("\n");
            description.append("Columns:\n");
            for (ColumnInfo column : schema.getColumns()) {
                description.append("  - ").append(column.getColumnName())
                    .append(" (").append(column.getDataType()).append(")");
                if (column.isPrimaryKey()) {
                    description.append(" [PRIMARY KEY]");
                }
                if (!column.isNullable()) {
                    description.append(" [NOT NULL]");
                }
                description.append("\n");
            }

            if (!schema.getForeignKeys().isEmpty()) {
                description.append("Foreign Keys:\n");
                for (ForeignKey fk : schema.getForeignKeys()) {
                    description.append("  - ").append(fk.getColumnName())
                        .append(" -> ").append(fk.getReferencedTableName())
                        .append(".").append(fk.getReferencedColumnName()).append("\n");
                }
            }
            description.append("\n");
        }

        return description.toString();
    }

    private List<String> getTableNames() {
        String sql = "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE'";
        return jdbcTemplate.queryForList(sql, String.class);
    }

    private List<ColumnInfo> getColumns(String tableName) {
        String sql = "SELECT COLUMN_NAME, DATA_TYPE, IS_NULLABLE, COLUMN_KEY, COLUMN_DEFAULT " +
                    "FROM INFORMATION_SCHEMA.COLUMNS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? " +
                    "ORDER BY ORDINAL_POSITION";
        
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            ColumnInfo column = new ColumnInfo();
            column.setColumnName(rs.getString("COLUMN_NAME"));
            column.setDataType(rs.getString("DATA_TYPE"));
            column.setNullable("YES".equals(rs.getString("IS_NULLABLE")));
            column.setPrimaryKey("PRI".equals(rs.getString("COLUMN_KEY")));
            column.setDefaultValue(rs.getString("COLUMN_DEFAULT"));
            return column;
        }, tableName);
    }

    private List<ForeignKey> getForeignKeys(String tableName) {
        String sql = "SELECT " +
                    "k.CONSTRAINT_NAME, " +
                    "k.COLUMN_NAME, " +
                    "k.REFERENCED_TABLE_NAME, " +
                    "k.REFERENCED_COLUMN_NAME " +
                    "FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE k " +
                    "WHERE k.TABLE_SCHEMA = DATABASE() " +
                    "AND k.TABLE_NAME = ? " +
                    "AND k.REFERENCED_TABLE_NAME IS NOT NULL";
        
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            ForeignKey fk = new ForeignKey();
            fk.setConstraintName(rs.getString("CONSTRAINT_NAME"));
            fk.setColumnName(rs.getString("COLUMN_NAME"));
            fk.setReferencedTableName(rs.getString("REFERENCED_TABLE_NAME"));
            fk.setReferencedColumnName(rs.getString("REFERENCED_COLUMN_NAME"));
            return fk;
        }, tableName);
    }

    private List<String> getPrimaryKeys(String tableName) {
        String sql = "SELECT COLUMN_NAME " +
                    "FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE " +
                    "WHERE TABLE_SCHEMA = DATABASE() " +
                    "AND TABLE_NAME = ? " +
                    "AND CONSTRAINT_NAME = 'PRIMARY'";
        
        return jdbcTemplate.queryForList(sql, String.class, tableName);
    }

    public Map<String, TableSchema> getSchemaMap() {
        List<TableSchema> schemas = discoverAllSchemas();
        Map<String, TableSchema> schemaMap = new HashMap<>();
        for (TableSchema schema : schemas) {
            schemaMap.put(schema.getTableName().toLowerCase(), schema);
        }
        return schemaMap;
    }
}

