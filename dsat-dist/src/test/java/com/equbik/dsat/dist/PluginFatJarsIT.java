package com.equbik.dsat.dist;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The self-contained plug-in jars (classifier {@code plugin}) of the real plug-ins, dropped into the plugins/ folder of
 * a host that has no Selenium, RestAssured or SQLite: the host is only core + cli + api + Jackson + commons-csv
 * (copied to {@code target/lean-host}), started in a separate JVM.
 **/
class PluginFatJarsIT {

    private record Run(int exitCode, String out, String err) {
    }

    @TempDir
    Path dir;

    private HttpServer server;
    private final List<String> requests = new ArrayList<>();
    private Path plugins;
    private Path report;
    private Path env;
    private Path scenario;

    @BeforeEach
    void files() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            byte[] response = "{\"id\":42}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        plugins = Files.createDirectories(dir.resolve("plugins"));
        report = Files.createDirectories(dir.resolve("report"));
        env = Files.writeString(dir.resolve("env.json"),
                "{\"executor\": {\"api\": {\"type\": \"restassured\", \"base_url\": \"http://127.0.0.1:"
                        + server.getAddress().getPort() + "\"}}, "
                        + "\"reports\": [{\"type\": \"json\", \"output\": \"" + report.toString().replace('\\', '/')
                        + "\"}]}");
        scenario = Files.writeString(dir.resolve("scenario.json"),
                "{\"name\": \"fat_jar_scenario\", \"executor\": {\"name\": \"api\"}, \"steps\": [{\"step_name\": \"ping\", "
                        + "\"elements\": [{\"name\": \"get\", \"action\": \"GETRequest\", \"marker\": \"/ping\"}]}]}");
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private static Path property(String name) {
        String path = System.getProperty(name);
        assertNotNull(path, "system property " + name + " is set by the failsafe configuration");
        return Path.of(path).toAbsolutePath();
    }

    private static Path pluginJar(String artifact) throws IOException {
        try (Stream<Path> files = Files.list(property("plugin.jars"))) {
            return files.filter(file -> file.getFileName().toString().startsWith(artifact + "-")
                            && file.getFileName().toString().endsWith("-plugin.jar"))
                    .findFirst().orElseThrow(() -> new AssertionError("no plug-in jar of " + artifact));
        }
    }

    private void drop(String... artifacts) throws IOException {
        for (String artifact : artifacts) {
            Path jar = pluginJar(artifact);
            Files.copy(jar, plugins.resolve(jar.getFileName()));
        }
    }

    private Run run(String... arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", property("lean.host") + File.separator + "*", "com.equbik.dsat.cli.Launcher"));
        command.addAll(List.of(arguments));
        Path out = dir.resolve("stdout.txt");
        Path err = dir.resolve("stderr.txt");
        Process process = new ProcessBuilder(command).directory(dir.toFile())
                .redirectOutput(out.toFile()).redirectError(err.toFile()).start();
        if (!process.waitFor(180, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("the lean host did not finish: " + command);
        }
        return new Run(process.exitValue(), Files.readString(out, StandardCharsets.UTF_8),
                Files.readString(err, StandardCharsets.UTF_8));
    }

    @Test
    void everyPluginJarDeclaresTheApiVersionAndKeepsItsServiceFile() throws IOException {
        for (String artifact : List.of("dsat-executor-selenium", "dsat-executor-restassured", "dsat-elements-sqlite")) {
            try (JarFile jar = new JarFile(pluginJar(artifact).toFile())) {
                assertNotNull(jar.getManifest().getMainAttributes().getValue("DSAT-API-Version"), artifact);
                assertNotNull(jar.getEntry("META-INF/services/com.equbik.dsat.api.DsatPlugin"), artifact);
                assertNull(jar.getEntry("com/equbik/dsat/api/DsatPlugin.class"), artifact + " must not carry dsat-api");
            }
        }
    }

    @Test
    void theHostAloneKnowsNoRestAssured() throws Exception {
        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(requests.isEmpty());
    }

    @Test
    void theRestAssuredPluginJarRunsARealRequestWithItsLibrariesFromTheFolder() throws Exception {
        drop("dsat-executor-restassured");

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(0, run.exitCode(), run.toString());
        assertEquals(List.of("GET /ping"), requests);
        assertTrue(run.out().contains("restassured  com.equbik.dsat.restassured.RestAssuredPlugin (dsat-executor-restassured-"),
                run.out());
    }

    @Test
    void theInstallerCliFetchesAPluginByAliasFromARepositoryAndTheHostRunsIt() throws Exception {
        Path source = pluginJar("dsat-executor-restassured");
        String version;
        try (JarFile jar = new JarFile(source.toFile())) {
            version = jar.getManifest().getMainAttributes().getValue("DSAT-API-Version");
        }
        Path artifact = dir.resolve("repo/com/equbik/dsat/dsat-executor-restassured/" + version)
                .resolve("dsat-executor-restassured-" + version + "-plugin.jar");
        Files.createDirectories(artifact.getParent());
        Files.copy(source, artifact);

        Run add = run("plugin", "add", "restassured", "--repo", dir.resolve("repo").toString(),
                "--plugins", plugins.toString());
        Run scenarioRun = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(0, add.exitCode(), add.toString());
        assertTrue(add.out().contains("Installed " + artifact.getFileName()), add.out());
        assertEquals(0, scenarioRun.exitCode(), scenarioRun.toString());
        assertEquals(List.of("GET /ping"), requests);
    }

    @Test
    void allThreePluginJarsLoadTogether() throws Exception {
        drop("dsat-executor-selenium", "dsat-executor-restassured", "dsat-elements-sqlite");

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(0, run.exitCode(), run.toString());
        assertTrue(run.out().contains("DSAT plug-ins (3):"), run.out());
        assertTrue(run.out().contains("sqlite  com.equbik.dsat.sqlite.SqlitePlugin (dsat-elements-sqlite-"), run.out());
        assertEquals(List.of("GET /ping"), requests);
    }

}
