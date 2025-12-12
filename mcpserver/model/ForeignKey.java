package com.hackathon.mcpserver.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ForeignKey {
    private String constraintName;
    private String columnName;
    private String referencedTableName;
    private String referencedColumnName;
}

