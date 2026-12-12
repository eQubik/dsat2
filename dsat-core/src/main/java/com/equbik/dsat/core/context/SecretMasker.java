package com.equbik.dsat.core.context;

import com.equbik.dsat.api.ScenarioContext;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class SecretMasker {

    /*
     * SecretMasker class knows the values that came from ${env:NAME} placeholders during a run and replaces them with
     * a mask in a text. The run puts one into its suite context under KEY; Substitution registers the values, the
     * log lines and the reports ask it to mask. Besides the value, the forms it takes on its way are registered: the
     * trimmed value and each line of a multi-line one, the JSON-escaped, URL-encoded, hex and Base64 forms (standard
     * and URL-safe; in the three alignments a Base64 text of the value can have inside a longer encoded text, which
     * is what "user:secret" of Basic authentication is). Values shorter than MIN_LENGTH are not registered, and
     * Base64 and hex forms shorter than ENCODED_MIN_LENGTH are not: masking "1" would garble every text. What can't
     * be recognised: a part of the value, a hash or any other derivation of it
     */

    public static final String KEY = "dsat.secret-masker";
    public static final String MASK = "****";
    static final int MIN_LENGTH = 4;
    static final int ENCODED_MIN_LENGTH = 8;

    private final Set<String> secrets = ConcurrentHashMap.newKeySet();
    // Longest first, so a secret that contains another one is masked as a whole
    private volatile List<String> ordered = List.of();

    public synchronized void register(String value) {
        if (value == null) {
            return;
        }
        for (String form : sources(value)) {
            add(form, MIN_LENGTH);
            add(jsonEscaped(form), MIN_LENGTH);
            add(URLEncoder.encode(form, StandardCharsets.UTF_8), MIN_LENGTH);
            add(URLEncoder.encode(form, StandardCharsets.UTF_8).replace("+", "%20"), MIN_LENGTH);
            add(percentEncoded(form, true), MIN_LENGTH);
            add(percentEncoded(form, false), MIN_LENGTH);
            byte[] bytes = form.getBytes(StandardCharsets.UTF_8);
            add(HexFormat.of().formatHex(bytes), ENCODED_MIN_LENGTH);
            add(HexFormat.of().withUpperCase().formatHex(bytes), ENCODED_MIN_LENGTH);
            base64Forms(bytes).forEach(encoded -> add(encoded, ENCODED_MIN_LENGTH));
        }
        ordered = secrets.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }

    public boolean isEmpty() {
        return ordered.isEmpty();
    }

    public String mask(String text) {
        if (text == null) {
            return null;
        }
        String result = text;
        for (String secret : ordered) {
            result = result.replace(secret, MASK);
        }
        return result;
    }

    // The masker of the run the context belongs to; a context without one (a bare test) masks nothing
    public static SecretMasker of(ScenarioContext context) {
        if (context == null || context.suite() == null) {
            return new SecretMasker();
        }
        return context.suite().get(KEY, SecretMasker.class).orElseGet(SecretMasker::new);
    }

    private void add(String form, int minLength) {
        if (form != null && form.length() >= minLength) {
            secrets.add(form);
        }
    }

    // The value, the trimmed value (an environment variable often carries a trailing newline) and the lines
    private static Set<String> sources(String value) {
        Set<String> forms = new LinkedHashSet<>();
        forms.add(value);
        forms.add(value.strip());
        value.lines().map(String::strip).forEach(forms::add);
        return forms;
    }

    private static String jsonEscaped(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    // Every byte but a letter or a digit as %XX, as the strict encoders do
    private static String percentEncoded(String text, boolean upperCase) {
        StringBuilder result = new StringBuilder();
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xFF);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                result.append(c);
            } else {
                result.append(String.format(upperCase ? "%%%02X" : "%%%02x", b & 0xFF));
            }
        }
        return result.toString();
    }

    // The Base64 text of the bytes on their own, and the characters of it that stay the same whatever comes
    // before and after them inside a longer text
    private static List<String> base64Forms(byte[] bytes) {
        List<String> forms = new ArrayList<>();
        forms.add(Base64.getEncoder().encodeToString(bytes));
        forms.add(Base64.getUrlEncoder().encodeToString(bytes));
        forms.add(Base64.getEncoder().withoutPadding().encodeToString(bytes));
        forms.add(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
        for (Base64.Encoder encoder : List.of(Base64.getEncoder().withoutPadding(),
                Base64.getUrlEncoder().withoutPadding())) {
            for (int before = 0; before < 3; before++) {
                byte[] shifted = new byte[before + bytes.length];
                System.arraycopy(bytes, 0, shifted, before, bytes.length);
                String encoded = encoder.encodeToString(shifted);
                int from = (4 * before + 2) / 3;
                int to = 4 * (before + bytes.length) / 3;
                if (to > from) {
                    forms.add(encoded.substring(from, to));
                }
            }
        }
        return forms;
    }

}
