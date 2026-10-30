package com.propzen.admin.internal.web;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Turns list filters from request bodies into what the modules' search APIs expect.
 */
final class ListFilters {

    // Dashboard dates mean whole days in India.
    static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    static final int DEFAULT_SIZE = 20;

    private ListFilters() {
    }

    /** Lowercase values ("pending_review") to enum constants; empty or missing means {@code defaults}. */
    static <E extends Enum<E>> Set<E> statuses(List<String> values, Class<E> type, Set<E> defaults) {
        if (values == null || values.isEmpty()) {
            return defaults;
        }
        EnumSet<E> result = EnumSet.noneOf(type);
        values.forEach(value -> result.add(Enum.valueOf(type, value.toUpperCase(Locale.ROOT))));
        return result;
    }

    static <E extends Enum<E>> E sort(String value, Class<E> type, E fallback) {
        if (value == null) {
            return fallback;
        }
        // "lastLogin" becomes LAST_LOGIN.
        return Enum.valueOf(type, value.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT));
    }

    static Instant startOf(LocalDate day) {
        return day == null ? null : day.atStartOfDay(INDIA).toInstant();
    }

    /** The end of the range is inclusive for the admin, so searching stops before the next day starts. */
    static Instant startOfDayAfter(LocalDate day) {
        return day == null ? null : day.plusDays(1).atStartOfDay(INDIA).toInstant();
    }

    static void checkRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new InvalidFilterException("signedUpTo", "The end date must be on or after the start date.");
        }
    }

    static String text(String search) {
        return search == null || search.isBlank() ? null : search.strip();
    }

    static int page(Integer page) {
        return page == null ? 0 : page;
    }

    static int size(Integer size) {
        return size == null ? DEFAULT_SIZE : size;
    }

    static <T> boolean isEmpty(Collection<T> values) {
        return values == null || values.isEmpty();
    }
}
