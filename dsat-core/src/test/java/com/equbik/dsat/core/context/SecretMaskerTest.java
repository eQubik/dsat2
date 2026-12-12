package com.equbik.dsat.core.context;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretMaskerTest {

    private final SecretMasker masker = new SecretMasker();

    @Test
    void theEncodedFormsOfASecretAreMaskedToo() {
        String secret = "p@ss w/rd\"1";
        masker.register(secret);

        String base64 = java.util.Base64.getEncoder().encodeToString(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String urlSafe = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String hex = java.util.HexFormat.of().formatHex(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(masker.mask("v=" + base64 + "&").startsWith("v=****"), masker.mask("v=" + base64));
        assertEquals("v=****&", masker.mask("v=" + urlSafe + "&"));
        assertEquals("v=****", masker.mask("v=" + hex));
        assertEquals("v=****", masker.mask("v=" + java.net.URLEncoder.encode(secret, java.nio.charset.StandardCharsets.UTF_8)));
        assertEquals("v=****", masker.mask("v=p%40ss%20w%2Frd%221"));
        assertEquals("{\"v\":\"****\"}", masker.mask("{\"v\":\"p@ss w/rd\\\"1\"}"));
    }

    @Test
    void aSecretInsideBasicAuthIsMaskedWhateverComesBeforeIt() {
        masker.register("hunter2-secret");

        for (String user : new String[]{"a", "ab", "abc", "admin"}) {
            String header = "Basic " + java.util.Base64.getEncoder()
                    .encodeToString((user + ":hunter2-secret").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String masked = masker.mask(header);
            assertTrue(masked.contains(SecretMasker.MASK), user + ": " + masked);
            // what is left is the user and the edges of the secret's groups, never a run of the secret's Base64
            assertTrue(masked.length() < header.length(), masked);
        }
    }

    @Test
    void aTrailingNewlineAndEachLineOfAMultiLineSecretAreMaskedToo() {
        masker.register("line-one\nline-two\n");

        assertEquals("a=**** b=****", masker.mask("a=line-one b=line-two"));
        assertEquals("****", masker.mask("line-one\nline-two"));
    }

    @Test
    void registeredValuesAreReplacedEverywhereInTheText() {
        masker.register("topsecret");

        assertEquals("a=**** b=****", masker.mask("a=topsecret b=topsecret"));
    }

    @Test
    void aLongerSecretContainingAShorterOneIsMaskedAsAWhole() {
        masker.register("pass1");
        masker.register("pass1-and-more");

        assertEquals("x=****", masker.mask("x=pass1-and-more"));
    }

    @Test
    void shortAndEmptyValuesAreNotRegistered() {
        masker.register("abc");
        masker.register("");
        masker.register(null);

        assertEquals("abc", masker.mask("abc"));
    }

    @Test
    void aNullTextStaysNull() {
        masker.register("topsecret");

        assertNull(masker.mask(null));
    }

    @Test
    void aContextWithoutAMaskerMasksNothing() {
        assertEquals("topsecret", SecretMasker.of(new DefaultScenarioContext(new DefaultSuiteContext()))
                .mask("topsecret"));
        assertEquals("topsecret", SecretMasker.of(null).mask("topsecret"));
    }

    @Test
    void theMaskerOfTheRunIsFoundThroughTheSuiteContext() {
        DefaultSuiteContext suite = new DefaultSuiteContext();
        suite.put(SecretMasker.KEY, masker);
        masker.register("topsecret");

        assertEquals("****", SecretMasker.of(new DefaultScenarioContext(suite)).mask("topsecret"));
    }

}
