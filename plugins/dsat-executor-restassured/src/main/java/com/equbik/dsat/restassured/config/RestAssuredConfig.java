package com.equbik.dsat.restassured.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@JsonIgnoreProperties({"type"})
public class RestAssuredConfig {

    @JsonProperty("resource_url")
    private String resourceUrl;
    @JsonProperty("base_url")
    private String baseUrl;
    @JsonProperty("socket_timeout")
    private Long socketTimeout;
    @JsonProperty("connection_timeout")
    private Long connectionTimeout;

}
