package com.equbik.dsat.core.input;

import com.equbik.dsat.LineScenarioSourcePlugin;
import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.InputRef;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.ScenarioSourcePlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Choosing the scenario source of an input: explicit prefix, then by what the plug-ins support; a directory is
 * every supported file in it.
 **/
class ScenarioSourceRegistryTest {

    @TempDir
    Path dir;

    private final ScenarioSourceRegistry registry = ScenarioSourceRegistry.builtIn();

    private Path write(String name, String content) throws IOException {
        Path file = dir.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    private static String json(String name) {
        return "{\"name\":\"" + name + "\",\"steps\":[]}";
    }

    @Test
    void theSourceIsChosenByWhatItSupports() throws IOException {
        Path file = write("a.json", json("a"));

        List<ScenarioDefinition> loaded = registry.load(file.toString());

        assertEquals(List.of("a"), loaded.stream().map(ScenarioDefinition::name).toList());
    }

    @Test
    void anExplicitPrefixNamesTheType() throws IOException {
        Path file = write("a.txt", json("a"));

        assertEquals("a", registry.load("json:" + file).get(0).name());
    }

    @Test
    void aDriveLetterIsNotMistakenForAType() throws IOException {
        Path file = write("a.json", json("a"));

        // On Windows the absolute path starts with "C:\"; on any system a one-letter prefix is no type
        assertEquals("a", registry.load(file.toAbsolutePath().toString()).get(0).name());
    }

    @Test
    void anUnknownPrefixListsTheKnownTypes() {
        DsatException e = assertThrows(DsatException.class, () -> registry.load("yaml:suite.yml"));

        assertTrue(e.getMessage().contains("unknown input type 'yaml'"), e.getMessage());
        assertTrue(e.getMessage().contains("[json]"), e.getMessage());
    }

    @Test
    void anInputNoSourceSupportsFails() {
        DsatException e = assertThrows(DsatException.class, () -> registry.load("suite.unknown"));

        assertTrue(e.getMessage().contains("No scenario source supports 'suite.unknown'"), e.getMessage());
    }

    @Test
    void twoSourcesSupportingTheSameInputIsAnError() throws IOException {
        registry.register(new ScenarioSourcePlugin() {
            @Override
            public String type() {
                return "also-json";
            }

            @Override
            public boolean supports(InputRef input) {
                return input.location().endsWith(".json");
            }

            @Override
            public List<ScenarioDefinition> load(InputRef input) {
                return List.of();
            }
        });
        Path file = write("a.json", json("a"));

        DsatException e = assertThrows(DsatException.class, () -> registry.load(file.toString()));

        assertTrue(e.getMessage().contains("ambiguous"), e.getMessage());
        assertTrue(e.getMessage().contains("also-json") && e.getMessage().contains("json"), e.getMessage());
        assertEquals("a", registry.load("json:" + file).get(0).name());
    }

    @Test
    void aTypeCanBeRegisteredOnlyOnce() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> registry.register(new com.equbik.dsat.core.input.json.JsonScenarioSourcePlugin()));

        assertTrue(e.getMessage().contains("'json' is registered twice"), e.getMessage());
    }

    @Test
    void aSecondFormatIsAddedByRegisteringAPlugin() throws IOException {
        registry.register(new LineScenarioSourcePlugin());
        Path file = write("a.lines", "scenario viaLines chrome\nstep one\nClickElement //a\n");

        ScenarioDefinition loaded = registry.load(file.toString()).get(0);

        assertEquals("viaLines", loaded.name());
        assertEquals("chrome", loaded.executor().name());
    }

    @Test
    void aDirectoryLoadsEverySupportedFileInNameOrder() throws IOException {
        registry.register(new LineScenarioSourcePlugin());
        write("b.json", json("b"));
        write("a.lines", "scenario fromLines chrome\nstep one\nClickElement //a\n");
        write("c.json", json("c"));
        write("notes.txt", "not a scenario");

        List<ScenarioDefinition> loaded = registry.load(dir.toString());

        assertEquals(List.of("fromLines", "b", "c"), loaded.stream().map(ScenarioDefinition::name).toList());
    }

    @Test
    void aDirectoryWithoutScenariosFails() throws IOException {
        write("notes.txt", "not a scenario");

        DsatException e = assertThrows(DsatException.class, () -> registry.load(dir.toString()));

        assertTrue(e.getMessage().contains("No scenarios found in directory"), e.getMessage());
    }

    @Test
    void aFailingSourceIsReportedWithTheInputAndTheType() throws IOException {
        Path file = write("bad.json", "{\"name\":\"n\",\"oops\":1}");

        DsatException e = assertThrows(DsatException.class, () -> registry.load(file.toString()));

        assertTrue(e.getMessage().contains("bad.json"), e.getMessage());
        assertTrue(e.getMessage().contains("(json)"), e.getMessage());
        assertTrue(e.getMessage().contains("unknown property 'oops'"), e.getMessage());
    }

}
