package com.equbik.dsat.api.results;

import com.equbik.dsat.api.Status;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

@Getter
@Setter
@Data
@JsonIgnoreProperties(value = "durationMs", allowGetters = true)
public class ActionResult {

    /*
     * ActionResult class represents the result of the execution of the element
     */

    private final Map<String, String> executionContent = new LinkedHashMap<>();
    // Which element produced the result; left out of the JSON when unknown (a failure that is not an element's)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer elementId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String elementName;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String actionName;
    private Status status;
    private String transaction;
    private String startTime;
    private String endTime;

    public ActionResult() {
        this.startTime = LocalDateTime.now(ZoneOffset.UTC).toString();
    }

    //Computed from the start and the end, see Timing
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Long getDurationMs() {
        return Timing.millisBetween(startTime, endTime);
    }

    public ActionResult forElement(Integer id, String name, String action) {
        this.elementId = id;
        this.elementName = name;
        this.actionName = action;
        return this;
    }

    public ActionResult additional(Status status, String message, Map<String, String> content){
        this.executionContent.put("actionInfo", message);
        this.status = status;
        this.transaction = UUID.randomUUID().toString();
        this.executionContent.putAll(content);
        this.endTime = LocalDateTime.now(ZoneOffset.UTC).toString();
        return this;
    }

    public ActionResult standard(Status status, String message) {
        this.executionContent.put("actionInfo", message);
        this.status = status;
        this.transaction = UUID.randomUUID().toString();
        this.endTime = LocalDateTime.now(ZoneOffset.UTC).toString();
        return this;
    }

}
