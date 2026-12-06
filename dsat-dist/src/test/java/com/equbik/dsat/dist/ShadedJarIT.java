package com.equbik.dsat.dist;

import com.equbik.dsat.api.DsatPlugin;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the shaded jar that the package phase built (runs in the integration-test phase, `mvn verify`): every
 * META-INF/services file of every plug-in is merged, nothing is signed, and the jar finds its plug-ins on its own.
 **/
class ShadedJarIT {

    private static final String SERVICE_FILE = "META-INF/services/" + DsatPlugin.class.getName();

    private static Path jar() {
        String path = System.getProperty("shaded.jar");
        assertNotNull(path, "system property shaded.jar is set by the failsafe configuration");
        return Path.of(path);
    }

    @Test
    void theDsatPluginServiceFileListsEveryPlugInOfTheBundle() throws IOException {
        try (JarFile jar = new JarFile(jar().toFile())) {
            var entry = jar.getEntry(SERVICE_FILE);
            assertNotNull(entry, SERVICE_FILE + " is missing");
            String content = new String(jar.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);

            assertEquals(new TreeSet<>(List.of("com.equbik.dsat.selenium.SeleniumPlugin",
                            "com.equbik.dsat.restassured.RestAssuredPlugin",
                            "com.equbik.dsat.sqlite.SqlitePlugin")),
                    content.lines().map(String::trim).filter(line -> !line.isEmpty())
                            .collect(Collectors.toCollection(TreeSet::new)),
                    content);
        }
    }

    @Test
    void theSqliteDriverIsInTheBundleAndItsServiceFileIsKept() throws IOException {
        try (JarFile jar = new JarFile(jar().toFile())) {
            var entry = jar.getEntry("META-INF/services/java.sql.Driver");
            assertNotNull(entry, "META-INF/services/java.sql.Driver is missing");
            String content = new String(jar.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);

            assertTrue(content.contains("org.sqlite.JDBC"), content);
            assertNotNull(jar.getEntry("com/equbik/dsat/sqlite/SqliteElementSourcePlugin.class"));
        }
    }

    @Test
    void theJarFindsItsPlugInsThroughServiceLoaderOnItsOwn() throws Exception {
        URL[] urls = {jar().toUri().toURL()};
        try (URLClassLoader loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
            // the service type comes from the jar too, so nothing of the test classpath leaks in
            Class<?> service = loader.loadClass(DsatPlugin.class.getName());
            var id = service.getMethod("id");
            List<String> ids = new java.util.ArrayList<>();
            for (Object plugin : ServiceLoader.load(service, loader)) {
                ids.add((String) id.invoke(plugin));
            }
            java.util.Collections.sort(ids);

            assertEquals(List.of("restassured", "selenium", "sqlite"), ids);
        }
    }

    @Test
    void theManifestNamesTheLauncherAndKeepsMultiReleaseEntries() throws IOException {
        try (JarFile jar = new JarFile(jar().toFile())) {
            var attributes = jar.getManifest().getMainAttributes();

            assertEquals("com.equbik.dsat.cli.Launcher", attributes.getValue("Main-Class"));
            assertEquals("true", attributes.getValue("Multi-Release"));
            assertNotNull(attributes.getValue("Implementation-Version"));
        }
    }

    @Test
    void noSignatureFilesSurvive() throws IOException {
        try (JarFile jar = new JarFile(jar().toFile())) {
            List<String> signatures = jar.stream().map(e -> e.getName())
                    .filter(name -> name.matches("META-INF/[^/]+\\.(SF|DSA|RSA)"))
                    .toList();

            assertTrue(signatures.isEmpty(), signatures.toString());
        }
    }

}
