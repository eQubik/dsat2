package com.equbik.dsat;

import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.testing.PluginJars;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The plugins/ folder through the builder, with plug-in jars built at test time and nothing of them on the class path.
 **/
class DsatPluginDirTest {

    @TempDir
    Path dir;

    private Path plugins() throws IOException {
        return Files.createDirectories(dir.resolve("plugins"));
    }

    private Path env() throws IOException {
        return Files.writeString(dir.resolve("env.json"),
                "{\"executor\": {\"s\": {\"type\": \"stub\"}}, \"reports\": []}");
    }

    private static ScenarioDefinition scenario(String action) {
        Element element = new Element();
        element.setName("e");
        element.setMarker("m");
        element.setActionType(action);
        return new ScenarioDefinition("scn", null, new ExecutorRef("s"), null,
                List.of(new StepDefinition("st", List.of(new InlineElement(element)), null)), null, null, null, null);
    }

    private Dsat.Builder builder(Path plugins, List<String> listing) throws IOException {
        return Dsat.builder().pluginDir(plugins).startupListing(listing::add).env(env()).scenario(scenario("Hello"));
    }

    private Path executorJar(Path plugins) {
        return PluginJars.jar(plugins, "stub-executor.jar").stubPlugin("com.acme.StubPlugin", "stub", "stub").write();
    }

    @Test
    void aJarDroppedInTheFolderAddsAnActionAndAnExecutor() throws IOException {
        Path plugins = plugins();
        executorJar(plugins);
        PluginJars.jar(plugins, "my-actions.jar").echoAction("com.acme.Hello", "stub", "Hello", "hello from jar").write();
        List<String> listing = new ArrayList<>();

        try (Dsat dsat = builder(plugins, listing).build()) {
            RunResult result = dsat.run();

            assertEquals(Status.Success, result.status());
            assertEquals("hello from jar", result.scenarioResults().get(0).getStepResultsList().get(0)
                    .getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
        }
        String text = String.join("\n", listing);
        assertTrue(text.contains("stub  com.acme.StubPlugin (stub-executor.jar)"), text);
        assertTrue(text.contains("stub:Hello  com.acme.Hello (my-actions.jar)"), text);
    }

    @Test
    void withoutTheFolderTheSameScenarioDoesNotValidate() throws IOException {
        executorJar(plugins());

        ValidationException e = assertThrows(ValidationException.class, () -> Dsat.builder()
                .startupListing(line -> { }).env(env()).scenario(scenario("Hello")).build());

        assertTrue(e.getMessage().contains("executor") || e.getMessage().contains("stub"), e.getMessage());
    }

    @Test
    void theFolderStillWorksWithDiscoveryOff() throws IOException {
        Path plugins = plugins();
        executorJar(plugins);
        PluginJars.jar(plugins, "my-actions.jar").echoAction("com.acme.Hello", "stub", "Hello", "hi").write();

        try (Dsat dsat = builder(plugins, new ArrayList<>()).discovery(false).build()) {
            assertEquals(Status.Success, dsat.run().status());
        }
    }

    @Test
    void aMissingFolderFailsBuild() throws IOException {
        Path missing = dir.resolve("nope");

        DsatException e = assertThrows(DsatException.class, () -> builder(missing, new ArrayList<>()).build());

        assertTrue(e.getMessage().contains(missing.toString()), e.getMessage());
    }

    @Test
    void twoJarsWithTheSameActionNameBothJars() throws IOException {
        Path plugins = plugins();
        executorJar(plugins);
        PluginJars.jar(plugins, "first.jar").echoAction("com.acme.One", "stub", "Hello", "1").write();
        PluginJars.jar(plugins, "second.jar").echoAction("com.acme.Two", "stub", "Hello", "2").write();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> builder(plugins, new ArrayList<>()).build());

        assertTrue(e.getMessage().startsWith("duplicate action stub:Hello: "), e.getMessage());
        assertTrue(e.getMessage().contains("first.jar") && e.getMessage().contains("second.jar"), e.getMessage());
        assertDeletable(plugins.resolve("first.jar"));
    }

    @Test
    void twoJarsWithTheSamePluginIdNameBothJars() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "a.jar").stubPlugin("com.acme.PluginA", "same", "stub").write();
        PluginJars.jar(plugins, "b.jar").stubPlugin("com.acme.PluginB", "same", "other").write();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> builder(plugins, new ArrayList<>()).build());

        assertTrue(e.getMessage().startsWith("duplicate plug-in id 'same': "), e.getMessage());
        assertTrue(e.getMessage().contains("a.jar") && e.getMessage().contains("b.jar"), e.getMessage());
    }

    @Test
    void aJarBuiltAgainstAnotherApiVersionFailsBuildNamingTheJar() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "old.jar").apiVersion("0.0.1").echoAction("com.acme.Hello", "stub", "Hello", "x").write();

        DsatException e = assertThrows(DsatException.class, () -> builder(plugins, new ArrayList<>()).build());

        assertTrue(e.getMessage().contains("'old.jar'") && e.getMessage().contains("0.0.1"), e.getMessage());
    }

    @Test
    void aJarThatIsNotAPluginFailsBuildNamingTheJar() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "library.jar").apiVersion(null).entry("a.txt", "x").write();

        DsatException e = assertThrows(DsatException.class, () -> builder(plugins, new ArrayList<>()).build());

        assertTrue(e.getMessage().contains("'library.jar' is not a DSAT plug-in"), e.getMessage());
    }

    @Test
    void closeReleasesTheJarsAndAFailedBuildClosesTheLoaderToo() throws IOException {
        Path plugins = plugins();
        Path jar = executorJar(plugins);
        Path actions = PluginJars.jar(plugins, "my-actions.jar").echoAction("com.acme.Hello", "stub", "Hello", "x").write();
        Dsat dsat = builder(plugins, new ArrayList<>()).build();
        dsat.run();
        dsat.run();
        dsat.close();
        assertDeletable(jar);

        assertThrows(ValidationException.class, () -> Dsat.builder().pluginDir(plugins).startupListing(l -> { })
                .env(env()).scenario(scenario("NoSuchAction")).build());
        assertDeletable(actions);
    }

    private static void assertDeletable(Path file) throws IOException {
        Files.delete(file);
        assertFalse(Files.exists(file));
    }

}
