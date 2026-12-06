package com.equbik.dsat.core.adapters;

import com.equbik.dsat.testing.ExampleFiles;
import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ElementSourcePlugin;
import com.equbik.dsat.api.AdapterConfigException;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.core.services.JSONParser;
import com.equbik.dsat.testing.BuiltIns;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ElementSourceRegistryTest {

    @TempDir
    Path tmp;

    private static Environment env(String adapterJson) {
        return JSONParser.parseEnvironment("{\"executor\": {}, \"adapter\": " + adapterJson + "}");
    }

    private static List<Element> read(ElementSourceRegistry registry, Environment environment) {
        try (ElementSource source = registry.open(environment)) {
            return source.load();
        }
    }

    private String createDb(String table) throws SQLException {
        String path = tmp.resolve("elements.db").toString().replace("\\", "/");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + path); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE " + table + " (id INTEGER, scenario TEXT, step TEXT, name TEXT, marker TEXT, "
                    + "action_type TEXT, code TEXT, value TEXT, related_element TEXT)");
            s.execute("INSERT INTO " + table + " VALUES (1, 'sc', 'st', 'open', '//a', 'ClickElement', 'c', 'v', '2')");
            s.execute("INSERT INTO " + table + " VALUES (2, 'sc', 'st', 'type', '//b', 'SendKeys', NULL, '$Q', NULL)");
        }
        return path;
    }

    @Test
    void csvTypeReadsTheExampleFile() {
        Environment environment = JSONParser.parseEnvironment(ExampleFiles.read("env.json"));
        ((ObjectNode) environment.getAdapter().getRaw()).put("adapter_path", ExampleFiles.path("elements.csv").toString());

        List<Element> elements = read(BuiltIns.elementSources(), environment);

        assertEquals(11, elements.size());
        assertEquals("open_search", elements.get(0).getName());
    }

    @Test
    void typeIsMatchedIgnoringCase() {
        List<Element> elements =         read(BuiltIns.elementSources(), env(
                "{\"adapter\": \"CSV\", \"adapter_path\": \"" + ExampleFiles.path("elements.csv").toString().replace("\\", "/") + "\"}"));

        assertEquals(11, elements.size());
    }

    @Test
    void dbTypeReadsTheDefaultTable() throws SQLException {
        String path = createDb("auto_elements");

        List<Element> elements = read(BuiltIns.elementSources(), env("{\"adapter\": \"db\", \"adapter_path\": \"" + path + "\"}"));

        assertEquals(2, elements.size());
        Element first = elements.get(0);
        assertEquals(1, first.getId());
        assertEquals("sc", first.getScenario());
        assertEquals("open", first.getName());
        assertEquals("ClickElement", first.getActionType());
        assertEquals("c", first.getCode());
        assertEquals("2", first.getRelatedElement());
        assertNull(elements.get(1).getCode());
        assertNull(elements.get(1).getRelatedElement());
        assertTrue(first.getAttributes().isEmpty());
    }

    @Test
    void dbTypeReadsTheOptionalAttributesColumn() throws SQLException {
        String path = createDb("auto_elements");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + path); Statement s = c.createStatement()) {
            s.execute("ALTER TABLE auto_elements ADD COLUMN attributes TEXT");
            s.execute("UPDATE auto_elements SET attributes = 'expected=200; ignoreCase=true' WHERE id = 1");
        }

        List<Element> elements = read(BuiltIns.elementSources(), env("{\"adapter\": \"db\", \"adapter_path\": \"" + path + "\"}"));

        assertEquals(List.of("expected", "ignoreCase"), List.copyOf(elements.get(0).getAttributes().keySet()));
        assertEquals("200", elements.get(0).attribute("expected").orElseThrow());
        assertTrue(elements.get(1).getAttributes().isEmpty());
    }

    @Test
    void dbTypeRejectsInvalidAttributesNamingTheElement() throws SQLException {
        String path = createDb("auto_elements");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + path); Statement s = c.createStatement()) {
            s.execute("ALTER TABLE auto_elements ADD COLUMN attributes TEXT");
            s.execute("UPDATE auto_elements SET attributes = 'k=1;k=2' WHERE id = 2");
        }

        com.equbik.dsat.api.AdapterException e = assertThrows(com.equbik.dsat.api.AdapterException.class,
                () -> read(BuiltIns.elementSources(), env("{\"adapter\": \"db\", \"adapter_path\": \"" + path + "\"}")));

        assertTrue(e.getMessage().contains("element id 2") && e.getMessage().contains("'k'"), e.getMessage());
    }

    @Test
    void dbTypeReadsTheConfiguredTable() throws SQLException {
        String path = createDb("my_elements");

        List<Element> elements =         read(BuiltIns.elementSources(),
                env("{\"adapter\": \"db\", \"adapter_path\": \"" + path + "\", \"table\": \"my_elements\"}"));

        assertEquals(2, elements.size());
    }

    @Test
    void aMissingSectionTypeOrPathFailsWithAConfigException() {
        ElementSourceRegistry registry = BuiltIns.elementSources();

        assertThrows(AdapterConfigException.class, () -> registry.open(JSONParser.parseEnvironment("{\"executor\": {}}")));
        assertThrows(AdapterConfigException.class, () -> registry.open(env("{\"adapter_path\": \"x.csv\"}")));
        assertThrows(AdapterConfigException.class, () -> registry.open(env("{\"adapter\": \"csv\"}")));
        assertThrows(AdapterConfigException.class, () -> registry.open(env("{\"adapter\": \"db\"}")));
    }

    @Test
    void anUnknownTypeListsTheKnownOnes() {
        AdapterConfigException e = assertThrows(AdapterConfigException.class,
                () -> BuiltIns.elementSources().open(env("{\"adapter\": \"excel\", \"adapter_path\": \"x\"}")));

        assertTrue(e.getMessage().contains("'excel'"), e.getMessage());
        assertTrue(e.getMessage().contains("[csv, db]"), e.getMessage());
    }

    @Test
    void unknownPropertiesOfTheSectionAreRejected() {
        AdapterConfigException e = assertThrows(AdapterConfigException.class,
                () -> BuiltIns.elementSources().open(env("{\"adapter\": \"csv\", \"adapter_path\": \"x\", \"tabel\": \"t\"}")));

        assertTrue(e.getMessage().contains("not valid"), e.getMessage());
    }

    @Test
    void aSourceOfAnotherTypeNeedsNoChangeInCore() {
        AtomicBoolean closed = new AtomicBoolean();
        ElementSourcePlugin memory = new ElementSourcePlugin() {
            @Override
            public String type() {
                return "memory";
            }

            @Override
            public ElementSource open(com.equbik.dsat.api.SourceConfig config) {
                String name = config.as(java.util.Map.class).get("name").toString();
                return new ElementSource() {
                    @Override
                    public List<Element> load() {
                        return List.of(new Element(1, "s", "st", name, "m", "ClickElement", "", "", ""));
                    }

                    @Override
                    public void close() {
                        closed.set(true);
                    }
                };
            }
        };
        ElementSourceRegistry registry = new ElementSourceRegistry();
        registry.register(memory);

        List<Element> elements = read(registry, env("{\"adapter\": \"memory\", \"name\": \"custom\"}"));

        assertEquals("custom", elements.get(0).getName());
        assertTrue(closed.get());
    }

    @Test
    void registeringATypeTwiceFails() {
        ElementSourceRegistry registry = BuiltIns.elementSources();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> registry.register(new com.equbik.dsat.core.adapters.csv.CsvElementSourcePlugin()));

        assertTrue(e.getMessage().contains("'csv'") && e.getMessage().contains("CsvElementSourcePlugin"), e.getMessage());
    }

}
