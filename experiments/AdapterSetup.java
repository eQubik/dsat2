package com.equbik.experiments;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AdapterSetup {

    private final String adapter;
    @JsonProperty("adapter_path")
    private final String adapterPath;
    private final String table;

    public AdapterSetup(String adapter, String adapterPath, String table) {
        this.adapter = adapter;
        this.adapterPath = adapterPath;
        this.table = table;
    }

    public String getAdapter() {
        return adapter;
    }

    public String getAdapterPath() {
        return adapterPath;
    }

    public String getTable() {
        return table;
    }

}