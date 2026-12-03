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
public class StepResult {

    /*
     * StepResult class represents the result of the execution of each element of the step
     */

    private String stepName;
    private LinkedList<ActionResult> actionResultsList;

    //Rolled up from the actions, see StatusRollUp
    public Status getStatus() {
        return StatusRollUp.of(actionResultsList == null ? null
                : actionResultsList.stream().map(ActionResult::getStatus).toList());
    }

}
