# location

Master list of states, cities and localities, plus typo-tolerant locality suggestions, and the list of countries used for where customers live.

**Owns tables:** countries, states, cities, localities

**Inside `internal/`:** web, domain, persistence

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
