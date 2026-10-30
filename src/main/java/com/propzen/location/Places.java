package com.propzen.location;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Location module's cities and localities. Other modules use this instead of reading the tables.
 * Only active places are offered; retired ones are hidden, never deleted.
 */
public interface Places {

    /** Active cities, by name. */
    List<City> activeCities();

    Optional<City> findActiveCity(long cityId);

    /**
     * Localities in the city that match what's being typed, best match first. Tolerates typos ("sohana road" finds
     * "Sohna Road") and other spellings ("noida extension" finds "Greater Noida West").
     */
    List<Locality> suggestLocalities(long cityId, String text, int limit);

    Optional<Locality> findActiveLocality(long localityId);

    /** Any locality, including retired ones, so existing listings can still show where they are. */
    Optional<Locality> findLocality(long localityId);

    /** Any city, including inactive ones. */
    Optional<City> findCity(long cityId);

    /** Several localities by id, retired ones included; unknown ids are left out. */
    Map<Long, Locality> findLocalities(Collection<Long> localityIds);

    /** Ids of every locality in a city, retired ones included (for filtering listings by city). */
    List<Long> localityIdsIn(long cityId);
}
