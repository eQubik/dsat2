package com.equbik.framework.environments;

import com.equbik.experiments.Config;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;

@AllArgsConstructor
@Data
public class RestAssuredConfig implements Config {

    @JsonProperty("resource_url")
    private String resourceUrl;
    @JsonProperty("base_url")
    private String baseUrl;
    @JsonProperty("socket_timeout")
    private Long socketTimeout;
    @JsonProperty("connection_timeout")
    private Long connectionTimeout;

}
