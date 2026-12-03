package com.equbik.framework.adapters.sql;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@JsonIgnoreProperties({"adapter"})
public class SqliteSourceConfig {

    @JsonProperty("adapter_path")
    private String adapterPath;
    private String table;

}
