package com.equbik.dsat.restassured;

import com.equbik.dsat.api.legacy.Execution;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;

import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class RestAssuredSetup implements Execution {

    /*
     * RestAssuredSetup class is used to initialize RestAssured execution with all the necessary settings
     */

    private static final Logger logger = Logger.getLogger(RestAssuredSetup.class.getName());

    public RestAssuredSetup(String baseUrl, Long socketTimeout, Long connectionTimeout){
        // RestAssured keeps its settings in statics: start from the defaults so nothing of an earlier session stays
        io.restassured.RestAssured.reset();
        io.restassured.RestAssured.baseURI = baseUrl;
        logger.info("RestAssured baseURL set to: " + baseUrl);
        setTimeouts(socketTimeout, connectionTimeout);
    }

    @Override
    public String type() {
        return "restassured";
    }

    @Override
    public void close() {
        // the statics (base URI, timeouts, headers set by SetGlobalHeader) must not reach the next scenario
        io.restassured.RestAssured.reset();
    }

    private void setTimeouts(Long socketTimeout, Long connectionTimeout){
        boolean socket = socketTimeout != null && socketTimeout != 0;
        boolean connection = connectionTimeout != null && connectionTimeout != 0;
        if (!socket && !connection) {
            return;
        }
        // HttpClient reads both parameters as Integer; one config holds both, a later one would replace the first
        HttpClientConfig httpClient = HttpClientConfig.httpClientConfig();
        if (socket) {
            httpClient = httpClient.setParam("http.socket.timeout", Math.toIntExact(socketTimeout));
            logger.info("RestAssured socket timeout is set to " + socketTimeout);
        }
        if (connection) {
            httpClient = httpClient.setParam("http.connection.timeout", Math.toIntExact(connectionTimeout));
            logger.info("RestAssured connection timeout is set to " + connectionTimeout);
        }
        io.restassured.RestAssured.config = RestAssuredConfig.config().httpClient(httpClient);
    }

}
