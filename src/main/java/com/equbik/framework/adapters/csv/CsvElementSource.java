package com.equbik.framework.adapters.csv;

import com.equbik.dsat.api.ElementSource;
import com.equbik.framework.adapters.exceptions.AdapterException;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.services.dictionaries.Fields;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class CsvElementSource implements ElementSource {

    /*
     * CsvElementSource class reads the Elements' list from a CSV file. Columns are positional; the optional last
     * column "attributes" holds key=value pairs separated by ';'
     */

    private static final Logger logger = Logger.getLogger(CsvElementSource.class.getName());
    private static final int ATTRIBUTES_COLUMN = 9;
    private final String csvFile;
    private final String[] HEADERS = {
            Fields.id.toString(),
            Fields.scenario.toString(),
            Fields.step.toString(),
            Fields.name.toString(),
            Fields.marker.toString(),
            Fields.action_type.toString(),
            Fields.code.toString(),
            Fields.value.toString(),
            Fields.related_element.toString(),
            "attributes"
    };

    public CsvElementSource(String csvFile) {
        this.csvFile = csvFile;
    }

    @Override
    public List<Element> load() {
        List<Element> elementsList = new ArrayList<>();
        try (Reader reader = new FileReader(csvFile, StandardCharsets.UTF_8);
             CSVParser csvParser = new CSVParser(reader, getFormat())) {
            for (CSVRecord csvRecord : csvParser) {
                Integer id = Integer.parseInt(csvRecord.get(0));
                String scenario = csvRecord.get(1);
                String step = csvRecord.get(2);
                String name = csvRecord.get(3);
                String marker = csvRecord.get(4);
                String code = csvRecord.get(6);
                String value = csvRecord.get(7);
                String relatedElement = csvRecord.get(8);
                String actionType = csvRecord.get(5);

                Element element = new Element(id, scenario, step, name, marker, actionType, code, value, relatedElement);
                if (csvRecord.isSet(ATTRIBUTES_COLUMN)) {
                    element.setAttributes(parseAttributes(csvRecord.get(ATTRIBUTES_COLUMN), id));
                }
                elementsList.add(element);
            }
            return elementsList;
        } catch (IOException e) {
            logger.warning("CSV Mapping skipped due to: " + e.getMessage());
            throw new AdapterException("CSV Mapping skipped due to: " + e.getMessage());
        }
    }

    // "key=value;key2=value2": the key is trimmed, the value is kept as written and may contain '='
    private Map<String, String> parseAttributes(String text, Integer elementId) {
        Map<String, String> attributes = new LinkedHashMap<>();
        for (String pair : text.split(";")) {
            if (pair.isBlank()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String key = separator < 0 ? "" : pair.substring(0, separator).trim();
            if (key.isEmpty()) {
                throw invalidAttributes(elementId, "'" + pair + "' is not key=value");
            }
            if (attributes.put(key, pair.substring(separator + 1)) != null) {
                throw invalidAttributes(elementId, "attribute '" + key + "' is given twice");
            }
        }
        return attributes;
    }

    private AdapterException invalidAttributes(Integer elementId, String reason) {
        String message = "CSV Mapping skipped due to: element id " + elementId + " in " + csvFile
                + ": invalid attributes, " + reason;
        logger.warning(message);
        return new AdapterException(message);
    }

    private CSVFormat getFormat() {
        return CSVFormat.DEFAULT.builder()
                .setHeader(HEADERS)
                .setSkipHeaderRecord(true)
                .build();
    }

}
