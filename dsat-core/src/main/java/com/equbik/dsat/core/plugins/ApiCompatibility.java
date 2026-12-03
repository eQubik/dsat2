package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class ApiCompatibility {

    /*
     * ApiCompatibility class decides whether a plug-in built against one dsat-api version runs on another.
     * While the API is 0.x a minor version may break it, so the major and the minor version must be the same
     * (0.2.0 runs 0.2.*); from 1.0 on the major version is enough
     */

    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.\\d+)?(?:[-.+].*)?");

    private ApiCompatibility() {
    }

    public static boolean isCompatible(String declared, String current) {
        int[] plugin = parse(declared);
        int[] host = parse(current);
        if (plugin[0] != host[0]) {
            return false;
        }
        return host[0] >= 1 || plugin[1] == host[1];
    }

    /**
     * What the host accepts, for messages: {@code 0.2.x} or {@code 1.x}.
     **/
    public static String accepted(String current) {
        int[] host = parse(current);
        return host[0] >= 1 ? host[0] + ".x" : host[0] + "." + host[1] + ".x";
    }

    private static int[] parse(String version) {
        Matcher matcher = version == null ? null : VERSION.matcher(version.trim());
        if (matcher == null || !matcher.matches()) {
            throw new DsatException("'" + version + "' is not a dsat-api version (expected e.g. 0.2.0)");
        }
        return new int[]{Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2))};
    }

}
