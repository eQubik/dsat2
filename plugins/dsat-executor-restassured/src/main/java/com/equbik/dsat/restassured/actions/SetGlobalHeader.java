package com.equbik.dsat.restassured.actions;

import com.equbik.dsat.api.legacy.TakeAction;
import com.equbik.dsat.api.legacy.Execution;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.api.results.ActionResult;
import com.equbik.dsat.api.legacy.StatusMessage;
import com.equbik.dsat.api.Status;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.Header;
import io.restassured.specification.SpecificationQuerier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class SetGlobalHeader implements TakeAction {

    private final Element element;
    private final Map<String, String> additionalMessage = new LinkedHashMap<>();

    public SetGlobalHeader(Execution execution, Element element) {
        this.element = element;
    }

    @Override
    public ActionResult takeAction() {
        ActionResult result = new ActionResult();
        StatusMessage statusMessage;
        try {
            // Headers set earlier stay; setting a header again replaces its value (B12)
            RequestSpecBuilder requestSpecBuilder = new RequestSpecBuilder();
            if (RestAssured.requestSpecification != null) {
                for (Header header : SpecificationQuerier.query(RestAssured.requestSpecification).getHeaders()) {
                    if (!header.getName().equalsIgnoreCase(element.getMarker())) {
                        requestSpecBuilder.addHeader(header.getName(), header.getValue());
                    }
                }
            }
            requestSpecBuilder.addHeader(element.getMarker(), element.getValue());
            RestAssured.requestSpecification = requestSpecBuilder.build();
            statusMessage = new StatusMessage(Status.Success, element, this.getClass().getSimpleName());
            return result.standard(Status.Success, statusMessage.getStatusMessage().trim());
        } catch (Exception e) {
            additionalMessage.put("error", e.getMessage());
            statusMessage = new StatusMessage(Status.Failed, element, this.getClass().getSimpleName(), additionalMessage);
            return result.standard(Status.Failed, statusMessage.getStatusMessage().trim());
        }
    }

}
