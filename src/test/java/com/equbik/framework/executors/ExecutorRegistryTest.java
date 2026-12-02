package com.equbik.framework.executors;

import com.equbik.dsat.api.ExecutorConfig;
import com.equbik.dsat.api.ExecutorPlugin;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.SuiteContext;
import com.equbik.framework.executors.exceptions.ExecutorException;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.perform.StubExecution;
import com.equbik.framework.services.JSONParser;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The executor of a scenario is found by its key in the environment file, the plug-in by the entry's type.
 **/
class ExecutorRegistryTest {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GridSettings {
        public String hub;
        public int slots;
    }

    private static class RecordingPlugin implements ExecutorPlugin {
        private final String type;
        final List<ExecutorConfig> opened = new ArrayList<>();
        ScenarioContext lastContext;

        RecordingPlugin(String type) {
            this.type = type;
        }

        @Override
        public String type() {
            return type;
        }

        @Override
        public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {
            opened.add(config);
            lastContext = context;
            return new StubExecution(type);
        }
    }

    private static Environment environment(String executors) {
        return JSONParser.parseEnvironment("{\"executor\": {" + executors + "}}");
    }

    @Test
    void entryIsFoundByItsKeyAndHandedToThePluginOfItsType() {
        ExecutorRegistry registry = new ExecutorRegistry();
        RecordingPlugin grid = new RecordingPlugin("grid");
        registry.register(grid);
        Environment environment = environment("\"chrome-grid\": {\"type\": \"grid\", \"hub\": \"h1\", \"slots\": 3}");

        ExecutorSession session = registry.open(environment, "chrome-grid", null);

        assertEquals("grid", session.type());
        assertEquals(1, grid.opened.size());
        ExecutorConfig config = grid.opened.get(0);
        assertEquals("chrome-grid", config.name());
        assertEquals("grid", config.type());
        GridSettings settings = config.as(GridSettings.class);
        assertEquals("h1", settings.hub);
        assertEquals(3, settings.slots);
    }

    @Test
    void twoEntriesOfOneTypeAreOpenedByTheirOwnKeys() {
        ExecutorRegistry registry = new ExecutorRegistry();
        RecordingPlugin grid = new RecordingPlugin("grid");
        registry.register(grid);
        Environment environment = environment(
                "\"a\": {\"type\": \"grid\", \"hub\": \"first\"}, \"b\": {\"type\": \"grid\", \"hub\": \"second\"}");

        registry.open(environment, "b", null);
        registry.open(environment, "a", null);

        assertEquals(List.of("b", "a"), grid.opened.stream().map(ExecutorConfig::name).toList());
        assertEquals("second", grid.opened.get(0).as(GridSettings.class).hub);
        assertEquals("first", grid.opened.get(1).as(GridSettings.class).hub);
    }

    @Test
    void contextIsPassedToThePlugin() {
        ExecutorRegistry registry = new ExecutorRegistry();
        RecordingPlugin grid = new RecordingPlugin("grid");
        registry.register(grid);
        ScenarioContext context = new ScenarioContext() {
            @Override
            public void put(String key, Object value) {
            }

            @Override
            public <T> Optional<T> get(String key, Class<T> type) {
                return Optional.empty();
            }

            @Override
            public SuiteContext suite() {
                return null;
            }
        };

        registry.open(environment("\"g\": {\"type\": \"grid\"}"), "g", context);

        assertSame(context, grid.lastContext);
    }

    @Test
    void unknownKeyListsTheDefinedOnes() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();
        Environment environment = environment("\"restassured\": {\"type\": \"restassured\", \"base_url\": \"http://x\"},"
                + "\"selenium\": {\"type\": \"selenium\"}");

        ExecutorException e = assertThrows(ExecutorException.class, () -> registry.open(environment, "api", null));

        assertTrue(e.getMessage().contains("'api'"), e.getMessage());
        assertTrue(e.getMessage().contains("[restassured, selenium]"), e.getMessage());
    }

    @Test
    void thereIsNoFallbackFromTheTypeToAnEntryWithAnotherKey() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();
        Environment environment = environment("\"main-api\": {\"type\": \"restassured\", \"base_url\": \"http://x\"}");

        // "restassured" is a type, not a key of this environment
        assertThrows(ExecutorException.class, () -> registry.open(environment, "restassured", null));
        assertEquals("restassured", registry.open(environment, "main-api", null).type());
    }

    @Test
    void environmentWithoutExecutorsHasNoEntries() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();
        Environment environment = JSONParser.parseEnvironment("{}");

        ExecutorException e = assertThrows(ExecutorException.class, () -> registry.open(environment, "selenium", null));

        assertTrue(e.getMessage().contains("[]"), e.getMessage());
    }

    @Test
    void entryWithoutTypeIsRejected() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();
        Environment environment = environment("\"api\": {\"base_url\": \"http://x\"}");

        ExecutorException e = assertThrows(ExecutorException.class, () -> registry.open(environment, "api", null));

        assertTrue(e.getMessage().contains("'api' has no type"), e.getMessage());
    }

    @Test
    void entryWithAnUnknownTypeListsTheKnownTypes() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();
        Environment environment = environment("\"x\": {\"type\": \"appium\"}");

        ExecutorException e = assertThrows(ExecutorException.class, () -> registry.open(environment, "x", null));

        assertTrue(e.getMessage().contains("'appium'"), e.getMessage());
        assertTrue(e.getMessage().contains("[restassured, selenium]"), e.getMessage());
    }

    @Test
    void typeIsMatchedIgnoringCase() {
        ExecutorRegistry registry = new ExecutorRegistry();
        RecordingPlugin grid = new RecordingPlugin("Grid");
        registry.register(grid);

        registry.open(environment("\"g\": {\"type\": \"GRID\"}"), "g", null);

        assertEquals(1, grid.opened.size());
    }

    @Test
    void registeringATypeTwiceFails() {
        ExecutorRegistry registry = ExecutorRegistry.builtIn();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> registry.register(new RecordingPlugin("Selenium")));

        assertTrue(e.getMessage().contains("registered twice"), e.getMessage());
    }

    @Test
    void builtInRegistriesAreIndependent() {
        ExecutorRegistry first = ExecutorRegistry.builtIn();
        first.register(new RecordingPlugin("grid"));

        assertDoesNotThrow(() -> ExecutorRegistry.builtIn().register(new RecordingPlugin("grid")));
    }

    @Test
    void configThatDoesNotFitThePluginIsAnExecutorException() {
        ExecutorRegistry registry = new ExecutorRegistry();
        registry.register(new RecordingPlugin("grid") {
            @Override
            public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {
                config.as(GridSettings.class);
                return super.open(config, context);
            }
        });

        assertThrows(ExecutorException.class,
                () -> registry.open(environment("\"g\": {\"type\": \"grid\", \"slots\": \"many\"}"), "g", null));
    }

}
