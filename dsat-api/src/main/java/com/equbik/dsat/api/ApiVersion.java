package com.equbik.dsat.api;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The version of this dsat-api. A plug-in jar for the {@code plugins/} folder declares the version it was built
 * against in its manifest under {@link #MANIFEST_ATTRIBUTE}; core compares it with {@link #CURRENT} at start-up.
 **/
public final class ApiVersion {

    /**
     * Manifest attribute of a plug-in jar, e.g. {@code DSAT-API-Version: 0.2.0}.
     **/
    public static final String MANIFEST_ATTRIBUTE = "DSAT-API-Version";

    /**
     * Written into dsat-api.properties by Maven resource filtering.
     **/
    public static final String CURRENT = load();

    private ApiVersion() {
    }

    private static String load() {
        try (InputStream in = ApiVersion.class.getResourceAsStream("dsat-api.properties")) {
            if (in == null) {
                throw new IllegalStateException("dsat-api.properties is missing from dsat-api");
            }
            Properties properties = new Properties();
            properties.load(in);
            return properties.getProperty("version");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

}
