package com.equbik.framework.plugins;

import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.api.PluginRegistry;
import com.equbik.framework.adapters.sql.SqliteElementSourcePlugin;

/**
 * The SQLite element source (see {@link SeleniumPlugin}); it becomes a plug-in module in step 8.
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
