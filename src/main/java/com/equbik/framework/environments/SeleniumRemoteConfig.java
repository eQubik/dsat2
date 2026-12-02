package com.equbik.framework.environments;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
@JsonIgnoreProperties({"type", "remote"})
public class SeleniumRemoteConfig implements SeleniumConfig {

    @JsonProperty("resource_url")
    private String resourceUrl;
    private String wait;
    @JsonProperty("host_name")
    private String hostName;
    @JsonProperty("host_port")
    private String hostPort;
    private List<String> args;
    @JsonProperty("quit_driver")
    private boolean quitDriver;
    private Highlight highlight;
    private Sleep sleep;

}
