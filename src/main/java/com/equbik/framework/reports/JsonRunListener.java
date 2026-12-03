package com.equbik.framework.reports;

import com.equbik.dsat.api.RunListener;
import com.equbik.framework.models.output_models.SuiteResult;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class JsonRunListener implements RunListener {

    /*
     * JsonRunListener class writes the suite result as JSON when the suite is finished. A file that can't be
     * written is logged, as before, and does not fail the run
     */

    private static final Logger logger = Logger.getLogger(JsonRunListener.class.getName());
    private final File directory;

    public JsonRunListener(String directory) {
        this.directory = new File(directory);
    }

    @Override
    public void suiteFinished(SuiteResult result) {
        try {
            if (!directory.exists()) {
                boolean isMkdir = directory.mkdirs();
                logger.info("Creating directory: " + isMkdir);
            }
            File file = new File(directory, result.getSuiteName() + ".json");
            new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(file, result);
        } catch (IOException e) {
            logger.warning("Error creating suite result: " + e.getMessage());
        }
    }

}
