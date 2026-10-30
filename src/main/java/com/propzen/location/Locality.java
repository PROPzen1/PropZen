package com.propzen.location;

/**
 * A locality (neighbourhood, named area or corridor) within a city.
 */
public record Locality(long id, String name, long cityId) {
}
