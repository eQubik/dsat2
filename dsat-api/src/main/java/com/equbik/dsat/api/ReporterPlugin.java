package com.equbik.dsat.api;

/**
 * Creates the listener of one report type.
 **/
public interface ReporterPlugin {

    /**
     * "json", "allure". Unique among the reporters.
     **/
    String type();

    /**
     * Called once when the run is built, so a bad config fails before anything runs. Output belongs to the
     * listener's events, not to this call.
     **/
    RunListener create(ReportConfig config);

}
