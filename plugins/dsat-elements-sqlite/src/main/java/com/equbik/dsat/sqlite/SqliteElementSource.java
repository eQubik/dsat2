package com.equbik.dsat.sqlite;

import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.AdapterException;
import com.equbik.dsat.api.AttributesFormat;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.Fields;

import java.sql.*;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class SqliteElementSource implements ElementSource {

    /*
     * SqliteElementSource class reads the Elements' list from a SQLite table
     */

    private static final Logger logger = Logger.getLogger(SqliteElementSource.class.getName());
    private static final String ATTRIBUTES_COLUMN = "attributes";
    private final String jdbcURL;
    private final String tableName;

    public SqliteElementSource(String jdbcURL, String tableName){
        this.jdbcURL = jdbcURL;
        this.tableName = tableName;
    }

    @Override
    public List<Element> load(){
        try (Connection connection = DriverManager.getConnection(jdbcURL);
             PreparedStatement preparedStatement = connection.prepareStatement("SELECT * FROM " + tableName);
             ResultSet resultSet = preparedStatement.executeQuery()) {
            return getElementsListFromDB(resultSet);
        } catch (SQLException e) {
            logger.warning("SQLite Mapping skipped due to: " + e.getMessage());
            throw new AdapterException("SQLite Mapping skipped due to: " + e.getMessage());
        }
    }

    private List<Element> getElementsListFromDB(ResultSet resultSet) throws SQLException{
        boolean hasAttributes = hasColumn(resultSet.getMetaData(), ATTRIBUTES_COLUMN);
        List<Element> elementsList = new LinkedList<>();
        while (resultSet.next()) {
            Element element = new Element();
            element.setId(resultSet.getInt(Fields.id.toString()));
            element.setScenario(resultSet.getString(Fields.scenario.toString()));
            element.setStep(resultSet.getString(Fields.step.toString()));
            element.setName(resultSet.getString(Fields.name.toString()));
            element.setMarker(resultSet.getString(Fields.marker.toString()));
            element.setActionType(resultSet.getString(Fields.action_type.toString()));
            element.setCode(resultSet.getString(Fields.code.toString()));
            element.setValue(resultSet.getString(Fields.value.toString()));
            element.setRelatedElement(resultSet.getString(Fields.related_element.toString()));
            if (hasAttributes) {
                element.setAttributes(parseAttributes(resultSet.getString(ATTRIBUTES_COLUMN), element.getId()));
            }
            elementsList.add(element);
        }
        return elementsList;
    }

    // The optional column "attributes" holds key=value pairs separated by ';', as in the CSV source
    private static boolean hasColumn(ResultSetMetaData metaData, String column) throws SQLException {
        for (int i = 1; i <= metaData.getColumnCount(); i++) {
            if (column.equalsIgnoreCase(metaData.getColumnLabel(i))) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> parseAttributes(String text, Integer elementId) {
        try {
            return AttributesFormat.parse(text);
        } catch (IllegalArgumentException e) {
            String message = "SQLite Mapping skipped due to: element id " + elementId + " in table " + tableName
                    + ": invalid attributes, " + e.getMessage();
            logger.warning(message);
            throw new AdapterException(message);
        }
    }

}
