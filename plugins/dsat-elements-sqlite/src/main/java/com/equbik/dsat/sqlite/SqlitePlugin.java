package com.equbik.dsat.sqlite;

import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.dsat.sqlite.SqliteElementSourcePlugin;

/**
 * The SQLite element source plug-in.
 **/
public class SqlitePlugin implements DsatPlugin {

    @Override
    public String id() {
        return "sqlite";
    }

    @Override
    public void register(PluginRegistry registry) {
        registry.elementSource(new SqliteElementSourcePlugin());
    }

}
