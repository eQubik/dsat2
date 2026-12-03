package com.equbik.framework.reports;

import com.equbik.dsat.api.ReportConfig;
import com.equbik.dsat.api.ReporterPlugin;
import com.equbik.dsat.api.RunListener;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class JsonReporterPlugin implements ReporterPlugin {

    /*
     * JsonReporterPlugin class is the reporter of the "json" type: the suite result as results/<suite>.json.
     * It is part of core and is what runs when the environment has no "reports" section
     */

    @Override
    public String type() {
        return "json";
    }

    @Override
    public RunListener create(ReportConfig config) {
        JsonReportConfig settings = config.as(JsonReportConfig.class);
        return new JsonRunListener(settings.getOutput() == null ? "results" : settings.getOutput());
    }

}
