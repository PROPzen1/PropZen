-- Listings module: properties posted by approved dealers.
-- There are no drafts: a listing is created when the dealer submits it, straight into pending_review.
-- Photos (P3), admin approval and going live (P4), and expiry/renewal (future) come later.

create table properties (
    id            bigint       generated always as identity primary key,
    posted_by     bigint       not null references accounts (id),
    locality_id   bigint       not null references localities (id),
    purpose       text         not null check (purpose in ('sale', 'rent')),
    property_type text         not null check (property_type in
                                   ('apartment', 'builder_floor', 'independent_house', 'plot', 'commercial_office', 'commercial_shop')),
    title         text         not null check (length(btrim(title)) between 10 and 120),
    description   text         not null check (length(btrim(description)) between 30 and 5000),
    address_line  text         check (address_line is null or length(btrim(address_line)) between 1 and 200),
    -- Whole rupees; for rentals, per month.
    price         bigint       not null check (price > 0),
    area_sqft     int          not null check (area_sqft between 1 and 10000000),
    -- Its own column because searches filter on it constantly; empty for plots and commercial property.
    bhk           int          check (bhk between 1 and 20),
    -- Map pin, two plain columns; the app also checks the pin is inside India (catches swapped values).
    latitude      numeric(9,6) not null check (latitude between -90 and 90),
    longitude     numeric(9,6) not null check (longitude between -180 and 180),
    -- Type-specific fields (bathrooms, furnishing, plot size, deposit, ...), checked by the app per type.
    details       jsonb        not null default '{}' check (jsonb_typeof(details) = 'object'),
    status        text         not null check (status in ('pending_review', 'active', 'rejected', 'paused', 'sold')),
    submitted_at  timestamptz  not null,
    created_at    timestamptz  not null default now(),
    updated_at    timestamptz  not null default now(),
    constraint properties_bhk_matches_type check (
        (property_type in ('apartment', 'builder_floor', 'independent_house')) = (bhk is not null))
);

-- Filter searches (from the design).
create index properties_search_idx on properties (status, locality_id, purpose, property_type, price);
-- A dealer's listings, and counting the listings that use a plan slot.
create index properties_posted_by_status_idx on properties (posted_by, status);
-- Foreign key.
create index properties_locality_id_idx on properties (locality_id);
