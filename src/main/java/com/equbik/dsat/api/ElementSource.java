package com.equbik.dsat.api;

import com.equbik.framework.models.element_model.Element;

import java.util.List;

/**
 * Reads element rows from some storage. It only reads: indexing by (scenario, step, name) and the check for
 * names that are not found are done once in core.
 **/
public interface ElementSource extends AutoCloseable {

    /**
     * Every element of the storage, in storage order. {@link Element#getActionType()} is the raw action name.
     **/
    List<Element> load();

    @Override
    default void close() {
    }

}
