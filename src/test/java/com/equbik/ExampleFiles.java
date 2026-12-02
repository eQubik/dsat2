package com.equbik;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

/**
 * Locates the committed example (env + scenarios + elements) that the characterisation tests run against.
 **/
public final class ExampleFiles {

    private ExampleFiles() {
    }

    public static Path path(String fileName) {
        try {
            return Path.of(ExampleFiles.class.getResource("/example/" + fileName).toURI());
        } catch (URISyntaxException e) {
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
