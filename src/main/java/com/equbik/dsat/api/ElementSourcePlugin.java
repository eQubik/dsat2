package com.equbik.dsat.api;

/**
 * Opens element sources of one type.
 **/
public interface ElementSourcePlugin {

    /**
     * "csv", "db".
     **/
    String type();

    ElementSource open(SourceConfig config);

}
