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
public class SuiteResult {

    /*
     * SuiteResult class represents the result of the execution of each scenario in the suite
     */

    private String suiteName;
    private LinkedList<ScenarioResult> scenarioResultsList;
    private String startTime;
    private String endTime;

    public SuiteResult(String suiteName, LinkedList<ScenarioResult> scenarioResultsList) {
        this.suiteName = suiteName;
        this.scenarioResultsList = scenarioResultsList;
    }

    //Rolled up from the scenarios, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(scenarioResultsList == null ? null
                : scenarioResultsList.stream().map(ScenarioResult::getStatus).toList());
    }

    //Computed from the start and the end, see Timing
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Long getDurationMs() {
        return Timing.millisBetween(startTime, endTime);
    }

}