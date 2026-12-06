package com.equbik.dsat.api;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The text form of {@link Element#getAttributes()} in tabular element sources (CSV, SQLite):
 * {@code key=value;key2=value2}.
 */
public final class AttributesFormat {

    private AttributesFormat() {
    }

    /**
     * The key is trimmed, the value is kept as written and may contain '=' but not ';'. Empty pairs are ignored.
     *
     * @throws IllegalArgumentException for a pair without a key or a repeated key
     */
    public static Map<String, String> parse(String text) {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (text == null) {
            return attributes;
        }
        for (String pair : text.split(";")) {
            if (pair.isBlank()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String key = separator < 0 ? "" : pair.substring(0, separator).trim();
            if (key.isEmpty()) {
                throw new IllegalArgumentException("'" + pair + "' is not key=value");
            }
            if (attributes.put(key, pair.substring(separator + 1)) != null) {
                throw new IllegalArgumentException("attribute '" + key + "' is given twice");
            }
        }
        return attributes;
    }

}
