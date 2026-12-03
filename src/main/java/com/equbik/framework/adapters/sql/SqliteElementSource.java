package com.equbik.framework.adapters.sql;

import com.equbik.dsat.api.ElementSource;
import com.equbik.framework.adapters.exceptions.AdapterException;
import com.equbik.framework.models.element_model.Element;
import com.equbik.framework.services.dictionaries.Fields;

import java.sql.*;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class SqliteElementSource implements ElementSource {

    /*
     * SqliteElementSource class reads the Elements' list from a SQLite table
     */

    private static final Logger logger = Logger.getLogger(SqliteElementSource.class.getName());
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
            elementsList.add(element);
        }
        return elementsList;
    }

}
