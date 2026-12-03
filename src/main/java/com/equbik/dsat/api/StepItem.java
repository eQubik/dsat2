package com.equbik.dsat.api;

/**
 * One item of a step: a reference to an element kept in storage, or an element defined in the input itself.
 **/
public sealed interface StepItem permits ElementRef, InlineElement {
}
