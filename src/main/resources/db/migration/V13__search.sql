-- Public search: map point and indexes.
--
-- PostGIS can only be switched on by a database superuser, so an admin enables it once per database beforehand
-- (README, "Create the databases"; on AWS it's part of the database setup). This line then just checks it's there.
create extension if not exists postgis;

-- The map pin as a point the database keeps in sync with latitude/longitude by itself (a generated column), so no
-- code ever has to update both. "geography" measures distances in metres on the Earth's surface.
alter table properties
    add column location geography(Point, 4326)
        generated always as (ST_SetSRID(ST_MakePoint(longitude::float8, latitude::float8), 4326)::geography) stored;

-- Only live listings are ever searched, so these indexes cover just those rows (partial indexes): smaller and faster.
-- Map ("search this area") and "near me".
create index properties_live_location_idx on properties using gist (location) where status = 'active';
-- Default sort, newest first, within rent or sale.
create index properties_live_newest_idx on properties (purpose, published_at desc, id desc) where status = 'active';
-- Price sorts within rent or sale.
create index properties_live_price_idx on properties (purpose, price, id) where status = 'active';
-- Filters by locality, then newest first.
create index properties_live_locality_newest_idx on properties (locality_id, purpose, published_at desc, id desc) where status = 'active';
