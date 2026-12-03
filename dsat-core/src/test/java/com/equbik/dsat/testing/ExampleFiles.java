package com.equbik.dsat.testing;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Locates the committed example (env + scenarios + elements) that the characterisation tests run against.
 * Other modules read it from the test-jar of dsat-core, so a file inside a jar is copied to a temp directory.
 **/
public final class ExampleFiles {

    private ExampleFiles() {
    }

    public static Path path(String fileName) {
        URL url = ExampleFiles.class.getResource("/example/" + fileName);
        try {
            if ("file".equals(url.getProtocol())) {
                return Path.of(url.toURI());
            }
            Path copy = Files.createTempDirectory("dsat-example").resolve(fileName);
            try (InputStream in = url.openStream()) {
                Files.copy(in, copy);
            }
            copy.toFile().deleteOnExit();
            return copy;
        } catch (URISyntaxException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String read(String fileName) {
        try {
            return Files.readString(path(fileName));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

}
