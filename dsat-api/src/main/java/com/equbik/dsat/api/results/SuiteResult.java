package com.equbik.dsat.api.results;

import com.equbik.dsat.api.Status;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.*;

import java.util.LinkedList;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Data
@JsonIgnoreProperties(value = "status", allowGetters = true)
public class SuiteResult {

    /*
     * SuiteResult class represents the result of the execution of each scenario in the suite
     */

    private String suiteName;
    private LinkedList<ScenarioResult> scenarioResultsList;

    //Rolled up from the scenarios, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(scenarioResultsList == null ? null
                : scenarioResultsList.stream().map(ScenarioResult::getStatus).toList());
    }

}