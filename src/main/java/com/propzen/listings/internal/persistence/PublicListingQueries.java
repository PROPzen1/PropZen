package com.propzen.listings.internal.persistence;

import com.propzen.listings.PublicSearch;
import com.propzen.listings.PublicSearch.Sort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The customer search query, in plain SQL because it uses PostGIS (map rectangle, distance) and "load more" paging
 * by the last row seen (keyset paging): each page continues right after the previous one, using an index, instead
 * of skipping rows. Only {@code active} listings are ever read, which the partial indexes from V13 cover.
 */
@Repository
public class PublicListingQueries {

    private static final String POINT = "ST_SetSRID(ST_MakePoint(:nearLongitude, :nearLatitude), 4326)::geography";
    private static final String DISTANCE = "ST_Distance(p.location, " + POINT + ")";

    private final NamedParameterJdbcTemplate jdbc;

    public PublicListingQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param localityIds the localities to search in (already narrowed to the city); must not be empty
     * @param after       the last row of the previous page, or null for the first page
     * @param limit       rows to read
     */
    public List<Row> search(PublicSearch search, List<Long> localityIds, After after, int limit) {
        var params = new MapSqlParameterSource();
        String where = where(search, localityIds, params);
        String distance = search.near() != null ? ", " + DISTANCE + " as distance" : ", null::float8 as distance";
        String keyset = after == null ? "" : " and " + keyset(search.sort(), after, params);
        params.addValue("limit", limit);
        String sql = """
                select p.id, p.title, p.purpose, p.property_type, p.price, p.area_sqft, p.bhk, p.latitude, p.longitude,
                       p.locality_id, p.published_at, p.posted_by%s
                from properties p
                where %s%s
                order by %s
                limit :limit""".formatted(distance, where, keyset, orderBy(search.sort()));
        return jdbc.query(sql, params, PublicListingQueries::row);
    }

    public long count(PublicSearch search, List<Long> localityIds) {
        var params = new MapSqlParameterSource();
        Long count = jdbc.queryForObject("select count(*) from properties p where " + where(search, localityIds, params), params, Long.class);
        return count == null ? 0 : count;
    }

    private static String where(PublicSearch search, List<Long> localityIds, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();
        conditions.add("p.status = 'active'");
        conditions.add("p.purpose = :purpose");
        params.addValue("purpose", search.purpose().name().toLowerCase(Locale.ROOT));
        conditions.add("p.locality_id in (:localityIds)");
        params.addValue("localityIds", localityIds);
        if (search.propertyTypes() != null && !search.propertyTypes().isEmpty()) {
            conditions.add("p.property_type in (:types)");
            params.addValue("types", search.propertyTypes().stream().map(type -> type.name().toLowerCase(Locale.ROOT)).toList());
        }
        if (search.priceMin() != null) {
            conditions.add("p.price >= :priceMin");
            params.addValue("priceMin", search.priceMin());
        }
        if (search.priceMax() != null) {
            conditions.add("p.price <= :priceMax");
            params.addValue("priceMax", search.priceMax());
        }
        if (search.bhk() != null && !search.bhk().isEmpty()) {
            List<Integer> exact = search.bhk().stream().filter(bhk -> bhk < 5).toList();
            List<String> either = new ArrayList<>();
            if (!exact.isEmpty()) {
                either.add("p.bhk in (:bhk)");
                params.addValue("bhk", exact);
            }
            if (search.bhk().contains(5)) {
                either.add("p.bhk >= 5");
            }
            conditions.add("(" + String.join(" or ", either) + ")");
        }
        if (search.areaMin() != null) {
            conditions.add("p.area_sqft >= :areaMin");
            params.addValue("areaMin", search.areaMin());
        }
        if (search.areaMax() != null) {
            conditions.add("p.area_sqft <= :areaMax");
            params.addValue("areaMax", search.areaMax());
        }
        if (search.furnishing() != null) {
            conditions.add("p.details ->> 'furnishing' = :furnishing");
            params.addValue("furnishing", search.furnishing());
        }
        if (search.bounds() != null) {
            // "&&" asks the spatial index for points inside the rectangle.
            conditions.add("p.location && ST_MakeEnvelope(:west, :south, :east, :north, 4326)::geography");
            params.addValue("west", search.bounds().west()).addValue("south", search.bounds().south())
                    .addValue("east", search.bounds().east()).addValue("north", search.bounds().north());
        }
        if (search.near() != null) {
            conditions.add("ST_DWithin(p.location, " + POINT + ", :radiusMetres)");
            params.addValue("nearLongitude", search.near().longitude()).addValue("nearLatitude", search.near().latitude())
                    .addValue("radiusMetres", search.near().radiusKm() * 1000);
        }
        return String.join(" and ", conditions);
    }

    // Rows strictly after the last one seen, in the same order as "order by".
    private static String keyset(Sort sort, After after, MapSqlParameterSource params) {
        params.addValue("afterId", after.id());
        return switch (sort) {
            case NEWEST -> {
                params.addValue("afterValue", Timestamp.from(Instant.parse(after.value())));
                yield "(p.published_at, p.id) < (:afterValue, :afterId)";
            }
            case PRICE_LOW -> {
                params.addValue("afterValue", Long.parseLong(after.value()));
                yield "(p.price, p.id) > (:afterValue, :afterId)";
            }
            case PRICE_HIGH -> {
                params.addValue("afterValue", Long.parseLong(after.value()));
                yield "(p.price, p.id) < (:afterValue, :afterId)";
            }
            case NEAREST -> {
                params.addValue("afterValue", Double.parseDouble(after.value()));
                yield "(" + DISTANCE + ", p.id) > (:afterValue, :afterId)";
            }
        };
    }

    private static String orderBy(Sort sort) {
        return switch (sort) {
            case NEWEST -> "p.published_at desc, p.id desc";
            case PRICE_LOW -> "p.price, p.id";
            case PRICE_HIGH -> "p.price desc, p.id desc";
            case NEAREST -> "distance, p.id";
        };
    }

    private static Row row(ResultSet rs, int rowNumber) throws SQLException {
        Object bhk = rs.getObject("bhk");
        Object distance = rs.getObject("distance");
        return new Row(rs.getLong("id"), rs.getString("title"), rs.getString("purpose"), rs.getString("property_type"),
                rs.getLong("price"), rs.getInt("area_sqft"), bhk == null ? null : ((Number) bhk).intValue(),
                rs.getDouble("latitude"), rs.getDouble("longitude"), rs.getLong("locality_id"),
                rs.getTimestamp("published_at").toInstant(), rs.getLong("posted_by"),
                distance == null ? null : ((Number) distance).doubleValue());
    }

    /**
     * @param distanceMetres only for "near me" searches
     */
    public record Row(long id, String title, String purpose, String propertyType, long price, int areaSqft, Integer bhk,
                      double latitude, double longitude, long localityId, Instant publishedAt, long dealerId, Double distanceMetres) {
    }

    /**
     * The last row of the previous page.
     *
     * @param value its sort value as text: publish time, price or distance
     */
    public record After(String value, long id) {
    }
}
