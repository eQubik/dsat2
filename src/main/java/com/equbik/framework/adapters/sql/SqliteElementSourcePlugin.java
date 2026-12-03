package com.equbik.framework.adapters.sql;

import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ElementSourcePlugin;
import com.equbik.dsat.api.SourceConfig;
import com.equbik.framework.adapters.exceptions.AdapterConfigException;

import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class SqliteElementSourcePlugin implements ElementSourcePlugin {

    /*
     * SqliteElementSourcePlugin class is the element source plug-in of the "db" type. Table name defaults to
     * auto_elements
     */

    private static final Logger logger = Logger.getLogger(SqliteElementSourcePlugin.class.getName());

    @Override
    public String type() {
        return "db";
    }

    @Override
    public ElementSource open(SourceConfig config) {
        SqliteSourceConfig settings = config.as(SqliteSourceConfig.class);
        if (settings.getAdapterPath() == null) {
            logger.warning("Adapter field value can't be a null value. Execution is being skipped.");
            throw new AdapterConfigException("Adapter field value can't be a null value");
        }
        String table = settings.getTable() == null ? "auto_elements" : settings.getTable();
        logger.info("adapter table name is :" + table);
        return new SqliteElementSource("jdbc:sqlite:" + settings.getAdapterPath(), table);
    }

}
