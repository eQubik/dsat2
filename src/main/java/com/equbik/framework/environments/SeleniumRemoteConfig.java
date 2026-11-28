package com.equbik.framework.environments;

import com.equbik.experiments.Config;
import com.equbik.experiments.Highlight;
import com.equbik.experiments.Sleep;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@AllArgsConstructor
@Data
public class SeleniumRemoteConfig implements Config {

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
