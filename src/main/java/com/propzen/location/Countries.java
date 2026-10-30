package com.propzen.location;

import java.util.List;
import java.util.Optional;

/**
 * The Location module's country list. Other modules use this instead of reading the countries table.
 */
public interface Countries {

    /** Every country, sorted by name. */
    List<Country> all();

    Optional<Country> findById(long id);

    /** By ISO code such as {@code IN} or {@code AE}, in any case. */
    Optional<Country> findByIsoCode(String isoCode);
}
