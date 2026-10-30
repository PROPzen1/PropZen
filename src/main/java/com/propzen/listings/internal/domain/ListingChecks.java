package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.location.Places;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks a listing form and turns it into {@link ListingContent}. Every problem is reported at once, so the dealer
 * can fix the whole form in one go. Type-specific fields go in {@code details}; unknown fields are refused, so typos
 * aren't stored silently.
 */
@Component
public class ListingChecks {

    // India's extent, with a small margin. A pin outside it is almost always latitude and longitude swapped.
    private static final double MIN_LATITUDE = 6.4;
    private static final double MAX_LATITUDE = 37.6;
    private static final double MIN_LONGITUDE = 68.0;
    private static final double MAX_LONGITUDE = 97.5;

    private static final Set<String> FURNISHING = Set.of("unfurnished", "semi", "fully");
    private static final Set<String> FACING = Set.of("north", "south", "east", "west", "north_east", "north_west", "south_east", "south_west");

    private static final Map<String, Field> HOME_FIELDS = Map.of(
            "bhk", Field.integer(1, 20, true),
            "bathrooms", Field.integer(1, 20, true),
            "furnishing", Field.choice(FURNISHING),
            "floor", Field.integer(-3, 200, false),
            "totalFloors", Field.integer(1, 200, false),
            "parkingSpots", Field.integer(0, 50, false),
            "ageYears", Field.integer(0, 200, false),
            "facing", Field.choice(FACING));
    private static final Map<String, Field> PLOT_FIELDS = Map.of(
            "plotLengthFt", Field.integer(1, 100_000, true),
            "plotWidthFt", Field.integer(1, 100_000, true),
            "cornerPlot", Field.bool());
    private static final Map<String, Field> COMMERCIAL_FIELDS = Map.of(
            "furnishing", Field.choice(FURNISHING),
            "floor", Field.integer(-3, 200, false),
            "totalFloors", Field.integer(1, 200, false),
            "parkingSpots", Field.integer(0, 500, false),
            "ageYears", Field.integer(0, 200, false));
    private static final Map<String, Field> RENT_FIELDS = Map.of(
            "securityDeposit", Field.integer(0, 10_000_000_000L, false),
            "maintenancePerMonth", Field.integer(0, 100_000_000L, false),
            "availableFrom", Field.date());

    private final Places places;
    private final JsonMapper json;

    public ListingChecks(Places places, JsonMapper json) {
        this.places = places;
        this.json = json;
    }

    /**
     * @throws ListingException.InvalidFields listing every problem found
     */
    public ListingContent check(ListingForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (places.findActiveLocality(form.localityId()).isEmpty()) {
            errors.put("localityId", "Choose a locality from the suggestions.");
        }
        if (form.latitude() < MIN_LATITUDE || form.latitude() > MAX_LATITUDE
                || form.longitude() < MIN_LONGITUDE || form.longitude() > MAX_LONGITUDE) {
            errors.put("latitude", "The map pin must be in India. Check latitude and longitude aren't swapped.");
        }

        Map<String, Field> allowed = new LinkedHashMap<>(fieldsFor(form.propertyType()));
        if (form.purpose() == Purpose.RENT) {
            allowed.putAll(RENT_FIELDS);
        }
        Map<String, Object> details = form.details() == null ? Map.of() : form.details();
        Map<String, Object> kept = new LinkedHashMap<>();
        details.forEach((name, value) -> {
            Field field = allowed.get(name);
            if (field == null) {
                errors.put("details." + name, "Not a field for this type of property.");
            } else if (value != null) {
                String problem = field.problemWith(value);
                if (problem != null) {
                    errors.put("details." + name, problem);
                } else {
                    kept.put(name, value);
                }
            }
        });
        allowed.forEach((name, field) -> {
            if (field.required() && details.get(name) == null && !errors.containsKey("details." + name)) {
                errors.put("details." + name, "This is required for this type of property.");
            }
        });
        if (kept.get("floor") instanceof Number floor && kept.get("totalFloors") instanceof Number total
                && floor.longValue() > total.longValue()) {
            errors.put("details.floor", "The floor can't be above the total number of floors.");
        }
        if (!errors.isEmpty()) {
            throw new ListingException.InvalidFields(errors);
        }

        Integer bhk = kept.remove("bhk") instanceof Number number ? number.intValue() : null;
        return new ListingContent(form.localityId(), form.purpose(), form.propertyType(), tidy(form.title()),
                form.description().strip(), form.addressLine() == null || form.addressLine().isBlank() ? null : tidy(form.addressLine()),
                form.price(), form.areaSqft(), bhk, coordinate(form.latitude()), coordinate(form.longitude()),
                json.writeValueAsString(kept));
    }

    private static Map<String, Field> fieldsFor(PropertyType type) {
        if (type.isResidential()) {
            return HOME_FIELDS;
        }
        return type == PropertyType.PLOT ? PLOT_FIELDS : COMMERCIAL_FIELDS;
    }

    private static String tidy(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    // Six decimal places is about 10 cm, as stored.
    private static BigDecimal coordinate(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }

    /**
     * What one detail field accepts.
     */
    private record Field(Kind kind, long min, long max, Set<String> choices, boolean required) {

        enum Kind { INTEGER, BOOLEAN, CHOICE, DATE }

        static Field integer(long min, long max, boolean required) {
            return new Field(Kind.INTEGER, min, max, Set.of(), required);
        }

        static Field bool() {
            return new Field(Kind.BOOLEAN, 0, 0, Set.of(), false);
        }

        static Field choice(Set<String> choices) {
            return new Field(Kind.CHOICE, 0, 0, choices, false);
        }

        static Field date() {
            return new Field(Kind.DATE, 0, 0, Set.of(), false);
        }

        /** Null if the value is fine, otherwise a message for the dealer. */
        String problemWith(Object value) {
            return switch (kind) {
                case INTEGER -> value instanceof Integer || value instanceof Long
                        ? (((Number) value).longValue() < min || ((Number) value).longValue() > max
                                ? "Must be between %d and %d.".formatted(min, max) : null)
                        : "Must be a whole number.";
                case BOOLEAN -> value instanceof Boolean ? null : "Must be true or false.";
                case CHOICE -> value instanceof String text && choices.contains(text)
                        ? null : "Must be one of: " + String.join(", ", choices.stream().sorted().toList()) + ".";
                case DATE -> isDate(value) ? null : "Must be a date like 2026-12-01.";
            };
        }

        private static boolean isDate(Object value) {
            if (!(value instanceof String text)) {
                return false;
            }
            try {
                LocalDate.parse(text);
                return true;
            } catch (DateTimeParseException e) {
                return false;
            }
        }
    }
}
