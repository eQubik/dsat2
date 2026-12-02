package com.equbik.framework.behavior.restassured;

import io.restassured.response.ValidatableResponse;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

final class ResponseContent {

    /*
     * ResponseContent class adds the RestAssured Response information to the ActionResult
     */

    private ResponseContent() {
    }

    static Map<String, String> of(ValidatableResponse validatableResponse) {
        Map<String, String> content = new LinkedHashMap<>();
        content.put("content_type", validatableResponse.extract().contentType());
        content.put("headers", validatableResponse.extract().headers().toString());
        content.put("cookies", validatableResponse.extract().cookies().toString());
        return content;
    }

}
