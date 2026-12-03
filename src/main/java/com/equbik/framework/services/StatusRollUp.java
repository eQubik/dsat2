package com.equbik.framework.services;

import com.equbik.framework.services.dictionaries.Status;

import java.util.Collection;

/**
 * Emil Vasilyev
 * emilvasily@gmail.com
 * https://www.linkedin.com/in/emilvas/
 **/

public final class StatusRollUp {

    /*
     * StatusRollUp class gives a step, a scenario and a suite one status out of the statuses below them:
     * Failed if anything failed, else Success if anything succeeded, else Skipped if anything was skipped,
     * else Null (nothing ran)
     */

    private StatusRollUp() {
    }

    public static Status of(Collection<Status> statuses) {
        if (statuses == null) {
            return Status.Null;
        }
        if (statuses.contains(Status.Failed)) {
            return Status.Failed;
        }
        if (statuses.contains(Status.Success)) {
            return Status.Success;
        }
        return statuses.contains(Status.Skipped) ? Status.Skipped : Status.Null;
    }

}
