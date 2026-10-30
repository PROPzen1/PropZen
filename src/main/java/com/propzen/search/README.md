# search

Customer search and listing pages (public, no login): filters, map area and "near me", sorting, "load more" paging, result and listing caching in Redis, and a per-IP limit. Reads listings only through Listings' public `PublicListings`; filter counts and a relevance score later.

**Owns tables:** none (Redis keys `search:*`)

**Inside `internal/`:** web (public endpoints), cache (Redis-cached answers, cleared when listings stop or start being live)

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
