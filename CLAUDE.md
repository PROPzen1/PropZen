# Propzen — project context for Claude Code

Propzen is a web property marketplace (similar to 99acres) for India. Customers search for property to buy or rent, dealers/brokers list properties and receive enquiries (leads), and admins keep listings clean.

**Status:** architecture and data model are designed. The project foundation is in place (builds, connects to PostgreSQL and Redis, runs Flyway, enforces module boundaries); no feature code yet. The full design is in `docs/architecture.md` (read it before any non-trivial task). Setup and commands: `README.md`.

**About the developer:** this is their first backend architecture. Explain decisions in plain language, say *why* as well as *what*, and propose before making large structural changes.

## Backend stack

- Java 21, Spring Boot 4, Maven (`./mvnw`), built as a **Spring Modulith**: each package directly under `com.propzen` is one module.
- Spring Data JPA (Hibernate) for data access, Flyway for migrations (`src/main/resources/db/migration`), Spring Data Redis, Amazon SQS (ElasticMQ locally).
- `ModularityTests` fails the build on boundary violations. `*IT` tests need local PostgreSQL and Redis and run in `./mvnw verify`.
- Hibernate never changes the schema (`ddl-auto: validate`); every schema change is a new Flyway migration. Never edit a merged migration.
- JPA entities never reference another module's entities; store the other module's id instead.
- Personal settings live in a git-ignored `.env` (see `.env.example`). Production reads every connection setting from the environment.
- A module's top-level package is its public API (what other modules may call or listen to). Everything under its `internal/` package is private to that module.
- Modules: `identity`, `admin`, `location`, `listings`, `media`, `search`, `leads`, `plans`, `notifications`, `queue`, plus a small `shared` package. Each module folder has a README saying what it owns.

## Launch scope (do not exceed without asking)

- **Web application only.** No Android/iOS-specific features.
- **One app server** running the web app, background workers and Redis. Nginx in front for HTTPS.
- **Managed PostgreSQL** (with PostGIS and pg_trgm), kept off the app server, with automatic backups.
- **S3** for property photos. Browser uploads directly via presigned URLs.
- **Queue:** Amazon SQS. Keep queue access behind the `queue` module so it can be swapped.
- **No monitoring tools at launch**, but application logs must be stored for 180 days in India (CERT-In).
- Hosting region: India (AWS Mumbai).
- Target: 500+ concurrent users (about 400 requests/second at peak).

## Not in scope yet — don't add these unless asked

CDN/CloudFront, WAF, load balancer or second server, monitoring/APM/Sentry, OpenSearch, read replicas, Kubernetes/containers/microservices, payment gateway, WhatsApp, push notifications, marketing tools, feature flags, achievements/badges, paid extra listings, security/compliance testing.

## Data model (15 tables)

| Area | Tables |
| --- | --- |
| Location | `countries`, `states`, `cities`, `localities` |
| People and login | `accounts`, `account_roles`, `customer_profiles`, `dealer_profiles`, `sessions` |
| Staff | `admins` |
| Listings | `properties`, `property_photos` |
| Enquiries | `leads` |
| Memberships | `plans`, `dealer_subscriptions` |

Full columns, relationships and indexes: `docs/architecture.md` sections 1–3.

Key facts:
- Customers and dealers share `accounts`; what they can do is in `account_roles` (`customer`, `dealer`; one person can hold both). Role-specific data lives in `customer_profiles` / `dealer_profiles` (one-to-one, keyed by `account_id`).
- Sign-up requires full name, email, mobile and password. Phone is stored in international format with its country code (`+919876543210`); email is unique ignoring case.
- Login is by password (phone or email) or by one-time code. Codes go by SMS to `+91` numbers and by email to every other number — decided by the phone's country code, not by NRI status.
- NRIs are customers whose `customer_profiles.residence_country_id` is not India. It is optional and never defaulted to India.
- `admins` is completely separate from `accounts`, with email + password + two-factor login. Never OTP.
- `property_photos` stores the S3 key (`s3_key`) and upload status, never the image or a full URL.
- `properties.location` is a PostGIS point built from latitude/longitude, for map search.
- `leads.idempotency_key` is unique, so repeated taps can't create duplicate leads.
- Every dealer starts on a Free plan (`dealer_subscriptions` row); `plans.listing_limit` is the only plan feature in v1.

## Rules that must always hold

1. Primary keys are generated `bigint id` (profiles use the parent `account_id`). **Never use phone or email as a key**; they are only unique columns.
2. Hide rows with a `status` column instead of deleting them.
3. Store money as whole rupees in `bigint`. Never floats.
4. Fixed choices (status, role, type) are short text with database CHECK constraints.
5. Index every foreign key, plus the indexes listed in `docs/architecture.md` section 3.
6. Each module owns its tables and exposes functions to other modules (e.g. `listings.getById()`). No module queries another module's tables directly, and no module imports another module's `internal` package.
7. Every "is this dealer allowed to…?" check goes through one function: `plans.canDealer(dealerId, action)`.
8. Photo bytes never pass through the app servers: presigned upload URLs, resized versions created by workers.
9. Slow work (photo processing, SMS, email, lead delivery, expiry) goes through the queue to background workers. Never inside a web request.
10. Sessions, caches, OTPs, pending sign-ups and rate-limit counters live in Redis, never in server memory, so a second server can be added later without code changes.
11. Store a hash of the refresh token in `sessions.token_hash`, never the token. Access tokens are short-lived (about 15 minutes).
12. Listing status changes follow the lifecycle in `docs/architecture.md` section 8; reject any other transition.
13. Passwords are stored only as Argon2id hashes. Password login errors never reveal whether the phone or email exists.
14. An account row is created only after sign-up's one-time code is verified. Changing phone, email or password revokes all sessions.

## Modules

Identity, Admin, Location, Listings, Media, Search, Leads, Plans (plus a shared notifications service used by workers, and the queue module). Ownership table: `docs/architecture.md` section 11.

## Core workflows (details in `docs/architecture.md`)

- Section 4: sign-up (verify by code before the account exists), password and OTP login, forgot password, sessions (active sessions screen, log out other sessions)
- Section 5: dealer posts a property (draft → presigned S3 uploads → worker processing → pending_review)
- Section 6: customer search and browse (indexed PostgreSQL queries, Redis caching, keyset "load more" paging)
- Section 7: customer contacts dealer (idempotency key, 7-day repeat check, lead saved as `new`, delivered by worker)
- Section 8: moderation, listing lifecycle, nightly expiry and cleanup jobs

## Decided

- Backend: Java 21 + Spring Boot 4, Spring Modulith structure, Maven
- Spring Data JPA (Hibernate), Flyway, Spring Data Redis
- Queue: Amazon SQS (Kafka later only if many systems need the same events)
- Sign-up fields, password + OTP login, SMS vs email codes by phone country code
- Phone numbers in international format; NRI residence country on `customer_profiles`; no OCI category; foreign numbers stay unverified

## Open decisions — ask, don't assume

- Listing cooldown model: monthly quota vs fixed number of live listings
- Solo brokers vs agencies (agencies would need an `organizations` table)
- Dealer pricing: subscription, per lead, or both
- Individual owners: own role, or dealers on the Free plan?
- `consents` table for DPDP consent (captured at sign-up); RERA number/QR fields on builder projects

## Keeping things in sync

When the schema or a workflow changes, update `docs/architecture.md` in the same change, and update this file if a rule or decision changes. The images in `docs/diagrams/` predate the 15-table schema and still say "Realty"; the Mermaid diagrams inside `docs/architecture.md` are the current source of truth.
