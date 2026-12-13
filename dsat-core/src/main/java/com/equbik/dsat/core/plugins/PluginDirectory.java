package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ApiVersion;
import com.equbik.dsat.api.DsatPlugin;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class PluginDirectory implements AutoCloseable {

    /*
     * PluginDirectory class is the plug-in loader of the plugins/ folder (decision 9.1, priority 3). Every *.jar in
     * the folder is checked first, without loading a class: it must declare the dsat-api version it was built
     * against in its manifest (DSAT-API-Version), that version must be compatible with the one running, and it must
     * list DsatPlugin and/or Action services. Then ONE URLClassLoader over all the jars is created. It is
     * parent-first, so the API and the technology classes (Selenium, ...) always come from the bundle.
     * A problem with a jar is a DsatException naming it; a service class declared by two jars (or by a jar and the
     * bundle) is an IllegalStateException naming both files, as every other duplicate
     */

    private static final List<Class<?>> SERVICES = List.of(DsatPlugin.class, Action.class);

    public record Jar(Path file, String apiVersion, Map<String, List<String>> services) {

        public String name() {
            return file.getFileName().toString();
        }

    }

    private final Path directory;
    private final List<Jar> jars;
    private final URLClassLoader classLoader;

    private PluginDirectory(Path directory, List<Jar> jars, URLClassLoader classLoader) {
        this.directory = directory;
        this.jars = jars;
        this.classLoader = classLoader;
    }

    public static PluginDirectory open(Path directory, ClassLoader parent) {
        return open(directory, parent, ApiVersion.CURRENT);
    }

    public static PluginDirectory open(Path directory, ClassLoader parent, String apiVersion) {
        if (!Files.isDirectory(directory)) {
            throw new DsatException("The plug-in directory '" + directory
                    + "' does not exist or is not a directory");
        }
        List<Jar> jars = new ArrayList<>();
        for (Path file : listJars(directory)) {
            jars.add(read(file, apiVersion));
        }
        checkDuplicates(jars, parent);
        URL[] urls = new URL[jars.size()];
        for (int i = 0; i < urls.length; i++) {
            try {
                urls[i] = jars.get(i).file().toUri().toURL();
            } catch (MalformedURLException e) {
                throw new DsatException("Plug-in jar '" + jars.get(i).file() + "' has no usable URL: " + e, e);
            }
        }
        return new PluginDirectory(directory, List.copyOf(jars), new URLClassLoader(urls, parent));
    }

    /**
     * The one shared parent-first loader of all the jars, to be handed to {@code ServiceLoader.load(..., loader)}.
     **/
    public ClassLoader classLoader() {
        return classLoader;
    }

    public Path directory() {
        return directory;
    }

    public List<Jar> jars() {
        return jars;
    }

    /**
     * Releases the jar files (they stay locked on Windows until the loader is closed).
     **/
    @Override
    public void close() {
        try {
            classLoader.close();
        } catch (IOException e) {
            throw new DsatException("Can't close the plug-in loader of '" + directory + "': " + e, e);
        }
    }

    /**
     * Checks one jar alone (manifest, API version, service files) without loading a class.
     **/
    public static Jar inspect(Path file, String apiVersion) {
        return read(file, apiVersion);
    }

    static List<Path> listJars(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new DsatException("Can't read the plug-in directory '" + directory + "': " + e.getMessage(), e);
        }
    }

    private static Jar read(Path file, String current) {
        String name = file.getFileName().toString();
        try (JarFile jar = new JarFile(file.toFile())) {
            Manifest manifest = jar.getManifest();
            Attributes attributes = manifest == null ? null : manifest.getMainAttributes();
            String declared = attributes == null ? null : attributes.getValue(ApiVersion.MANIFEST_ATTRIBUTE);
            if (declared == null || declared.isBlank()) {
                throw new DsatException("Plug-in jar '" + name + "' is not a DSAT plug-in: its manifest has no "
                        + ApiVersion.MANIFEST_ATTRIBUTE + " attribute");
            }
            Map<String, List<String>> services = new LinkedHashMap<>();
            for (Class<?> service : SERVICES) {
                List<String> classes = readService(jar, service);
                if (!classes.isEmpty()) {
                    services.put(service.getName(), classes);
                }
            }
            if (services.isEmpty()) {
                throw new DsatException("Plug-in jar '" + name + "' is not a DSAT plug-in: it has no "
                        + "META-INF/services/" + DsatPlugin.class.getName() + " or META-INF/services/"
                        + Action.class.getName() + " entry");
            }
            declared = declared.trim();
            boolean compatible;
            try {
                compatible = ApiCompatibility.isCompatible(declared, current);
            } catch (DsatException e) {
                throw new DsatException("Plug-in jar '" + name + "' declares an invalid "
                        + ApiVersion.MANIFEST_ATTRIBUTE + ": " + e.getMessage(), e);
            }
            if (!compatible) {
                throw new DsatException("Plug-in jar '" + name + "' was built against dsat-api " + declared
                        + ", but this DSAT runs dsat-api " + current + " (accepts "
                        + ApiCompatibility.accepted(current) + "). Rebuild the plug-in or use a matching DSAT");
            }
            return new Jar(file.toAbsolutePath().normalize(), declared, services);
        } catch (IOException e) {
            throw new DsatException("Plug-in jar '" + name + "' can't be read: " + e, e);
        }
    }

    private static List<String> readService(JarFile jar, Class<?> service) throws IOException {
        var entry = jar.getEntry("META-INF/services/" + service.getName());
        if (entry == null) {
            return List.of();
        }
        String content = new String(jar.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
        return content.lines()
                .map(line -> line.contains("#") ? line.substring(0, line.indexOf('#')) : line)
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .toList();
    }

    private static void checkDuplicates(List<Jar> jars, ClassLoader parent) {
        Map<String, Jar> declaredBy = new LinkedHashMap<>();
        for (Jar jar : jars) {
            for (Map.Entry<String, List<String>> service : jar.services().entrySet()) {
                for (String type : service.getValue()) {
                    Jar other = declaredBy.putIfAbsent(service.getKey() + "/" + type, jar);
                    if (other != null && other != jar) {
                        throw new IllegalStateException("duplicate " + shortName(service.getKey()) + " " + type
                                + ": " + other.name() + " and " + jar.name());
                    }
                }
            }
        }
        for (Class<?> service : SERVICES) {
            Map<String, Class<?>> provided = providedBy(service, parent);
            for (Jar jar : jars) {
                for (String type : jar.services().getOrDefault(service.getName(), List.of())) {
                    Class<?> existing = provided.get(type);
                    if (existing != null) {
                        throw new IllegalStateException("duplicate " + shortName(service.getName()) + " " + type
                                + ": " + jar.name() + " and " + CodeSources.describe(existing));
                    }
                }
            }
        }
    }

    private static Map<String, Class<?>> providedBy(Class<?> service, ClassLoader parent) {
        Map<String, Class<?>> provided = new LinkedHashMap<>();
        try {
            ServiceLoader.load(service, parent).stream().forEach(p -> provided.put(p.type().getName(), p.type()));
        } catch (ServiceConfigurationError e) {
            throw new DsatException("Can't list the " + shortName(service.getName()) + " services of the bundle: "
                    + e.getMessage(), e);
        }
        return provided;
    }

    private static String shortName(String service) {
        return service.substring(service.lastIndexOf('.') + 1);
    }

}
