package com.propzen.location;

/**
 * A city Propzen operates in, as other modules see it.
 */
public record City(long id, String code, String name, String stateCode, String stateName) {
}
