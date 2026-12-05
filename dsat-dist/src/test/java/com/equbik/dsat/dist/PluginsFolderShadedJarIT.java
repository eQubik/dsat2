package com.equbik.dsat.dist;

import com.equbik.dsat.testing.PluginJars;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Step 9 on the shaded jar, the way a user runs it: {@code java -jar dsat.jar [--plugins <dir>] env scenario}.
 * The plug-in jars are built at test time and are not in the bundle; the jar is run in a separate JVM.
 **/
class PluginsFolderShadedJarIT {

    private record Run(int exitCode, String out, String err) {
    }

    @TempDir
    Path dir;

    private Path env;
    private Path scenario;
    private Path report;
    private Path plugins;

    @BeforeEach
    void files() throws IOException {
        report = Files.createDirectories(dir.resolve("report"));
        plugins = Files.createDirectories(dir.resolve("plugins"));
        env = Files.writeString(dir.resolve("env.json"),
                "{\"executor\": {\"api\": {\"type\": \"restassured\", \"base_url\": \"http://127.0.0.1:1\"}}, "
                        + "\"reports\": [{\"type\": \"json\", \"output\": \"" + report.toString().replace('\\', '/')
                        + "\"}]}");
        scenario = Files.writeString(dir.resolve("scenario.json"),
                "{\"name\": \"plugin_scenario\", \"executor\": {\"name\": \"api\"}, \"steps\": [{\"step_name\": \"hello\", "
                        + "\"elements\": [{\"name\": \"greeting\", \"action\": \"PluginHello\", \"marker\": \"m\"}]}]}");
    }

    private static Path shadedJar() {
        String path = System.getProperty("shaded.jar");
        assertNotNull(path, "system property shaded.jar is set by the failsafe configuration");
        return Path.of(path).toAbsolutePath();
    }

    private Run run(Path jar, String... arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-jar", jar.toString()));
        command.addAll(List.of(arguments));
        Path out = dir.resolve("stdout.txt");
        Path err = dir.resolve("stderr.txt");
        Process process = new ProcessBuilder(command).directory(dir.toFile())
                .redirectOutput(out.toFile()).redirectError(err.toFile()).start();
        if (!process.waitFor(180, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            fail("the shaded jar did not finish: " + command);
        }
        return new Run(process.exitValue(), Files.readString(out, StandardCharsets.UTF_8),
                Files.readString(err, StandardCharsets.UTF_8));
    }

    private Run run(String... arguments) throws Exception {
        return run(shadedJar(), arguments);
    }

    private void helloJar(Path folder) {
        PluginJars.jar(folder, "my-actions.jar")
                .echoAction("com.acme.dsat.PluginHello", "restassured", "PluginHello", "hello from my-actions.jar")
                .write();
    }

    private String reports() throws IOException {
        try (Stream<Path> files = Files.list(report)) {
            StringBuilder all = new StringBuilder();
            for (Path file : files.toList()) {
                all.append(Files.readString(file, StandardCharsets.UTF_8));
            }
            return all.toString();
        }
    }

    @Test
    void withoutAPluginsDirectoryTheActionIsUnknownAndTheBundleIsListed() throws Exception {
        Run run = run(env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("unknown action 'PluginHello'"), run.err());
        assertTrue(run.out().contains("DSAT plug-ins (3):"), run.out());
        assertTrue(run.out().contains("restassured  com.equbik.dsat.restassured.RestAssuredPlugin (" + shadedJar().getFileName() + ")"),
                run.out());
        assertTrue(run.out().contains("sqlite  com.equbik.dsat.sqlite.SqlitePlugin (" + shadedJar().getFileName() + ")"),
                run.out());
    }

    @Test
    void aJarDroppedInTheFolderAddsAnActionToTheShadedJar() throws Exception {
        helloJar(plugins);

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(0, run.exitCode(), run.toString());
        assertTrue(run.out().contains("restassured:PluginHello  com.acme.dsat.PluginHello (my-actions.jar)"), run.out());
        String json = reports();
        assertTrue(json.contains("hello from my-actions.jar"), json);
        assertFalse(json.contains("Failed"), json);
    }

    @Test
    void aPluginsFolderNextToTheJarIsUsedWithoutAnyArgument() throws Exception {
        Path bundle = Files.createDirectories(dir.resolve("bundle"));
        Path jar = Files.copy(shadedJar(), bundle.resolve("dsat.jar"), StandardCopyOption.REPLACE_EXISTING);
        helloJar(Files.createDirectories(bundle.resolve("plugins")));

        Run run = run(jar, env.toString(), scenario.toString());

        assertEquals(0, run.exitCode(), run.toString());
        assertTrue(run.out().contains("com.acme.dsat.PluginHello (my-actions.jar)"), run.out());
        assertTrue(reports().contains("hello from my-actions.jar"));
    }

    @Test
    void aMissingDefaultFolderIsSilent() throws Exception {
        Path bundle = Files.createDirectories(dir.resolve("bundle"));
        Path jar = Files.copy(shadedJar(), bundle.resolve("dsat.jar"), StandardCopyOption.REPLACE_EXISTING);

        Run run = run(jar, env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("unknown action 'PluginHello'"), run.err());
        assertFalse(run.err().contains("plug-in director"), run.err());
    }

    @Test
    void twoJarsWithTheSameActionStopTheRunNamingBothJars() throws Exception {
        PluginJars.jar(plugins, "first.jar")
                .echoAction("com.acme.dsat.One", "restassured", "PluginHello", "1").write();
        PluginJars.jar(plugins, "second.jar")
                .echoAction("com.acme.dsat.Two", "restassured", "PluginHello", "2").write();

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("duplicate action restassured:PluginHello"), run.err());
        assertTrue(run.err().contains("first.jar") && run.err().contains("second.jar"), run.err());
        assertEquals("", reports());
    }

    @Test
    void aUserActionNamedLikeABuiltInOneIsRejectedNamingBothFiles() throws Exception {
        PluginJars.jar(plugins, "my-actions.jar")
                .echoAction("com.acme.dsat.MyGet", "restassured", "GETRequest", "mine").write();

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("duplicate action restassured:GETRequest"), run.err());
        assertTrue(run.err().contains("my-actions.jar") && run.err().contains(shadedJar().getFileName().toString()),
                run.err());
    }

    @Test
    void aJarBuiltAgainstAnIncompatibleApiVersionIsRejectedNamingIt() throws Exception {
        PluginJars.jar(plugins, "old.jar").apiVersion("0.1.0")
                .echoAction("com.acme.dsat.PluginHello", "restassured", "PluginHello", "x").write();

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("'old.jar' was built against dsat-api 0.1.0"), run.err());
    }

    @Test
    void aJarThatIsNotAPluginIsRejectedNamingIt() throws Exception {
        PluginJars.jar(plugins, "library.jar").apiVersion(null).entry("readme.txt", "just a file").write();

        Run run = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains("'library.jar' is not a DSAT plug-in"), run.err());
    }

    @Test
    void aMissingPluginsDirectoryIsAnErrorWhenGivenExplicitly() throws Exception {
        Path missing = dir.resolve("nope");

        Run run = run("--plugins", missing.toString(), env.toString(), scenario.toString());

        assertEquals(2, run.exitCode(), run.toString());
        assertTrue(run.err().contains(missing.toString()) && run.err().contains("does not exist"), run.err());
    }

    @Test
    void pluginAddPutsAJarInTheFolderNextToTheJarAndTheNextRunUsesIt() throws Exception {
        Path bundle = Files.createDirectories(dir.resolve("bundle"));
        Path jar = Files.copy(shadedJar(), bundle.resolve("dsat.jar"), StandardCopyOption.REPLACE_EXISTING);
        helloJar(dir);

        Run add = run(jar, "plugin", "add", dir.resolve("my-actions.jar").toString());
        Run list = run(jar, "plugin", "list");
        Run scenarioRun = run(jar, env.toString(), scenario.toString());

        assertEquals(0, add.exitCode(), add.toString());
        assertTrue(add.out().contains("Installed my-actions.jar"), add.out());
        assertTrue(Files.isRegularFile(bundle.resolve("plugins").resolve("my-actions.jar")));
        assertEquals(0, list.exitCode(), list.toString());
        assertTrue(list.out().contains("Action: com.acme.dsat.PluginHello"), list.out());
        assertEquals(0, scenarioRun.exitCode(), scenarioRun.toString());
        assertTrue(reports().contains("hello from my-actions.jar"));
    }

    @Test
    void pluginRemoveTakesTheJarOutAgain() throws Exception {
        helloJar(plugins);

        Run remove = run("plugin", "remove", "my-actions", "--plugins", plugins.toString());
        Run scenarioRun = run("--plugins", plugins.toString(), env.toString(), scenario.toString());

        assertEquals(0, remove.exitCode(), remove.toString());
        assertEquals(List.of(), listing(plugins));
        assertEquals(2, scenarioRun.exitCode(), scenarioRun.toString());
        assertTrue(scenarioRun.err().contains("unknown action 'PluginHello'"), scenarioRun.err());
    }

    @Test
    void theBundleRefusesAPluginItAlreadyContains() throws Exception {
        Path restAssured;
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("plugin.jars")))) {
            restAssured = files.filter(file -> file.getFileName().toString().startsWith("dsat-executor-restassured-"))
                    .findFirst().orElseThrow();
        }

        Run add = run("plugin", "add", restAssured.toAbsolutePath().toString(), "--plugins", plugins.toString());

        assertEquals(1, add.exitCode(), add.toString());
        assertTrue(add.err().contains("duplicate DsatPlugin com.equbik.dsat.restassured.RestAssuredPlugin"), add.err());
        assertEquals(List.of(), listing(plugins));
    }

    private static List<Path> listing(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.toList();
        }
    }

}
