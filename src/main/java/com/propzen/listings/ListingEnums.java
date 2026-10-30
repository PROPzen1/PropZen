package com.propzen.listings;

import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Converter;
import java.util.EnumSet;
import java.util.Set;

/**
 * The fixed choices on a listing, stored as the lowercase text the database checks. In the API they're written in
 * lowercase too ({@code pending_review}, {@code builder_floor}).
 */
public final class ListingEnums {

    private ListingEnums() {
    }

    public enum Purpose {
        SALE,
        RENT
    }

    public enum PropertyType {
        APARTMENT,
        BUILDER_FLOOR,
        INDEPENDENT_HOUSE,
        PLOT,
        COMMERCIAL_OFFICE,
        COMMERCIAL_SHOP;

        /** Homes have bedrooms (BHK) and bathrooms. */
        public boolean isResidential() {
            return this == APARTMENT || this == BUILDER_FLOOR || this == INDEPENDENT_HOUSE;
        }

        public boolean isCommercial() {
            return this == COMMERCIAL_OFFICE || this == COMMERCIAL_SHOP;
        }
    }

    public enum Status {
        PENDING_REVIEW,
        ACTIVE,
        REJECTED,
        PAUSED,
        SOLD;

        /** Listings in these statuses use one of the dealer's plan slots. */
        public static final Set<Status> USING_A_SLOT = EnumSet.of(PENDING_REVIEW, ACTIVE, PAUSED);

        public String apiName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    @Converter(autoApply = true)
    static class PurposeConverter extends LowercaseEnumConverter<Purpose> {
        PurposeConverter() {
            super(Purpose.class);
        }
    }

    @Converter(autoApply = true)
    static class PropertyTypeConverter extends LowercaseEnumConverter<PropertyType> {
        PropertyTypeConverter() {
            super(PropertyType.class);
        }
    }

    @Converter(autoApply = true)
    static class StatusConverter extends LowercaseEnumConverter<Status> {
        StatusConverter() {
            super(Status.class);
        }
    }
}
