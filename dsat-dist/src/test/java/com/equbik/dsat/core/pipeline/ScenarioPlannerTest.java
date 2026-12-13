package com.equbik.dsat.core.pipeline;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.ValidationException;
import com.equbik.dsat.api.ElementRef;
import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ElementSourcePlugin;
import com.equbik.dsat.api.ExecutorRef;
import com.equbik.dsat.api.InlineElement;
import com.equbik.dsat.api.ScenarioDefinition;
import com.equbik.dsat.api.SourceConfig;
import com.equbik.dsat.api.StepDefinition;
import com.equbik.dsat.api.StepItem;
import com.equbik.dsat.core.adapters.ElementSourceRegistry;
import com.equbik.dsat.api.AdapterConfigException;
import com.equbik.dsat.api.Element;
import com.equbik.dsat.core.models.input_models.Environment;
import com.equbik.dsat.core.services.JSONParser;
import com.equbik.dsat.testing.BuiltIns;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Resolve, bind and validate: executor choice, element lookup (inline dictionary first, element source second),
 * action existence. Every problem is reported at once and before anything is opened.
 **/
class ScenarioPlannerTest {

    private static final String TWO_EXECUTORS =
            "{\"executor\": {\"chrome\": {\"type\": \"selenium\"}, \"api\": {\"type\": \"restassured\"}}, "
                    + "\"adapter\": {\"adapter\": \"mem\"}}";

    private final List<Element> stored = new ArrayList<>();
    private int sourceOpened;

    private ScenarioPlanner planner(String environmentJson) {
        ElementSourceRegistry sources = new ElementSourceRegistry();
        sources.register(new ElementSourcePlugin() {
            @Override
            public String type() {
                return "mem";
            }

            @Override
            public ElementSource open(SourceConfig config) {
                sourceOpened++;
                return () -> stored;
            }
        });
        return new ScenarioPlanner(JSONParser.parseEnvironment(environmentJson),         BuiltIns.executors(), sources,
                        BuiltIns.actions());
    }

    private static Element element(String scenario, String step, String name, String action) {
        return new Element(1, scenario, step, name, "m", action, "", "", "");
    }

    private static InlineElement inline(String name, String action) {
        return new InlineElement(element(null, null, name, action));
    }

    private static StepDefinition step(String name, StepItem... items) {
        return new StepDefinition(name, List.of(items), Map.of());
    }

    private static ScenarioDefinition scenario(String name, String executor, StepDefinition... steps) {
        return new ScenarioDefinition(name, null, new ExecutorRef(executor), null, List.of(steps), null, null, null,
                null);
    }

    private static String problems(ValidationException e) {
        return String.join("\n", e.problems());
    }

    @Test
    void storedElementsAreBoundByNameInTheOrderOfTheStep() {
        stored.add(element("s", "st", "a", "ClickElement"));
        stored.add(element("s", "st", "b", "SendKeys"));

        ExecutableScenario planned = planner(TWO_EXECUTORS).plan(
                List.of(scenario("s", "chrome", step("st", new ElementRef("b"), new ElementRef("a"))))).get(0);

        assertEquals("chrome", planned.executorName());
        assertEquals("selenium", planned.executorType());
        assertEquals(List.of("b", "a"), planned.steps().get(0).elements().stream().map(Element::getName).toList());
    }

    @Test
    void anUnmatchedNameFailsAndNamesScenarioStepAndWhatIsDefined() {
        stored.add(element("s", "st", "a", "ClickElement"));
        stored.add(element("s", "st", "b", "ClickElement"));
        stored.add(element("s", "other", "typo", "ClickElement"));

        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS)
                .plan(List.of(scenario("s", "chrome", step("st", new ElementRef("a"), new ElementRef("typo"))))));

        assertTrue(problems(e).contains("scenario 's'"), problems(e));
        assertTrue(problems(e).contains("step 'st'"), problems(e));
        assertTrue(problems(e).contains("no element named 'typo'"), problems(e));
        assertTrue(problems(e).contains("[a, b]"), problems(e));
    }

    @Test
    void everyProblemIsReportedAtOnce() {
        stored.add(element("s", "one", "a", "ClickElement"));

        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS).plan(List.of(
                scenario("s", "chrome", step("one", new ElementRef("x"), new ElementRef("a")),
                        step("two", new ElementRef("y"))),
                scenario("t", "nope", step("st", new ElementRef("z"))))));

        assertEquals(4, e.problems().size(), problems(e));
        assertTrue(e.getMessage().startsWith("Validation failed, 4 problem(s):"), e.getMessage());
        assertTrue(problems(e).contains("'x'") && problems(e).contains("'y'") && problems(e).contains("'z'"));
        assertTrue(problems(e).contains("executor 'nope' is not defined in the environment file. Defined: [api, chrome]"));
    }

    @Test
    void inlineElementsNeedNoElementSource() {
        ExecutableScenario planned = planner("{\"executor\": {\"api\": {\"type\": \"restassured\"}}}").plan(
                List.of(scenario("s", "api", step("st", inline("get", "GETRequest"))))).get(0);

        assertEquals(0, sourceOpened);
        Element element = planned.steps().get(0).elements().get(0);
        assertEquals("s", element.getScenario());
        assertEquals("st", element.getStep());
    }

    @Test
    void theElementSourceIsOpenedOnlyWhenANameFallsThroughToIt() {
        planner(TWO_EXECUTORS).plan(List.of(scenario("s", "api", step("st", inline("get", "GETRequest")))));
        assertEquals(0, sourceOpened);

        stored.add(element("s", "st", "a", "GETRequest"));
        planner(TWO_EXECUTORS).plan(List.of(scenario("s", "api", step("st", new ElementRef("a")))));
        assertEquals(1, sourceOpened);
    }

    @Test
    void aMissingAdapterFailsOnlyWhenAStoredNameIsNeeded() {
        ScenarioPlanner planner = planner("{\"executor\": {\"api\": {\"type\": \"restassured\"}}}");

        DsatException e = assertThrows(DsatException.class,
                () -> planner.plan(List.of(scenario("s", "api", step("st", new ElementRef("a"))))));
        assertInstanceOf(AdapterConfigException.class, e.getCause());
    }

    @Test
    void anInlineElementWinsOverAStoredOneAndIsACopyOfItsDefinition() {
        stored.add(element("s", "st", "a", "SendKeys"));
        InlineElement inline = inline("a", "ClickElement");

        ExecutableScenario planned = planner(TWO_EXECUTORS).plan(List.of(scenario("s", "chrome",
                step("st", inline, new ElementRef("a"))))).get(0);

        List<Element> elements = planned.steps().get(0).elements();
        assertEquals(List.of("ClickElement", "ClickElement"), elements.stream().map(Element::getActionType).toList());
        assertNotSame(inline.element(), elements.get(0));
        assertNull(inline.element().getScenario(), "the definition stays untouched");
    }

    @Test
    void aNamedInlineElementIsReferencedFromAnyStepOfTheScenario() {
        ScenarioDefinition scenario = new ScenarioDefinition("s", null, new ExecutorRef("api"),
                List.of(inline("shared", "GETRequest")),
                List.of(step("one", inline("own", "GETRequest")),
                        step("two", new ElementRef("own"), new ElementRef("shared"))),
                null, null, null, null);

        ExecutableScenario planned = planner(TWO_EXECUTORS).plan(List.of(scenario)).get(0);

        List<Element> two = planned.steps().get(1).elements();
        assertEquals(List.of("own", "shared"), two.stream().map(Element::getName).toList());
        assertTrue(two.stream().allMatch(e -> "two".equals(e.getStep())));
        assertEquals(0, sourceOpened);
    }

    @Test
    void aNameDefinedTwiceInlineFails() {
        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS).plan(List.of(
                scenario("s", "api", step("one", inline("dup", "GETRequest")), step("two", inline("dup", "GETRequest"))))));

        assertTrue(problems(e).contains("the inline element 'dup' is defined twice"), problems(e));
    }

    @Test
    void anUnknownActionUsesTheNumericHintMessage() {
        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS).plan(List.of(
                scenario("s", "api", step("st", inline("a", "Nope"), inline("b", "5"), inline("c", "ClickElement"),
                        inline("d", null))))));

        assertTrue(problems(e).contains("unknown action 'Nope' for executor 'api' (restassured)"), problems(e));
        assertTrue(problems(e).contains("Numeric action codes are not supported"), problems(e));
        assertTrue(problems(e).contains("'ClickElement' exists for executor 'selenium'"), problems(e));
        assertTrue(problems(e).contains("element 'd' has no action"), problems(e));
    }

    @Test
    void anOmittedExecutorIsTheOnlyOneOfTheEnvironment() {
        ExecutableScenario planned = planner("{\"executor\": {\"api\": {\"type\": \"restassured\"}}}")
                .plan(List.of(scenario("s", null, step("st", inline("a", "GETRequest"))))).get(0);

        assertEquals("api", planned.executorName());
    }

    @Test
    void anOmittedExecutorIsAnErrorWhenSeveralAreDefined() {
        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS)
                .plan(List.of(scenario("s", null, step("st", inline("a", "GETRequest"))))));

        assertTrue(problems(e).contains("names no executor"), problems(e));
        assertTrue(problems(e).contains("[api, chrome]"), problems(e));
    }

    @Test
    void anExecutorWithoutAPluginIsReported() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> planner("{\"executor\": {\"x\": {\"type\": \"appium\"}}}")
                        .plan(List.of(scenario("s", "x", step("st", inline("a", "GETRequest"))))));

        assertTrue(problems(e).contains("type 'appium' with no plug-in"), problems(e));
    }

    @Test
    void nameStepsAndElementsAreRequired() {
        ValidationException e = assertThrows(ValidationException.class, () -> planner(TWO_EXECUTORS).plan(List.of(
                scenario(null, "api", step("st", inline("a", "GETRequest"))),
                scenario("empty", "api"),
                scenario("noElements", "api", step("st")),
                scenario("noStepName", "api", step(null, inline("a", "GETRequest"))))));

        assertTrue(problems(e).contains("has no name"), problems(e));
        assertTrue(problems(e).contains("scenario 'empty' has no steps"), problems(e));
        assertTrue(problems(e).contains("step 'st' has no elements"), problems(e));
        assertTrue(problems(e).contains("has a step without a name"), problems(e));
    }

    @Test
    void variablesOfTheStepAreAppliedOnTopOfTheScenarios() {
        ScenarioDefinition scenario = new ScenarioDefinition("s", null, new ExecutorRef("api"), null,
                List.of(new StepDefinition("st", List.of(inline("a", "GETRequest")), Map.of("$B", "step", "$C", "3"))),
                Map.of("$A", "1", "$B", "scenario"), null, null, null);

        ExecutableStep step = planner(TWO_EXECUTORS).plan(List.of(scenario)).get(0).steps().get(0);

        assertEquals(Map.of("$A", "1", "$B", "step", "$C", "3"), step.variables());
    }

    @Test
    void theSameScenarioTwiceIsPlannedTwice() {
        ScenarioDefinition scenario = scenario("s", "api", step("st", inline("a", "GETRequest")));

        assertEquals(2, planner(TWO_EXECUTORS).plan(List.of(scenario, scenario)).size());
    }

    private ScenarioPlanner planner(Map<String, String> variables, boolean checkEnvVariables) {
        return new ScenarioPlanner(JSONParser.parseEnvironment(TWO_EXECUTORS), BuiltIns.executors(),
                new ElementSourceRegistry(), BuiltIns.actions(), variables::get, checkEnvVariables);
    }

    private static InlineElement withId(Integer id, String name, String marker, String value) {
        Element element = new Element(id, null, null, name, marker, "GETRequest", "", value, "");
        return new InlineElement(element);
    }

    @Test
    void anEnvironmentVariableThatIsNotSetIsAProblemNamingTheElementUnlessTheCheckIsOff() {
        ScenarioDefinition scenario = scenario("s", "api", step("st", withId(1, "login", "/x?t=${env:TOKEN}", "")));

        ValidationException e = assertThrows(ValidationException.class,
                () -> planner(Map.of(), true).plan(List.of(scenario)));

        assertTrue(problems(e).contains("scenario 's', step 'st', element 'login': can't resolve ${env:TOKEN}: "
                + "environment variable 'TOKEN' is not set"), problems(e));
        assertEquals(1, planner(Map.of("TOKEN", "t"), true).plan(List.of(scenario)).size());
        assertEquals(1, planner(Map.of(), false).plan(List.of(scenario)).size());
    }

    @Test
    void aReferenceHasToNameAnElementThatRunsEarlierInTheScenario() {
        ScenarioDefinition scenario = scenario("s", "api",
                step("one", withId(10, "create", "/users", ""), withId(11, "same-step", "/a/${ref:10.id}", "")),
                step("two", withId(12, "later-step", "/b/${ref:10.id}/${ref:11.value}", "")));

        assertEquals(1, planner(Map.of(), true).plan(List.of(scenario)).size());
    }

    @Test
    void aReferenceToALaterOrUnknownOrItsOwnElementOrAMalformedOneIsReported() {
        ScenarioDefinition scenario = scenario("s", "api",
                step("one", withId(10, "first", "/a/${ref:11.id}", ""), withId(11, "second", "/b/${ref:11.id}", ""),
                        withId(null, "anonymous", "/c", "${ref:99.value}")),
                step("two", withId(12, "bad", "${ref:nodot}", "${ref:.id} ${ref:12.}")));

        ValidationException e = assertThrows(ValidationException.class,
                () -> planner(Map.of(), true).plan(List.of(scenario)));

        assertEquals(6, e.problems().size(), problems(e));
        assertTrue(problems(e).contains("element 'first': can't resolve ${ref:11.id}: no element with id 11 runs "
                + "earlier in the scenario"), problems(e));
        assertTrue(problems(e).contains("element 'second': can't resolve ${ref:11.id}"), problems(e));
        assertTrue(problems(e).contains("element 'anonymous': can't resolve ${ref:99.value}"), problems(e));
        assertTrue(problems(e).contains("${ref:nodot}: expected ${ref:<element id>.<field>}"), problems(e));
    }

    @Test
    void aReferenceProblemIsReportedEvenWhenTheEnvironmentCheckIsOff() {
        ScenarioDefinition scenario = scenario("s", "api", step("st", withId(1, "a", "${ref:5.id}", "")));

        assertThrows(ValidationException.class, () -> planner(Map.of(), false).plan(List.of(scenario)));
    }

    @Test
    void placeholdersAreFoundInTheMarkerValueCodeAndAttributes() {
        Element element = new Element(1, null, null, "e", "${env:A}", "GETRequest", "${env:B}", "${env:C}", "");
        element.setAttributes(Map.of("x", "${ref:9.id}"));

        assertEquals(List.of("A", "C", "B", "9.id"), com.equbik.dsat.core.context.Substitution.placeholders(element)
                .stream().map(com.equbik.dsat.core.context.Substitution.Placeholder::name).toList());
    }

}
