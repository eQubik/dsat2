package com.equbik.dsat.api;

/**
 * Reserved for artifacts attached to a result (screenshots, response bodies). Nothing produces them yet.
 **/
public interface Attachment {

    String name();

    String mediaType();

    byte[] content();

}
