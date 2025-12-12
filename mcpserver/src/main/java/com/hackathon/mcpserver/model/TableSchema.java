package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TableSchema {
    private String tableName;
    private List<ColumnInfo> columns;
    private List<ForeignKey> foreignKeys;
    private List<String> primaryKeys;
}

