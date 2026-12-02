package com.equbik.dsat.api;

/**
 * A single executable action. A public class with a public no-arg constructor, annotated with
 * {@link DsatAction}, or a supplier registered through an {@link ActionProvider}.
 **/
@FunctionalInterface
public interface Action {

    ActionResult execute(ActionContext context);

}
