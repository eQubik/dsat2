package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.ElementData;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.legacy.StatusMessage;
import com.equbik.dsat.restassured.actions.HTTPMethods;
import com.equbik.dsat.api.Status;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class TakeActionRestAssured {

    private final Element element;
    private final ScenarioContext context;
    private final Map<String, String> additionalMessage = new LinkedHashMap<>();

    public TakeActionRestAssured(Element element) {
        this(element, null);
    }

    //The context receives the id a POST returns, for the elements that name this one as related
    public TakeActionRestAssured(Element element, ScenarioContext context) {
        this.element = element;
        this.context = context;
    }

    public ActionResult takeAction(HTTPMethods method, RequestSpecification request, String marker, String actionName) {
        ActionResult result = new ActionResult();
        StatusMessage statusMessage;
        ValidatableResponse validatableResponse;
        try {
            ExpectedStatus expected = ExpectedStatus.of(element.attribute(ExpectedStatus.ATTRIBUTE).orElse(null));
            Response response = sendRequest(method, request, marker);
            validatableResponse = response.then();
            Map<String, String> data = ResponseVerify.responseData(additionalMessage, validatableResponse);
            if (!expected.accepts(response.getStatusCode())) {
                additionalMessage.put("failure", "HTTP status " + response.getStatusCode() + " is not what the element expects ("
                        + expected.describe() + ")");
                statusMessage = new StatusMessage(Status.Failed, element, actionName, additionalMessage);
                return result.additional(Status.Failed, statusMessage.getStatusMessage().trim(), content(validatableResponse));
            }
            if (method.equals(HTTPMethods.POST)) {
                storeId(response);
            }
            statusMessage = new StatusMessage(Status.Success, element, actionName, data);
            return result.additional(Status.Success, statusMessage.getStatusMessage().trim(), content(validatableResponse));
        } catch (Exception e) {
            additionalMessage.put("failure", e.getMessage());
            statusMessage = new StatusMessage(Status.Failed, element, actionName, additionalMessage);
            return result.standard(Status.Failed, statusMessage.getStatusMessage().trim());
        }
    }

    private Map<String, String> content(ValidatableResponse validatableResponse) {
        return ResponseContent.of(validatableResponse);
    }

    // A response without an integer id (no body, not JSON, another shape) is fine: nothing is stored for it
    private void storeId(Response response) {
        if (context == null) {
            return;
        }
        try {
            Object id = response.body().jsonPath().get("id");
            if (id instanceof Integer number) {
                context.put(ElementData.key(element.getId(), ElementData.ID), number);
            }
        } catch (RuntimeException e) {
            // Not JSON: there is no id to store
        }
    }

    private Response sendRequest(HTTPMethods method, RequestSpecification request, String marker) {
        if (method.equals(HTTPMethods.GET)) {
            return request.get(marker);
        } else if (method.equals(HTTPMethods.POST)) {
            return request.post(marker);
        } else if (method.equals(HTTPMethods.PUT)) {
            return request.put(marker);
        } else if (method.equals(HTTPMethods.DELETE)) {
            return request.delete(marker);
        } else {
            throw new RuntimeException("Wrong HTTP Method provided");
        }
    }

}
