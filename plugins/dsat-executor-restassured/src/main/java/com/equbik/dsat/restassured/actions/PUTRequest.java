package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.restassured.actions.HTTPMethods;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class PUTRequest extends TakeActionRestAssured implements TakeAction {

    private final Element element;

    public PUTRequest(Execution execution, Element element) {
        super(element);
        this.element = element;
    }

    @Override
    public ActionResult takeAction() {
        RequestSpecification request = RestAssured.given()
                .contentType(ContentType.JSON)
                .body(element.getCode());
        return takeAction(HTTPMethods.PUT, request, element.getMarker(), this.getClass().getSimpleName());
    }

}
