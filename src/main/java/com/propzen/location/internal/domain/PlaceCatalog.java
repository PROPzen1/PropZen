package com.propzen.location.internal.domain;

import com.propzen.location.City;
import com.propzen.location.Locality;
import com.propzen.location.Places;
import com.propzen.location.internal.persistence.CityRepository;
import com.propzen.location.internal.persistence.LocalityRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PlaceCatalog implements Places {

    private static final String ACTIVE = "active";
    // How close a typo must be to count as a match (0 to 1). Measured on the NCR data: real typos score about 0.6
    // ("sohana road" for Sohna Road, "indrapuram" for Indirapuram); names that merely share a word like "road" score
    // 0.5 or less.
    private static final double MIN_SIMILARITY = 0.55;

    private final CityRepository cities;
    private final LocalityRepository localities;

    PlaceCatalog(CityRepository cities, LocalityRepository localities) {
        this.cities = cities;
        this.localities = localities;
    }

    @Override
    public List<City> activeCities() {
        return cities.findByStatusOrderByNameAsc(ACTIVE).stream().map(CityEntity::toCity).toList();
    }

    @Override
    public Optional<City> findActiveCity(long cityId) {
        return cities.findByIdAndStatus(cityId, ACTIVE).map(CityEntity::toCity);
    }

    @Override
    public List<Locality> suggestLocalities(long cityId, String text, int limit) {
        String typed = text.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        // Wildcards typed by the user are taken literally.
        String safe = typed.replace("\\", "").replace("%", "").replace("_", "");
        if (safe.isEmpty()) {
            return List.of();
        }
        return localities.suggest(cityId, safe, MIN_SIMILARITY, limit).stream().map(LocalityEntity::toLocality).toList();
    }

    @Override
    public Optional<Locality> findActiveLocality(long localityId) {
        return localities.findByIdAndStatus(localityId, ACTIVE).map(LocalityEntity::toLocality);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Locality> findLocalities(Collection<Long> localityIds) {
        return localities.findAllById(localityIds).stream().map(LocalityEntity::toLocality)
                .collect(Collectors.toMap(Locality::id, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> localityIdsIn(long cityId) {
        return localities.findIdsByCityId(cityId);
    }

    @Override
    public Optional<Locality> findLocality(long localityId) {
        return localities.findById(localityId).map(LocalityEntity::toLocality);
    }

    @Override
    public Optional<City> findCity(long cityId) {
        return cities.findById(cityId).map(CityEntity::toCity);
    }
}
