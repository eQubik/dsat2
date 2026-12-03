package com.equbik.dsat.core.adapters.csv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@JsonIgnoreProperties({"adapter"})
public class CsvSourceConfig {

    @JsonProperty("adapter_path")
    private String adapterPath;

}
