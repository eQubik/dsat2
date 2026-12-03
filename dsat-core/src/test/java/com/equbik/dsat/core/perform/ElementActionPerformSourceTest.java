package com.equbik.dsat.core.perform;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;

class ElementActionPerformSourceTest {

    @Test
    void elementActionPerformHasNoReflectiveLookupOrInstanceofChecks() throws IOException {
        String source = Files.readString(Path.of("src/main/java/com/equbik/dsat/core/perform/ElementActionPerform.java"));

        assertFalse(source.contains("Class.forName"));
        assertFalse(source.contains("instanceof"));
    }

}
