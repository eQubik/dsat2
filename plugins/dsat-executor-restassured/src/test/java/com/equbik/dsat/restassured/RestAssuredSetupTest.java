package com.equbik.dsat.restassured;

import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * RestAssured keeps its settings in statics: a session must not leave its base URI, timeouts or headers behind.
 **/
class RestAssuredSetupTest {

    private static final String DEFAULT_BASE_URI = "http://localhost";

    @AfterEach
    void reset() {
        RestAssured.reset();
    }

    @Test
    void closeRemovesTheHeadersTheTimeoutsAndTheBaseUri() {
        RestAssuredSetup setup = new RestAssuredSetup("http://one:8080", 1000L, 1000L);
        RestAssured.requestSpecification = new RequestSpecBuilder().addHeader("X-Token", "secret-of-one").build();

        setup.close();

        assertNull(RestAssured.requestSpecification);
        assertEquals(DEFAULT_BASE_URI, RestAssured.baseURI);
        assertEquals(io.restassured.config.RestAssuredConfig.config().getHttpClientConfig().params(),
                RestAssured.config().getHttpClientConfig().params());
    }

    @Test
    void aNewSessionStartsFromTheDefaultsEvenWhenTheEarlierOneWasNotClosed() {
        new RestAssuredSetup("http://one:8080", 1000L, 1000L);
        RestAssured.requestSpecification = new RequestSpecBuilder().addHeader("X-Token", "secret-of-one").build();

        new RestAssuredSetup("http://two:8080", null, null);

        assertNull(RestAssured.requestSpecification);
        assertEquals("http://two:8080", RestAssured.baseURI);
        assertEquals(io.restassured.config.RestAssuredConfig.config().getHttpClientConfig().params(),
                RestAssured.config().getHttpClientConfig().params());
    }
}
