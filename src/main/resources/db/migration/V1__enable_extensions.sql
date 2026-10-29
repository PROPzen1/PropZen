-- Typo-tolerant text search, used for locality suggestions.
-- PostGIS (map search) is enabled later, together with the listings tables.
create extension if not exists pg_trgm;
