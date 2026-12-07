package com.equbik.dsat.core.adapters;

import com.equbik.dsat.testing.ExampleFiles;
import com.equbik.dsat.core.adapters.csv.CsvElementSource;
import com.equbik.dsat.api.AdapterException;
import com.equbik.dsat.api.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Characterisation of the CSV element source, plus its optional trailing "attributes" column.
 **/
class ElementLoadingTest {

    private static final String HEADER = "id,scenario,step,name,marker,action_type,code,value,related_element\n";

    @TempDir
    Path tmp;

    private List<Element> load(String csvBody) throws IOException {
        Path file = tmp.resolve("elements.csv");
        Files.writeString(file, HEADER + csvBody);
        return new CsvElementSource(file.toString()).load();
    }

    private static List<Element> loadExample() {
        return new CsvElementSource(ExampleFiles.path("elements.csv").toString()).load();
    }

    @Test
    void csvLoadingMapsEveryPositionalColumn() {
        List<Element> elements = loadExample();

        assertEquals(11, elements.size());
        Element typeQuery = elements.get(1);
        assertEquals(2, typeQuery.getId());
        assertEquals("example_ui", typeQuery.getScenario());
        assertEquals("search", typeQuery.getStep());
        assertEquals("type_query", typeQuery.getName());
        assertEquals("//input[@name='q']", typeQuery.getMarker());
        assertEquals("SendKeys", typeQuery.getActionType());
        assertEquals("$QUERY", typeQuery.getValue());
    }

    @Test
    void csvLoadingKeepsQuotedJsonBodyInCode() {
        Element create = loadExample().get(6);

        assertEquals("create_user", create.getName());
        assertEquals("{\"username\": \"$USERNAME\"}", create.getCode());
        assertEquals("POSTRequest", create.getActionType());
    }

    @Test
    void csvLoadingKeepsMultiLineCode() throws IOException {
        List<Element> elements = load("1,s,st,e,/p,119,\"{\n  \"\"a\"\": 1\n}\",,\n");

        assertEquals("{\n  \"a\": 1\n}", elements.get(0).getCode());
    }

    @Test
    void emptyFieldsAreEmptyStringsNotNull() {
        List<Element> elements = loadExample();

        Element first = elements.get(0);
        assertEquals("", first.getCode());
        assertEquals("", first.getValue());
        assertEquals("", first.getRelatedElement());
        assertEquals("11", elements.get(7).getRelatedElement());
    }

    @Test
    void actionNamesAreStoredAsWritten() throws IOException {
        List<Element> elements = load("""
                1,s,st,a,m,ClickElement,,,
                2,s,st,b,m,GETRequest,,,
                3,s,st,c,m,SetGlobalHeader,,,
                """);

        assertEquals(List.of("ClickElement", "GETRequest", "SetGlobalHeader"),
                elements.stream().map(Element::getActionType).toList());
    }

    @Test
    void unknownNamesAndNumericCodesAreNotValidatedWhileLoading() throws IOException {
        List<Element> elements = load("1,s,st,a,m,999,,,\n2,s,st,b,m,NoSuchAction,,,\n");

        assertEquals(List.of("999", "NoSuchAction"), elements.stream().map(Element::getActionType).toList());
    }

    @Test
    void missingFileIsAnAdapterException() {
        CsvElementSource missing = new CsvElementSource(tmp.resolve("nope.csv").toString());

        assertThrows(AdapterException.class, missing::load);
    }

    @Test
    void anInvalidRowIsAnAdapterExceptionNamingTheFileAndTheRecord() throws IOException {
        AdapterException notNumber = assertThrows(AdapterException.class,
                () -> load("1,s,st,a,m,ClickElement,,,\nx,s,st,a,m,ClickElement,,,\n"));
        AdapterException tooShort = assertThrows(AdapterException.class, () -> load("1,s,st,a\n"));

        assertTrue(notNumber.getMessage().contains("record 2") && notNumber.getMessage().contains("elements.csv")
                && notNumber.getMessage().contains("'x'"), notNumber.getMessage());
        assertTrue(tooShort.getMessage().contains("record 1") && tooShort.getMessage().contains("4 columns"),
                tooShort.getMessage());
    }

    @Test
    void rowsWithoutTheAttributesColumnHaveNoAttributes() {
        assertTrue(loadExample().stream().allMatch(e -> e.getAttributes().isEmpty()));
    }

    @Test
    void attributesColumnIsReadAsKeyValuePairsInOrder() throws IOException {
        List<Element> elements = load("1,s,st,a,m,ClickElement,,,,expected=200;ignoreCase=true\n");

        Map<String, String> attributes = elements.get(0).getAttributes();
        assertEquals(List.of("expected", "ignoreCase"), List.copyOf(attributes.keySet()));
        assertEquals("200", elements.get(0).attribute("expected").orElseThrow());
        assertEquals("true", elements.get(0).attribute("ignoreCase").orElseThrow());
    }

    @Test
    void attributesColumnIsOptionalPerRow() throws IOException {
        List<Element> elements = load("1,s,st,a,m,ClickElement,,,,k=v\n2,s,st,b,m,ClickElement,,,\n3,s,st,c,m,ClickElement,,,,\n");

        assertEquals(Map.of("k", "v"), elements.get(0).getAttributes());
        assertTrue(elements.get(1).getAttributes().isEmpty());
        assertTrue(elements.get(2).getAttributes().isEmpty());
    }

    @Test
    void attributeValueKeepsEqualsSignsAndSpacesAndTheKeyIsTrimmed() throws IOException {
        List<Element> elements = load("1,s,st,a,m,ClickElement,,,,\" key = a=b c ;;other=\"\n");

        assertEquals(" a=b c ", elements.get(0).getAttributes().get("key"));
        assertEquals("", elements.get(0).getAttributes().get("other"));
        assertEquals(2, elements.get(0).getAttributes().size());
    }

    @Test
    void attributesWithoutAKeyOrADuplicateKeyFailNamingTheElement() throws IOException {
        AdapterException noEquals = assertThrows(AdapterException.class, () -> load("7,s,st,a,m,ClickElement,,,,justtext\n"));
        AdapterException noKey = assertThrows(AdapterException.class, () -> load("8,s,st,a,m,ClickElement,,,,=v\n"));
        AdapterException twice = assertThrows(AdapterException.class, () -> load("9,s,st,a,m,ClickElement,,,,k=1;k=2\n"));

        assertTrue(noEquals.getMessage().contains("element id 7") && noEquals.getMessage().contains("justtext"));
        assertTrue(noKey.getMessage().contains("element id 8"));
        assertTrue(twice.getMessage().contains("element id 9") && twice.getMessage().contains("'k'"));
    }

}
