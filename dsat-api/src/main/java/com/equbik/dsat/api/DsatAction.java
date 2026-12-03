package com.equbik.dsat.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Metadata of a single {@link Action}: the executor type it needs and the name used in the
 * {@code action_type} column. Core reads only these two members.
 **/
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DsatAction {

    /**
     * Executor TYPE, e.g. "selenium".
     **/
    String executor();

    /**
     * Action name, e.g. "VerifyText".
     **/
    String name();

}
