package com.equbik.dsat;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.Status;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.core.plugins.PluginDirectory;
import com.equbik.dsat.testing.PluginJars;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Step 9 with the real plug-ins on the class path: a thin plug-in jar built at test time is dropped into a temp
 * plugins directory and adds an action to the RestAssured executor of the bundle without rebuilding anything.
 **/
class PluginsFolderTest {

    @TempDir
    Path dir;

    @AfterEach
    void reset() {
        io.restassured.RestAssured.reset();
    }

    private Path plugins() throws IOException {
        return Files.createDirectories(dir.resolve("plugins"));
    }

    private Path env() throws IOException {
        return Files.writeString(dir.resolve("env.json"),
                "{\"executor\": {\"api\": {\"type\": \"restassured\", \"base_url\": \"http://127.0.0.1:1\"}}, "
                        + "\"reports\": []}");
    }

    private static ScenarioDefinition scenario(String action) {
        Element element = new Element();
        element.setName("greeting");
        element.setMarker("m");
        element.setActionType(action);
        return new ScenarioDefinition("scn", null, new ExecutorRef("api"), null,
                List.of(new StepDefinition("st", List.of(new InlineElement(element)), null)), null, null, null, null);
    }

    private Dsat.Builder builder(Path plugins, List<String> listing, String action) throws IOException {
        return Dsat.builder().pluginDir(plugins).startupListing(listing::add).env(env()).scenario(scenario(action));
    }

    @Test
    void aJarDroppedInTheFolderAddsAnActionWithoutRebuildingTheBundle() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "my-actions.jar")
                .echoAction("com.acme.dsat.PluginHello", "restassured", "PluginHello", "hello from my-actions.jar")
                .write();
        List<String> listing = new ArrayList<>();

        ValidationException before = assertThrows(ValidationException.class, () -> Dsat.builder()
                .startupListing(line -> { }).env(env()).scenario(scenario("PluginHello")).build());
        assertTrue(before.getMessage().contains("unknown action 'PluginHello'"), before.getMessage());

        try (Dsat dsat = builder(plugins, listing, "PluginHello").build()) {
            RunResult result = dsat.run();

            assertEquals(Status.Success, result.status());
            assertEquals(0, result.exitCode());
            assertEquals("hello from my-actions.jar", result.scenarioResults().get(0).getStepResultsList().get(0)
                    .getActionResultsList().get(0).getExecutionContent().get("actionInfo"));
        }
        String text = String.join("\n", listing);
        assertTrue(text.contains("restassured  com.equbik.dsat.restassured.RestAssuredPlugin ("), text);
        assertTrue(text.contains("restassured:GETRequest"), text);
        assertTrue(text.contains("restassured:PluginHello  com.acme.dsat.PluginHello (my-actions.jar)"), text);
    }

    @Test
    void aUserActionNamedLikeABuiltInOneIsAnErrorNamingBothFiles() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "my-actions.jar")
                .echoAction("com.acme.dsat.MyGet", "restassured", "GETRequest", "mine").write();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> builder(plugins, new ArrayList<>(), "GETRequest").build());

        assertTrue(e.getMessage().startsWith("duplicate action restassured:GETRequest: "), e.getMessage());
        assertTrue(e.getMessage().contains("com.equbik.dsat.restassured.actions.RestActions ("), e.getMessage());
        assertTrue(e.getMessage().contains("com.acme.dsat.MyGet (my-actions.jar)"), e.getMessage());
    }

    @Test
    void aJarWithTheIdOfABundledPluginIsAnErrorNamingBothFiles() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "my-rest.jar").stubPlugin("com.acme.dsat.MyRest", "restassured", "mine").write();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> builder(plugins, new ArrayList<>(), "GETRequest").build());

        assertTrue(e.getMessage().startsWith("duplicate plug-in id 'restassured': "), e.getMessage());
        assertTrue(e.getMessage().contains("com.equbik.dsat.restassured.RestAssuredPlugin ("), e.getMessage());
        assertTrue(e.getMessage().contains("com.acme.dsat.MyRest (my-rest.jar)"), e.getMessage());
    }

    @Test
    void theApiAndTheExecutorComeFromTheBundleNotFromTheJar() throws IOException {
        Path plugins = plugins();
        PluginJars.jar(plugins, "my-actions.jar")
                .echoAction("com.acme.dsat.PluginHello", "restassured", "PluginHello", "x").write();

        try (PluginDirectory pluginDirectory = PluginDirectory.open(plugins, Dsat.class.getClassLoader())) {
            Class<?> type = ServiceLoader.load(Action.class, pluginDirectory.classLoader()).stream()
                    .filter(provider -> provider.type().getName().equals("com.acme.dsat.PluginHello"))
                    .findFirst().orElseThrow().type();

            assertSame(pluginDirectory.classLoader(), type.getClassLoader());
            assertSame(Action.class, type.getInterfaces()[0]);
        }
    }

}
