package com.equbik.dsat.core.reports;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@JsonIgnoreProperties({"type"})
public class JsonReportConfig {

    // Directory of the report file, relative to the working directory
    private String output = "results";

}
