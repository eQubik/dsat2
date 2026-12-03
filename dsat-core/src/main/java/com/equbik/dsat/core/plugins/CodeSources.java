package com.equbik.dsat.core.plugins;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.Optional;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class CodeSources {

    /*
     * CodeSources class finds the jar (or class directory) a class came from, so that errors and the start-up
     * listing name files and not only classes
     */

    private CodeSources() {
    }

    public static Optional<Path> of(Class<?> type) {
        try {
            CodeSource source = type.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) {
                return Optional.empty();
            }
            return Optional.of(Path.of(source.getLocation().toURI()).toAbsolutePath().normalize());
        } catch (URISyntaxException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * The file name of a jar, the whole path of a class directory.
     **/
    public static String name(Path source) {
        return Files.isDirectory(source) ? source.toString() : source.getFileName().toString();
    }

    /**
     * {@code com.acme.VerifyText (my-actions.jar)}, or only the class name when its source is unknown.
     **/
    public static String describe(Class<?> type) {
        return of(type).map(source -> type.getName() + " (" + name(source) + ")").orElse(type.getName());
    }

}
