package com.equbik.experiments;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class Environment {

    private List<Config> configs;
    private Adapter adapter;

    public void addConfigs(List<Config> configs) {
        this.configs.addAll(configs);
    }

    public static class Adapter {
        private String adapter;
        @JsonProperty("adapter_path")
        private String adapterPath;
        private String table;
    }

}
