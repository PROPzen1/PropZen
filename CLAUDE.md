# Propzen — project context for Claude Code

Propzen is a web property marketplace (similar to 99acres) for India. Customers search for property to buy or rent, dealers/brokers list properties and receive enquiries (leads), and admins keep listings clean.

**Status:** architecture and data model are designed. The project foundation is in place (builds, connects to PostgreSQL and Redis, runs Flyway, enforces module boundaries); no feature code yet. The full design is in `docs/architecture.md` (read it before any non-trivial task). Setup and commands: `README.md`.

**About the developer:** this is their first backend architecture. Explain decisions in plain language, say *why* as well as *what*, and propose before making large structural changes.

## Backend stack

- Java 21, Spring Boot 4, Maven (`./mvnw`), built as a **Spring Modulith**: each package directly under `com.propzen` is one module.
- Spring Data JPA (Hibernate) for data access, Flyway for migrations (`src/main/resources/db/migration`), Spring Data Redis, Amazon SQS (ElasticMQ locally), Amazon S3 for photos (**MinIO locally, a stand-in that mimics S3 so the photo flow can be tested end to end**; same code, only the endpoint and keys differ; verify once against real S3 before launch).
- `ModularityTests` fails the build on boundary violations. `*IT` tests need local PostgreSQL and Redis and run in `./mvnw verify`.
- Hibernate never changes the schema (`ddl-auto: validate`); every schema change is a new Flyway migration. Never edit a merged migration.
- JPA entities never reference another module's entities; store the other module's id instead.
- Background work: other modules use only `queue.JobQueue` / `queue.JobHandler` (one queue per `JobType`, retries with growing gaps, then a dead-letter queue); SQS code stays in `queue/internal`. Job handlers must be safe to run twice.
- SMS and email go through `notifications.Notifications`. Locally and in tests the senders only log (`provider: log`); production has no fallback and needs real providers.
- Building blocks any module may use live in `shared`: `shared.phone.PhoneNumbers`, `shared.security.PasswordHasher` and `RefreshTokens`, and `shared.codes.CodeChallenges` / `CodeThrottle` for every one-time code (each module defines its own `ChallengePurpose`, e.g. `identity:signup`, `admin:login`). Never write a second code mechanism; add a purpose instead.
- Forgot password (`/api/v1/auth/password-reset/*`) must never reveal whether an account exists: same answers for unknown, suspended and deleted accounts, and no code sent for them.
- Shared Redis helpers: `shared.redis.RateLimiter` and `ExpiringCounters`. Every Redis key is prefixed with its module name and expires.
- Personal settings live in a git-ignored `.env` (see `.env.example`). Production reads every connection setting from the environment.
- A module's top-level package is its public API (what other modules may call or listen to). Everything under its `internal/` package is private to that module.
- Modules: `identity`, `admin`, `location`, `listings`, `media`, `search`, `leads`, `plans`, `consent`, `notifications`, `queue`, plus a small `shared` package. Each module folder has a README saying what it owns.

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

## Data model (18 tables)

| Area | Tables |
| --- | --- |
| Location | `countries`, `states`, `cities`, `localities` |
| People and login | `accounts`, `account_roles`, `customer_profiles`, `dealer_profiles`, `sessions` |
| Staff | `admins`, `admin_sessions` |
| Listings | `properties`, `property_photos` |
| Enquiries | `leads` |
| Memberships | `plans`, `dealer_subscriptions` |
| Consent | `policy_versions`, `consents` |

Full columns, relationships and indexes: `docs/architecture.md` sections 1–3.

Key facts:
- Customers and dealers share `accounts`; what they can do is in `account_roles` (`customer`, `dealer`; one person can hold both). Role-specific data lives in `customer_profiles` / `dealer_profiles` (one-to-one, keyed by `account_id`).
- Customers and dealers sign up on separate forms (`/api/v1/auth/signup/customer`, `/signup/dealer`) that share one code flow (`/signup/resend`, `/signup/verify`). Both require full name, email, mobile and password; the backend checks password length 8–64 and leaves strength checks to the UI. Phone is stored in international format with its country code (`+919876543210`); email is unique ignoring case.
- Login is by password (phone or email) or by one-time code. Codes go by SMS to `+91` numbers and by email to every other number — decided by the phone's country code, not by NRI status.
- Sign-up records consent: the form sends the ids of the current Terms and Privacy versions (`GET /api/v1/policies/current`); verifying the code creates the account and one `consents` row per policy in one transaction. Policy texts are never edited (new version instead) and consents are never deleted (`withdrawn_at`); the database enforces both.
- Sign-up checks run in a fixed order: fields → phone → policies current → rate limits → already registered. Successes return `200`; errors are problem details with a stable `code` and, for invalid input, an `errors` map.
- Mobile numbers are sent with an ISO country code (`IN`); `GET /api/v1/countries` gives dialling codes for display.
- Places: other modules use Location's `Places` API (active cities, locality suggestions, `findActiveLocality`). Launch cities are Delhi NCR (7); localities are a DRAFT list of corridors and named areas, reviewed via `docs/data/ncr-localities.csv`. Place changes are new migrations; retire with `status = inactive`, never delete.
- NRIs are customers whose `customer_profiles.residence_country_id` is not India. It is optional and never defaulted to India.
- `admins` is completely separate from `accounts`: own endpoints (`/api/v1/admin/**`), own token secret (`ADMIN_TOKEN_SECRET`), login is email + password then an SMS code, sessions end 12 hours after login. No admin sign-up: the first admin comes from `--create-admin` (refuses once any admin exists) and sets their password by SMS code.
- Admin dashboard lists (`POST /api/v1/admin/customers/search`, `/dealers/search`) are built from public APIs only: Identity's `AccountDirectory`, Plans' `currentPlans`, Location's `Countries`. Suspended and deleted accounts are hidden unless asked for. Every list uses `shared.paging.PageResult`.
- Admin decides dealer applications only through Identity's public `DealerReviews`; Identity publishes `DealerApproved` / `DealerRejected` after commit, which other modules (Notifications now, Plans next) react to.
- `property_photos` stores S3 keys (`upload_key`, `photo_key`) and processing status, never the image or a full URL.
- Listings: no drafts (created at submit, `pending_review`); one purpose (`sale`/`rent`) per listing; types `apartment`, `builder_floor`, `independent_house`, `plot`, `commercial_office`, `commercial_shop`; map pin stored as two columns `latitude`/`longitude` (PostGIS point comes with Search); type-specific fields in `details`, checked per type by `ListingChecks`.
- Photos (P3): presigned `PUT` uploads into `uploads/{dealerId}/` (1-day S3 lifecycle rule) with no database rows; upload keys sent with the listing in order, first is the cover; 4 to 15 JPEGs up to 10 MB; `property_photos` rows (dealer_id, property_id, order) created in the listing's transaction, jobs queued after commit; the worker makes JPEG large/medium/thumb from pixels (no metadata), copies the original byte for byte (private), and does **not** rotate. S3 checks run before the database transaction. Only the `media` module talks to S3; Listings uses `media.ListingPhotos`.
- Listing review (P4): admins decide through Listings' public `ListingReviews` (`/api/v1/admin/listings/*`); approve needs at least 4 ready photos; reject needs a reason (10 to 500 characters); the listing row is locked while deciding, first decision wins. Rejected listings are fixed and resubmitted with `PUT` (back to `pending_review`, needs a free slot). Dealers pause / resume / mark sold (`sold` also means rented). Live listings can't be edited yet. The dealer is alerted after commit via Identity's `ContactRoutes` and `Notifications`. Events: `ListingApproved`, `ListingRejected`, `ListingPublished`, `ListingUnpublished`.
- Search (built): public, no login. `GET /api/v1/listings/{id}` and `POST /api/v1/listings/search` live in the `search` module (web + Redis cache); the data comes from Listings' public `PublicListings` (plain SQL with PostGIS and keyset paging). Only `active` listings, only ready photos, dealer name and company only; anything not live is 404. `properties.location` is a PostGIS point generated from latitude/longitude. PostGIS needs a superuser to enable once per database (README).
- Leads (built): `POST /api/v1/listings/{id}/leads` (customers only; live listings only; not their own; `shareContact: true` required and stored as `contact_shared_at`). `request_id` is unique per customer (double taps), repeats within 7 days return the earlier lead, 20 new enquiries per customer per hour. Customers never see the dealer's phone or email; the dealer's inbox shows the customer's name, phone and email. Delivery claims the lead with one conditional SQL update (one message even if the job runs twice), and `LeadSweeper` (`@Scheduled`, off in tests) re-queues undelivered leads. Leads reads other modules only through `ListingLookups`, `CustomerContacts`, `PublicDealers`, `ContactRoutes` and `Notifications`.
- The dealer form adds `companyName` (optional) and `reraNumber` (required; tidied to capitals and checked only for characters and length after tidying; not unique). A dealer sign-up gives only the dealer role and no customer profile.
- Dealers start with `dealer_profiles.status = pending_review` and an active account: they can log in but can't act as dealers until an admin approves them (`approved`; `rejected` comes with a reason and can be resubmitted). Account status (can log in) and dealer status (can act as a dealer) are separate on purpose.
- A dealer's Free plan (`dealer_subscriptions` row, listing limit 10, never expires) starts when an admin approves them, inside the approval transaction (Plans listens for `DealerApproved`). At most one active subscription per dealer; what the limit counts is in rule 7.
- **Temporary demo data:** `V15__demo_data.sql` inserts demo accounts, listings, photos rows and enquiries only when the Flyway placeholder `demo_data` is `true` (local profile only; `false` in tests and production). Photo files live in `demo-data/photos/` and are copied into MinIO at startup by `media`'s `DemoPhotosUpload`. To remove it, add a migration that deletes the rows; never delete or edit V15. Details: `demo-data/README.md`.

## Rules that must always hold

1. Primary keys are generated `bigint id` (profiles use the parent `account_id`). **Never use phone or email as a key**; they are only unique columns.
2. Hide rows with a `status` column instead of deleting them.
3. Store money as whole rupees in `bigint`. Never floats.
4. Fixed choices (status, role, type) are short text with database CHECK constraints.
5. Index every foreign key, plus the indexes listed in `docs/architecture.md` section 3.
6. Each module owns its tables and exposes functions to other modules (e.g. `listings.getById()`). No module queries another module's tables directly, and no module imports another module's `internal` package.
7. Every "is this dealer allowed to…?" check goes through one function: `plans.canDealer(dealerId, action, listingsInUse)`, which requires the dealer to be approved and have a plan, and checks the limit. Listings counts slots in use (`pending_review`, `active`, `paused`) and passes them in (Plans must not depend on Listings). Posting holds a per-dealer lock so two submits can't both take the last slot.
8. Photo bytes never pass through the app servers: presigned upload URLs, resized versions created by workers.
9. Slow work (photo processing, SMS, email, lead delivery, expiry) goes through the queue to background workers. Never inside a web request.
10. Sessions, caches, OTPs, pending sign-ups and rate-limit counters live in Redis, never in server memory, so a second server can be added later without code changes.
11. Store a hash of the refresh token in `sessions.token_hash`, never the token. Access tokens last 1 hour, refresh tokens 30 days (renewed on each use, rotated, reuse revokes the session). Tokens travel in the response body and `Authorization: Bearer` header, never cookies.
15. Every endpoint needs a valid access token unless listed as public in `shared/security/SecurityConfiguration`. Dealer actions must check `identity.Dealers.isApproved()` (through `plans.canDealer()` once Plans exists); dealer status is never put in the token.
12. Listing status changes follow the lifecycle in `docs/architecture.md` section 8; reject any other transition.
13. Passwords are stored only as Argon2id hashes. Password login errors never reveal whether the phone or email exists.
14. An account row is created only after sign-up's one-time code is verified. Changing or resetting the password revokes all sessions. Email and phone can never be changed.
16. Profiles: `GET/PUT /api/v1/customer/profile` (name, residence country, preferred city, budget) and `GET/PUT /api/v1/dealer/profile` (name, company, RERA). PUT saves the whole form. An approved dealer's profile is fully locked.

## Modules

Identity, Admin, Location, Listings, Media, Search, Leads, Plans, Consent (plus a shared notifications service used by workers, and the queue module). Ownership table: `docs/architecture.md` section 11.

## Core workflows (details in `docs/architecture.md`)

- Section 4: sign-up (verify by code before the account exists; verifying logs the user in), password login, tokens and sessions, who can do what, forgot password, active sessions screen
- Section 5: dealer posts a property (presigned S3 uploads → submit with photo keys → pending_review → worker processing)
- Section 6: customer search and listing pages (partial indexes, PostGIS, Redis caching, keyset "load more" paging)
- Section 7: customer contacts dealer (request id, 7-day repeat check, consent to share contacts, lead saved as `new`, claimed and delivered by a worker, sweeper)
- Section 8: admin listing review, listing lifecycle (pause/resume/sold), future automatic checks and expiry

## Decided

- Backend: Java 21 + Spring Boot 4, Spring Modulith structure, Maven
- Spring Data JPA (Hibernate), Flyway, Spring Data Redis
- Queue: Amazon SQS (Kafka later only if many systems need the same events)
- Sign-up fields, password login (OTP login is future scope), SMS vs email codes by phone country code
- Tokens in the response body; access 1 hour, refresh 30 days
- Phone numbers in international format; NRI residence country on `customer_profiles`; no OCI category; foreign numbers stay unverified
- Separate customer and dealer sign-up; dealers need admin approval before acting as dealers; Free plan starts on approval

## Open decisions — ask, don't assume

- Paid plans, plan changes, expiry, payments
- Solo brokers vs agencies (agencies would need an `organizations` table)
- Dealer pricing: subscription, per lead, or both
- Individual owners: own role, or dealers on the Free plan?
- RERA number/QR fields on builder projects
- Sign-up reveals "already registered" (rate limits only slow scanning); revisit an always-"code sent" design later
- Real Terms and Privacy Policy texts (DRAFT placeholders until a lawyer reviews them)
- Dealer type, dealer city of operation, dealer document uploads (future scope)

## Keeping things in sync

When the schema or a workflow changes, update `docs/architecture.md` in the same change, and update this file if a rule or decision changes. When an API's request or response changes, regenerate the frontend API guide (`docs/api/README.md`). The images in `docs/diagrams/` predate the 15-table schema and still say "Realty"; the Mermaid diagrams inside `docs/architecture.md` are the current source of truth.
