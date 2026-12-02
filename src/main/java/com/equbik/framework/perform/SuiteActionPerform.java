package com.equbik.framework.perform;

import com.equbik.framework.adapters.AdapterConfig;
import com.equbik.framework.adapters.AdapterConfigProvider;
import com.equbik.framework.models.input_models.Environment;
import com.equbik.framework.models.input_models.Scenario;
import com.equbik.framework.perform.exceptions.ScenarioActionException;
import com.equbik.framework.services.JSONParser;

import java.util.LinkedList;
import java.util.Map;
import java.util.TreeSet;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public class SuiteActionPerform {

    /*
     * SuiteActionPerform class is used to parse the environment config and scenarios and provide the according objects
     */

    private final Environment environment;
    private final LinkedList<Scenario> scenarios;
    private final AdapterConfig adapterConfig;

    public SuiteActionPerform(String environmentPath, String... scenarios) {
        this.scenarios = scenarios(scenarios);
        this.environment = JSONParser.parseEnvironment(environmentPath);
        for (Scenario scenario : this.scenarios) {
            validateExecutor(scenario, environment);
        }
        AdapterConfigProvider adapterConfigProvider = new AdapterConfigProvider(environment);
        this.adapterConfig = adapterConfigProvider.getAdapterConfig();
    }

    public Environment getEnvironment() {
        return environment;
    }

    public LinkedList<Scenario> getScenarios() {
        return scenarios;
    }

    public AdapterConfig getAdapterConfig() {
        return adapterConfig;
    }

    private LinkedList<Scenario> scenarios(String... scenariosPath) {
        LinkedList<Scenario> scenarios = new LinkedList<>();
        for (String scenarioPath : scenariosPath) {
            Scenario scenario = JSONParser.parseScenario(scenarioPath);
            if (scenario.getName() != null &&
                    scenario.getExecutor().getName() != null &&
                    !scenario.getSteps().isEmpty()) {
                scenarios.add(scenario);
            } else {
                throw new ScenarioActionException("Scenario fields are not provided or not valid");
            }
        }
        return scenarios;
    }

    // A scenario selects its executor by the key in the environment file, nothing else
    static void validateExecutor(Scenario scenario, Environment environment) {
        Scenario.Executor executor = scenario.getExecutor();
        if (executor.getRemote() != null) {
            throw new ScenarioActionException("Scenario '" + scenario.getName() + "': executor.remote is not supported, "
                    + "name an executor entry of the environment file instead (\"executor\": {\"name\": \"<key>\"})");
        }
        Map<String, Environment.Executor> defined = environment.getExecutor();
        if (defined == null || !defined.containsKey(executor.getName())) {
            throw new ScenarioActionException("Scenario '" + scenario.getName() + "': executor '" + executor.getName()
                    + "' is not defined in the environment file. Defined: "
                    + (defined == null ? "[]" : new TreeSet<>(defined.keySet())));
        }
    }

}
