package com.equbik.dsat.core.executors;

import com.equbik.dsat.restassured.RestAssuredSetup;
import com.equbik.dsat.api.ExecutorException;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.core.services.JSONParser;
import com.equbik.dsat.testing.BuiltIns;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The built-in plug-ins bind and check their raw entry before they touch a browser or the global RestAssured state.
 **/
class BuiltInExecutorPluginsTest {

    private final ExecutorRegistry registry = BuiltIns.executors();

    @AfterEach
    void resetRestAssured() {
        io.restassured.RestAssured.reset();
    }

    private static Environment environment(String name, String entry) {
        return JSONParser.parseEnvironment("{\"executor\": {\"" + name + "\": " + entry + "}}");
    }

    private ExecutorException rejected(String name, String entry) {
        return assertThrows(ExecutorException.class, () -> registry.open(environment(name, entry), name, null));
    }

    @Test
    void restAssuredTimeoutsAreAppliedAsIntegers() {
        var session = registry.open(environment("api", "{\"type\": \"restassured\", \"base_url\": \"http://localhost:1\","
                + "\"socket_timeout\": 5000, \"connection_timeout\": 6000}"), "api", null);

        assertInstanceOf(RestAssuredSetup.class, session);
        assertEquals("http://localhost:1", io.restassured.RestAssured.baseURI);
        var params = io.restassured.RestAssured.config().getHttpClientConfig().params();
        assertEquals(5000, params.get("http.socket.timeout"));
        assertEquals(6000, params.get("http.connection.timeout"));
    }

    @Test
    void restAssuredWorksWithoutTimeouts() {
        registry.open(environment("api", "{\"type\": \"restassured\", \"base_url\": \"http://localhost:2\"}"), "api", null);

        assertEquals("http://localhost:2", io.restassured.RestAssured.baseURI);
        assertNull(io.restassured.RestAssured.config().getHttpClientConfig().params().get("http.socket.timeout"));
    }

    @Test
    void restAssuredNeedsABaseUrl() {
        assertTrue(rejected("api", "{\"type\": \"restassured\"}").getMessage().contains("Base url"));
    }

    @Test
    void restAssuredRejectsAnUnknownProperty() {
        assertTrue(rejected("api", "{\"type\": \"restassured\", \"base_url\": \"http://x\", \"base_uri\": \"y\"}")
                .getMessage().contains("not valid"));
    }

    @Test
    void localSeleniumNeedsADriver() {
        assertTrue(rejected("s", "{\"type\": \"selenium\", \"wait\": \"5\", \"resource_url\": \"http://x\"}")
                .getMessage().contains("Driver path"));
    }

    @Test
    void localChromeNeedsAChromiumPath() {
        assertTrue(rejected("s", "{\"type\": \"selenium\", \"driver\": \"drivers/chromedriver.exe\", \"wait\": \"5\","
                + "\"resource_url\": \"http://x\"}").getMessage().contains("Chromium path"));
    }

    @Test
    void seleniumWaitMustBeANumber() {
        assertTrue(rejected("s", "{\"type\": \"selenium\", \"driver\": \"d\", \"wait\": \"soon\", \"resource_url\": \"http://x\"}")
                .getMessage().contains("number"));
    }

    @Test
    void seleniumNeedsAWait() {
        assertTrue(rejected("s", "{\"type\": \"selenium\", \"driver\": \"d\", \"resource_url\": \"http://x\"}")
                .getMessage().contains("Wait"));
    }

    @Test
    void seleniumNeedsAResourceUrl() {
        assertTrue(rejected("s", "{\"type\": \"selenium\", \"driver\": \"d\", \"wait\": \"5\"}")
                .getMessage().contains("Resource url"));
    }

    @Test
    void remoteSeleniumNeedsAHubHostAndPort() {
        assertTrue(rejected("g", "{\"type\": \"selenium\", \"remote\": true, \"wait\": \"5\", \"resource_url\": \"http://x\"}")
                .getMessage().contains("hostname"));
        assertTrue(rejected("g", "{\"type\": \"selenium\", \"remote\": true, \"host_name\": \"hub\", \"wait\": \"5\","
                + "\"resource_url\": \"http://x\"}").getMessage().contains("port"));
    }

}
