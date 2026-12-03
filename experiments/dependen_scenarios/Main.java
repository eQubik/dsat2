package com.equbik.experiments.dependen_scenarios;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Main {

    public static void main(String[] args) {

        List<Scenario> allScenarios = List.of(
                new Scenario("", new Scenario.Dependencies("1a", null)),
                new Scenario("", new Scenario.Dependencies("1b", null)),
                new Scenario("", new Scenario.Dependencies("1c", null)),
                new Scenario("", new Scenario.Dependencies("1d", null)),
                new Scenario("", new Scenario.Dependencies("1e", null)),
                new Scenario("", new Scenario.Dependencies("1f", null)),
                new Scenario("", new Scenario.Dependencies("1g", null)),
                new Scenario("", new Scenario.Dependencies("1_1a", "1a")),
                new Scenario("", new Scenario.Dependencies("2_1a", "1a")),
                new Scenario("", new Scenario.Dependencies("3_1a", "1_1a")),
                new Scenario("", new Scenario.Dependencies("1_1b", "1b")),
                new Scenario("", new Scenario.Dependencies("1_2a", "1_1a")),
                new Scenario("", new Scenario.Dependencies("1_2b", "1_1b")),
                new Scenario("", new Scenario.Dependencies("1_3a", "1_2a")),
                new Scenario("", new Scenario.Dependencies("1_4a", "1_3a"))
        );

        Map<String, Scenario> scenarioMap = new HashMap<>();
        allScenarios.forEach(scenario -> scenarioMap.put(scenario.getDependencies().getName(), scenario));

        List<ScenarioDependency> scenarioDependencies = buildDependencyList(allScenarios, scenarioMap);

        List<List<Scenario>> groupedScenarios = groupScenariosByRoot(scenarioDependencies);

        //System.out.println(groupedScenarios);
        printGroupedScenarios(groupedScenarios);
    }

    private static List<ScenarioDependency> buildDependencyList(List<Scenario> scenarios, Map<String, Scenario> scenarioMap) {
        List<ScenarioDependency> dependencies = new ArrayList<>();
        for (Scenario scenario : scenarios) {
            Scenario parent = scenarioMap.getOrDefault(scenario.getDependencies().getDependsOn(), null);
            dependencies.add(new ScenarioDependency(parent, scenario));
        }
        return dependencies;
    }

    private static List<List<Scenario>> groupScenariosByRoot(List<ScenarioDependency> dependencies) {
        List<List<Scenario>> groupedScenarios = new ArrayList<>();
        for (ScenarioDependency dep : dependencies) {
            if (dep.getParent() == null) {
                List<Scenario> scenarioGroup = new ArrayList<>();
                addScenarioWithChildren(scenarioGroup, dep.getChild(), dependencies);
                groupedScenarios.add(scenarioGroup);
            }
        }
        return groupedScenarios;
    }

    private static void addScenarioWithChildren(List<Scenario> scenarioList, Scenario scenario, List<ScenarioDependency> dependencies) {
        scenarioList.add(scenario);
        for (ScenarioDependency dep : dependencies) {
            if (dep.getParent() == scenario) {
                addScenarioWithChildren(scenarioList, dep.getChild(), dependencies);
            }
        }
    }

    private static void printGroupedScenarios(List<List<Scenario>> groupedScenarios) {
        for (List<Scenario> scenarioList : groupedScenarios) {
            scenarioList.forEach(System.out::println);
            System.out.println("---------------");
        }
    }
}
