package com.equbik;

import com.equbik.dsat.api.ElementSource;
import com.equbik.dsat.api.ExecutorSession;
import com.equbik.dsat.api.ScenarioContext;
import com.equbik.dsat.api.SuiteContext;
import com.equbik.framework.adapters.Adapter;
import com.equbik.framework.adapters.ElementIndex;
import com.equbik.framework.adapters.ElementSourceRegistry;
import com.equbik.framework.context.DefaultScenarioContext;
import com.equbik.framework.context.DefaultSuiteContext;
import com.equbik.framework.executors.ExecutorRegistry;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.models.output_models.ScenarioResult;
import com.equbik.framework.models.output_models.SuiteResult;
import com.equbik.framework.perform.ScenarioActionPerform;
import com.equbik.framework.perform.SuiteActionPerform;
import com.equbik.framework.services.JSONParser;

import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class DSAT {

    /*
     * DSAT class is the main class of the framework. To start the app just provide the valid environment and scenario/scenarios.
     */

    //TODO
    // Remote execution

    //TODO
    // Name each scenario inside a single suite(to control the flow)

    //TODO
    // Execution status(exit/continue), remove hard exceptions

    //TODO
    // Flag to exit/continue scenario if element action fails

    //TODO
    // Check if Global Thread sleep no longer holds failed execution

    //TODO
    // Comment elements

    //TODO
    // Queue instead of list for parallel execution

    //TODO
    // Post Job to be described in scenario

    private static final Logger logger = Logger.getLogger(DSAT.class.getName());
    private final Environment environment;
    private final ExecutorRegistry executorRegistry = ExecutorRegistry.builtIn();
    private final ElementSourceRegistry sourceRegistry = ElementSourceRegistry.builtIn();
    private final Map<Scenario, Adapter> scenariosElements;
    private final SuiteResult suiteResult = new SuiteResult();

    public DSAT(String environmentPath, String... scenarios) {
        SuiteActionPerform suiteActions = new SuiteActionPerform(environmentPath, scenarios);
        this.environment = suiteActions.getEnvironment();
        LinkedList<Scenario> scenariosList = suiteActions.getScenarios();
        this.scenariosElements = scenariosElements(scenariosList, loadElements());
    }

    public SuiteResult getSuiteResult() {
        JSONParser.convertSuite(suiteResult);
        return suiteResult;
    }

    public void performSuite() {
        this.suiteResult.setSuiteName(UUID.randomUUID().toString());
        LinkedList<ScenarioResult> scenarioResultsList = new LinkedList<>();
        SuiteContext suiteContext = new DefaultSuiteContext();
        for(Map.Entry<Scenario, Adapter> scenario : scenariosElements.entrySet()){
            ScenarioContext context = new DefaultScenarioContext(suiteContext);
            ExecutorSession session = executorRegistry.open(environment, scenario.getKey().getExecutor().getName(), context);
            ScenarioActionPerform scenarioActions = new ScenarioActionPerform(
                    session, scenario.getValue(), scenario.getKey(), context);
            logger.fine("Scenario: " + scenarioActions.getScenario() + " is getting started");
            scenarioActions.startScenario();
            scenarioResultsList.add(scenarioActions.getScenarioResult());
        }
        this.suiteResult.setScenarioResultsList(scenarioResultsList);
    }

    private ElementIndex loadElements() {
        try (ElementSource source = sourceRegistry.open(environment)) {
            return new ElementIndex(source.load());
        }
    }

    private Map<Scenario, Adapter> scenariosElements(LinkedList<Scenario> scenariosList, ElementIndex index){
        Map<Scenario, Adapter> scenariosElements = new LinkedHashMap<>();
        for(Scenario scenario : scenariosList){
            scenariosElements.put(scenario, index.forScenario(scenario));
        }
        return scenariosElements;
    }

}
