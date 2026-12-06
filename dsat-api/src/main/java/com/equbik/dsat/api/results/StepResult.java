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
public class StepResult {

    /*
     * StepResult class represents the result of the execution of each element of the step
     */

    private String stepName;
    private LinkedList<ActionResult> actionResultsList;
    private String startTime;
    private String endTime;

    public StepResult(String stepName, LinkedList<ActionResult> actionResultsList) {
        this.stepName = stepName;
        this.actionResultsList = actionResultsList;
    }

    //Rolled up from the actions, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(actionResultsList == null ? null
                : actionResultsList.stream().map(ActionResult::getStatus).toList());
    }

    //Computed from the start and the end, see Timing
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Long getDurationMs() {
        return Timing.millisBetween(startTime, endTime);
    }

}
