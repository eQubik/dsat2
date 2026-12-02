package com.equbik.framework.behavior.restassured;

import com.equbik.dsat.api.ActionContext;
import com.equbik.dsat.api.ExecutionInfo;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.models.element_model.Element;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RestActionsPrepareTest {

    private final RestActions actions = new RestActions();
    private final ScenarioContext scenario = new DefaultScenarioContext(new DefaultSuiteContext());

    private Element prepare(String action, String marker, String value, String related) {
        Element element = new Element(2, "scn", "st", "e", marker, action, "", value, related);
        ActionContext context = new ActionContext() {
            public Element element() {
                return element;
            }

            public <S extends ExecutorSession> S session(Class<S> type) {
                throw new UnsupportedOperationException();
            }

            public ScenarioContext scenario() {
                return scenario;
            }

            public Map<String, String> variables() {
                return Map.of();
            }

            public ExecutionInfo info() {
                throw new UnsupportedOperationException();
            }

            public <T> Optional<T> service(Class<T> type) {
                return Optional.empty();
            }
        };
        return actions.prepare(element, context);
    }

    @Test
    void relatedElementIdIsAppendedToTheMarker() {
        scenario.put("element.11.id", 42);

        for (String action : new String[]{"GETRequest", "PUTRequest", "DELETERequest"}) {
            assertEquals("/api/users/42", prepare(action, "/api/users", "", "11").getMarker(), action);
        }
    }

    @Test
    void relatedElementWithoutAnIdLeavesTheMarkerAlone() {
        assertEquals("/api/users", prepare("GETRequest", "/api/users", "", "11").getMarker());
    }

    @Test
    void csvEmptyRelatedElementFindsNothing() {
        scenario.put("element.11.id", 42);

        assertEquals("/api/users", prepare("GETRequest", "/api/users", "", "").getMarker());
    }

    @Test
    void valueIsAppendedWhenThereIsNoRelatedElement() {
        for (String action : new String[]{"GETRequest", "PUTRequest", "DELETERequest"}) {
            assertEquals("/api/users/7", prepare(action, "/api/users", "7", null).getMarker(), action);
        }
    }

    @Test
    void emptyValueAppendsNothing() {
        assertEquals("/api/users", prepare("GETRequest", "/api/users", "", null).getMarker());
        assertEquals("/api/users", prepare("GETRequest", "/api/users", null, null).getMarker());
    }

    @Test
    void postAndGlobalHeaderNeverAppendTheValue() {
        assertEquals("/api/users", prepare("POSTRequest", "/api/users", "7", null).getMarker());
        assertEquals("/api/users", prepare("SetGlobalHeader", "/api/users", "7", null).getMarker());
    }

    @Test
    void globalHeaderTakesTheValueStoredByTheRelatedElement() {
        scenario.put("element.5.value", "token");

        Element element = prepare("SetGlobalHeader", "Authorization", "old", "5");

        assertEquals("token", element.getValue());
        assertEquals("Authorization", element.getMarker());
    }

}
