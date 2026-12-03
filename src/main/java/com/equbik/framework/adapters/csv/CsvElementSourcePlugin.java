package com.equbik.framework.adapters.csv;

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

public class CsvElementSourcePlugin implements ElementSourcePlugin {

    /*
     * CsvElementSourcePlugin class is the element source plug-in of the "csv" type. It is part of core
     */

    private static final Logger logger = Logger.getLogger(CsvElementSourcePlugin.class.getName());

    @Override
    public String type() {
        return "csv";
    }

    @Override
    public ElementSource open(SourceConfig config) {
        CsvSourceConfig settings = config.as(CsvSourceConfig.class);
        if (settings.getAdapterPath() == null) {
            logger.warning("Adapter field value can't be a null value. Execution is being skipped.");
            throw new AdapterConfigException("Adapter field value can't be a null value");
        }
        return new CsvElementSource(settings.getAdapterPath());
    }

}
