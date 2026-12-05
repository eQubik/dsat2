package com.equbik.dsat.cli;

import com.equbik.dsat.testing.PluginJars;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PluginCommandTest {

    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Path jarFolder, Map<String, String> environment, String... args) {
        return PluginCommand.run(args, jarFolder, environment, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String out() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }

    private Path jar(String name, String className) {
        return PluginJars.jar(dir, name).echoAction(className, "demo", className, "ok").write();
    }

    @Test
    void parsesTheCommandItsNamesAndBothOptionsInAnyOrder() {
        PluginCommand.Arguments arguments = PluginCommand.Arguments.parse(
                new String[]{"--repo=r", "add", "selenium", "--plugins", "p", "sqlite"});

        assertEquals("add", arguments.command());
        assertEquals(List.of("selenium", "sqlite"), arguments.names());
        assertEquals(Path.of("p"), arguments.pluginDir());
        assertEquals("r", arguments.repository());
        assertEquals("list", PluginCommand.Arguments.parse(new String[]{"list"}).command());
    }

    @Test
    void usageErrors() {
        for (String[] args : new String[][]{{}, {"add"}, {"remove"}, {"list", "x"}, {"unknown", "x"},
                {"add", "x", "--plugins"}, {"add", "x", "--plugins", "a", "--plugins=b"},
                {"add", "x", "--repo", "a", "--repo", "b"}, {"--plugins", "p"}}) {
            assertNull(PluginCommand.Arguments.parse(args), String.join(" ", args));
        }
    }

    @Test
    void aUsageErrorPrintsTheUsageAndExits2() {
        assertEquals(2, run(null, Map.of(), "add"));

        assertTrue(err().contains("Usage: java -jar dsat.jar plugin add"), err());
    }

    @Test
    void withoutAFolderOptionOrAJarTheFolderIsRequired() {
        assertEquals(2, run(null, Map.of(), "list"));

        assertTrue(err().contains("--plugins"), err());
    }

    @Test
    void addListAndRemoveOnTheFolderBesideTheJar() {
        Path plugins = dir.resolve("plugins");
        Path demo = jar("demo.jar", "com.acme.A");

        assertEquals(0, run(plugins, Map.of(), "add", demo.toString()));
        assertTrue(out().contains("Installed demo.jar (dsat-api "), out());
        assertEquals(0, run(plugins, Map.of(), "add", demo.toString()));
        assertTrue(out().contains("Replaced demo.jar"), out());

        out.reset();
        assertEquals(0, run(plugins, Map.of(), "list"));
        assertTrue(out().contains("demo.jar  (dsat-api "), out());
        assertTrue(out().contains("Action: com.acme.A"), out());

        out.reset();
        assertEquals(0, run(plugins, Map.of(), "remove", "demo"));
        assertTrue(out().contains("Removed demo.jar"), out());
        assertEquals(0, run(plugins, Map.of(), "list"));
        assertTrue(out().contains("No plug-in jars in"), out());
    }

    @Test
    void theOptionBeatsTheJarFolderAndTheRepositoryComesFromTheOptionThenTheEnvironment() throws IOException {
        Path repo = dir.resolve("repo");
        Path artifact = repo.resolve("com/acme/demo/1.0/demo-1.0.jar");
        Files.createDirectories(artifact.getParent());
        Files.copy(jar("x.jar", "com.acme.A"), artifact);
        Path chosen = dir.resolve("chosen");

        assertEquals(1, run(dir.resolve("beside"), Map.of(), "add", "com.acme:demo:1.0", "--plugins", chosen.toString(),
                "--repo", dir.resolve("empty").toString()));
        assertEquals(0, run(dir.resolve("beside"), Map.of(PluginCommand.REPOSITORY_ENV, repo.toString()),
                "add", "com.acme:demo:1.0", "--plugins", chosen.toString()));

        assertTrue(Files.exists(chosen.resolve("demo-1.0.jar")));
        assertFalse(Files.exists(dir.resolve("beside")));
    }

    @Test
    void aFailedOperationExits1AndNamesTheProblem() {
        Path plugins = dir.resolve("plugins");

        assertEquals(1, run(plugins, Map.of(), "add", dir.resolve("missing.jar").toString()));
        assertEquals(1, run(plugins, Map.of(), "remove", "x"));
        assertEquals(1, run(plugins, Map.of(), "list"));

        assertTrue(err().contains("is not a known alias"), err());
        assertTrue(err().contains("does not exist"), err());
    }

    @Test
    void listExits1WhenAJarIsNotAPlugin() throws IOException {
        Path plugins = Files.createDirectories(dir.resolve("plugins"));
        Files.writeString(plugins.resolve("broken.jar"), "not a zip");

        assertEquals(1, run(plugins, Map.of(), "list"));

        assertTrue(out().contains("broken.jar  NOT A PLUG-IN"), out());
    }

}
