-- Media module: the photos of a listing.
-- Photos are uploaded straight to S3 into uploads/{dealerId}/ before the listing exists, with no rows here.
-- Rows are created together with the listing (or when it's edited); a worker then copies each upload into
-- dealers/{dealerId}/photos/{folder}/ as original.jpg (unchanged) plus large, medium and thumb versions.

create table property_photos (
    id             bigint      generated always as identity primary key,
    property_id    bigint      not null references properties (id),
    dealer_id      bigint      not null references accounts (id),
    -- Where the browser uploaded it. Unique, so one upload can never be attached twice.
    upload_key     text        not null unique,
    -- Permanent folder, chosen when the row is created so a retried job writes to the same place.
    photo_key      text        not null unique,
    -- 0 is the cover.
    sort_order     int         not null check (sort_order >= 0),
    status         text        not null check (status in ('processing', 'ready', 'failed')),
    size_bytes     int         not null check (size_bytes > 0),
    width          int         check (width > 0),
    height         int         check (height > 0),
    -- Shown to the dealer, e.g. "This file isn't a JPEG photo."
    failure_reason text,
    created_at     timestamptz not null default now(),
    processed_at   timestamptz,
    constraint property_photos_ready_has_size
        check (status <> 'ready' or (width is not null and height is not null and processed_at is not null)),
    constraint property_photos_failed_has_reason
        check (status <> 'failed' or (failure_reason is not null and processed_at is not null)),
    -- Checked at commit, so photos can swap places when a dealer reorders them.
    constraint property_photos_order_unique unique (property_id, sort_order) deferrable initially deferred
);

-- Foreign key (property_id is covered by the unique constraint above).
create index property_photos_dealer_id_idx on property_photos (dealer_id);
