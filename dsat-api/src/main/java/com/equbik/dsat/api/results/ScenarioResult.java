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
public class ScenarioResult {

    /*
     * ScenarioResult class represents the result of the execution of each step of the scenario
     */

    private String scenarioName;
    private LinkedList<StepResult> stepResultsList;

    //Rolled up from the steps, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(stepResultsList == null ? null
                : stepResultsList.stream().map(StepResult::getStatus).toList());
    }

}
