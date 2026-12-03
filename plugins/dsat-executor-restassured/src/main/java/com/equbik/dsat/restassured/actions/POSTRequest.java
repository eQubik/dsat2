package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.ScenarioContext;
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

public class POSTRequest extends TakeActionRestAssured implements TakeAction {

    private final Element element;

    public POSTRequest(Execution execution, Element element, ScenarioContext context) {
        super(element, context);
        this.element = element;
    }

    @Override
    public ActionResult takeAction() {
        RequestSpecification request = RestAssured.given()
                .contentType(ContentType.JSON)
                .body(element.getCode());
        return takeAction(HTTPMethods.POST, request, element.getMarker(), this.getClass().getSimpleName());
    }

}
