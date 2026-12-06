package com.equbik.dsat.api.results;

import com.equbik.dsat.api.Status;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.LinkedList;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Data
@JsonIgnoreProperties(value = {"status", "durationMs"}, allowGetters = true)
public class ScenarioResult {

    /*
     * ScenarioResult class represents the result of the execution of each step of the scenario
     */

    private String scenarioName;
    private LinkedList<StepResult> stepResultsList;
    private String startTime;
    private String endTime;

    public ScenarioResult(String scenarioName, LinkedList<StepResult> stepResultsList) {
        this.scenarioName = scenarioName;
        this.stepResultsList = stepResultsList;
    }

    //Rolled up from the steps, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(stepResultsList == null ? null
                : stepResultsList.stream().map(StepResult::getStatus).toList());
    }

    //Computed from the start and the end, see Timing
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Long getDurationMs() {
        return Timing.millisBetween(startTime, endTime);
    }

}
