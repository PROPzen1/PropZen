# Propzen: Architecture Documentation

Last updated: Oct 28, 2026

Propzen is a web property marketplace: customers search for property to buy or rent, dealers list properties and receive enquiries, and admins keep listings clean. This document starts with the database, walks through each user workflow, and then covers the launch architecture, how it handles 500+ concurrent users, and what can wait until later.

## 1. Database schema at a glance

Propzen stores everything in 18 tables, grouped into seven areas. The `accounts` table sits in the middle: almost every other table points back to it. Each arrow below means "this table points to that one": the table at the start of the arrow stores the other table's `id` in one of its columns.

```mermaid
flowchart LR
    subgraph LOC[Location]
        direction TB
        LO[localities] --> CI[cities]
        CI --> ST[states]
        CO[countries]
    end
    subgraph PPL[People and login]
        direction TB
        AR[account_roles] --> AC[accounts]
        CP[customer_profiles] --> AC
        DP[dealer_profiles] --> AC
        SE[sessions] --> AC
    end
    subgraph LIST[Listings]
        direction TB
        PH[property_photos] --> PR[properties]
    end
    subgraph ENQ[Enquiries]
        LE[leads]
    end
    subgraph STAFF[Staff]
        AD[admins]
        AS[admin_sessions] --> AD
    end
    subgraph MEM[Memberships]
        direction TB
        DS[dealer_subscriptions] --> PL[plans]
    end
    subgraph CNS[Consent]
        direction TB
        CN[consents] --> PV[policy_versions]
    end
    PR -->|posted by| AC
    PR -->|located in| LO
    PR -->|reviewed by| AD
    LE -->|about| PR
    LE -->|from customer, to dealer| AC
    DS -->|belongs to dealer| AC
    CP -->|preferred city| CI
    CP -->|lives in| CO
    DP -->|reviewed by| AD
    CN -->|given by| AC
```

### How the tables connect

- **Location:** each locality belongs to a city, and each city to a state. Every property points to one locality, so search by place never relies on free-typed addresses. `countries` is a separate reference list used only for where a customer lives; properties are always in India, so states and cities do not point to it.
- **People and login:** `accounts` holds one row per person who logs in, customers and dealers alike. `account_roles` says what each person may do, and one person can be both a customer and a dealer. `customer_profiles` and `dealer_profiles` hold details that only one kind of user needs; a dealer profile also records whether an admin has approved the dealer; a customer profile records the country the customer lives in, which is how NRIs are identified. `sessions` holds one row per logged-in browser.
- **Staff:** `admins` is a separate table with its own login, so a customer account can never become an admin. Admins connect to the rest only by reviewing properties and dealer applications.
- **Listings:** each property is posted by one dealer account and sits in one locality. It has many photos, and each photo row points back to its property. The photo files themselves live in S3.
- **Enquiries:** a lead links three things: the customer who asked, the property they asked about, and the dealer who receives it.
- **Memberships:** each dealer subscription links one dealer to one plan, with start and end dates.
- **Consent:** `policy_versions` holds every published version of the Terms of Use and Privacy Policy, and `consents` records which account agreed to which version, when and from where. Both are permanent records.

### Terms used in this document

| Term | Meaning |
| --- | --- |
| Table | A list of records of one kind, like a spreadsheet tab |
| Column | One piece of information each record has, like `price` |
| Primary key (PK) | The column that uniquely identifies each row, usually `id` |
| Foreign key (FK) | A column that stores another table's `id`, which is how tables connect |
| One-to-many | One row links to many rows, for example one property has many photos |
| One-to-one | One row links to at most one row, for example one account has at most one dealer profile |
| Index | A lookup structure that lets the database find rows quickly without reading the whole table |

## 2. Database foundation: tables and columns

This diagram shows the same 18 tables with their columns. Column names are what the code reads and writes, and the table after the diagram points out the few columns that need special care.

```mermaid
erDiagram
    COUNTRIES ||--o{ CUSTOMER_PROFILES : "home of"
    STATES ||--|{ CITIES : contains
    CITIES ||--|{ LOCALITIES : contains
    LOCALITIES ||--o{ PROPERTIES : "located in"
    ACCOUNTS ||--|{ ACCOUNT_ROLES : holds
    ACCOUNTS ||--o| CUSTOMER_PROFILES : "has if customer"
    ACCOUNTS ||--o| DEALER_PROFILES : "has if dealer"
    ACCOUNTS ||--o{ SESSIONS : "logs in via"
    ACCOUNTS ||--o{ PROPERTIES : posts
    PROPERTIES ||--o{ PROPERTY_PHOTOS : has
    PROPERTIES ||--o{ LEADS : receives
    ACCOUNTS ||--o{ LEADS : "sends as customer"
    ACCOUNTS ||--o{ LEADS : "gets as dealer"
    ADMINS ||--o{ PROPERTIES : reviews
    ADMINS ||--o{ DEALER_PROFILES : reviews
    ADMINS ||--o{ ADMIN_SESSIONS : "logs in via"
    PLANS ||--o{ DEALER_SUBSCRIPTIONS : "chosen in"
    ACCOUNTS ||--o{ DEALER_SUBSCRIPTIONS : "subscribes via"
    ACCOUNTS ||--o{ CONSENTS : gives
    POLICY_VERSIONS ||--o{ CONSENTS : "agreed to in"

    COUNTRIES {
        bigint id PK
        text iso_code UK
        text name
    }
    STATES {
        bigint id PK
        text name
        text code UK
    }
    CITIES {
        bigint id PK
        bigint state_id FK
        text name
        text code UK
    }
    LOCALITIES {
        bigint id PK
        bigint city_id FK
        text name
        text_array other_spellings
    }
    ACCOUNTS {
        bigint id PK
        text phone UK
        text full_name
        text email UK
        text password_hash
        text status
        timestamp phone_verified_at
        timestamp email_verified_at
        timestamp password_changed_at
        timestamp created_at
        timestamp updated_at
        timestamp last_login_at
    }
    ACCOUNT_ROLES {
        bigint account_id PK, FK
        text role PK
        timestamp granted_at
    }
    CUSTOMER_PROFILES {
        bigint account_id PK, FK
        bigint preferred_city_id FK
        bigint residence_country_id FK
        bigint budget_min
        bigint budget_max
    }
    DEALER_PROFILES {
        bigint account_id PK, FK
        text company_name
        varchar rera_number
        text status
        timestamp submitted_at
        timestamp reviewed_at
        bigint reviewed_by FK
        text rejection_reason
    }
    SESSIONS {
        bigint id PK
        bigint account_id FK
        text token_hash UK
        text previous_token_hash
        text login_method
        text device_name
        text platform
        text ip_address
        text approx_city
        timestamp created_at
        timestamp last_active_at
        timestamp expires_at
        timestamp revoked_at
    }
    ADMINS {
        bigint id PK
        text email UK
        text name
        text phone UK
        text password_hash
        text status
        timestamp last_login_at
    }
    ADMIN_SESSIONS {
        bigint id PK
        bigint admin_id FK
        text token_hash UK
        text previous_token_hash
        text device_name
        text ip_address
        timestamp last_active_at
        timestamp expires_at
        timestamp revoked_at
    }
    PROPERTIES {
        bigint id PK
        bigint posted_by FK
        bigint locality_id FK
        text purpose
        text property_type
        text title
        text description
        text address_line
        bigint price
        int area_sqft
        int bhk
        numeric latitude
        numeric longitude
        geography location
        jsonb details
        text status
        timestamp submitted_at
        bigint reviewed_by FK
        timestamp reviewed_at
        text rejection_reason
        timestamp published_at
        timestamp paused_at
        timestamp sold_at
        timestamp created_at
        timestamp updated_at
    }
    PROPERTY_PHOTOS {
        bigint id PK
        bigint property_id FK
        bigint dealer_id FK
        text upload_key UK
        text photo_key UK
        int sort_order
        text status
        int size_bytes
        int width
        int height
        text failure_reason
        timestamp created_at
        timestamp processed_at
    }
    LEADS {
        bigint id PK
        bigint property_id FK
        bigint customer_id FK
        bigint dealer_id FK
        text request_id
        text message
        text status
        int delivery_attempts
        timestamp claimed_at
        timestamp contact_shared_at
        timestamp created_at
        timestamp delivered_at
        timestamp seen_at
    }
    PLANS {
        bigint id PK
        text code UK
        text name
        bigint price
        int duration_days
        int listing_limit
        boolean on_sale
    }
    DEALER_SUBSCRIPTIONS {
        bigint id PK
        bigint dealer_id FK
        bigint plan_id FK
        timestamp starts_at
        timestamp ends_at
        text status
        text payment_ref
    }
    POLICY_VERSIONS {
        bigint id PK
        text policy_type
        text version
        text content
        text content_sha256
        timestamp effective_from
    }
    CONSENTS {
        bigint id PK
        bigint account_id FK
        bigint policy_version_id FK
        timestamp given_at
        text ip_address
        timestamp withdrawn_at
    }
```

PK is the primary key, FK links to another table, and UK must be unique. The labelled lines read as sentences, for example "an account posts properties" or "a property receives leads."

### What each table holds

| Area | Table | Holds | Key notes |
| --- | --- | --- | --- |
| Location | countries | Every country, loaded once from the ISO standard list | `iso_code` such as "IN" or "AE". Used for where a customer lives and for the country picker next to a mobile number; the countries endpoint adds each country's dialling code (`+91`) from libphonenumber |
| Location | states | All 28 states and 8 union territories | `code` such as "HR" or "DL"; `type` is `state` or `union_territory` |
| Location | cities | Cities Propzen operates in | `code` such as "GGN"; `status` `active` or `inactive` switches cities on without deleting. Launch: the Delhi NCR cities Delhi, Gurugram, Noida, Greater Noida, Ghaziabad, Faridabad and Meerut |
| Location | localities | Named areas and corridors within a city | `other_spellings` catches "Noida Extension" for "Greater Noida West"; unique per city by name; retired localities are set `inactive`, never deleted. The launch list (317, no sectors) is a DRAFT to be checked by the team: `docs/data/ncr-localities.csv` |
| People | accounts | One row per person who logs in (customers and dealers) | Full name, email, mobile and password are all required at sign-up. Phone is stored in international format with its country code (`+919876543210`) and is unique but never the primary key. Email is unique, ignoring upper/lower case. Only a password hash is stored. `status` is `active`, `suspended` or `deleted` |
| People | account_roles | Each role a person holds | `customer` or `dealer`; one person can have both |
| People | customer_profiles | Customer-only details | Preferred city, budget in whole rupees, and `residence_country_id`: India means Indian resident, any other country means NRI. Empty until the customer tells us; never defaulted to India |
| People | dealer_profiles | Dealer-only details | Company name (optional) and RERA number (required, `varchar(60)`; the app stores it trimmed and in capitals and checks only its characters and length, since formats differ by state, and an admin checks the number itself; the database has no format check; not unique, because agents of one agency may share the firm's registration), and the admin review: `status` is `pending_review`, `approved` or `rejected`, with who reviewed it, when, and why it was rejected. Only approved dealers can act as dealers |
| People | sessions | One row per logged-in browser | Powers the "active sessions" screen; stores a hash of the token, never the token; `login_method` is `password`, `sms_otp` or `email_otp` |
| Staff | admins | Internal staff | Email (unique, ignoring case), Indian mobile (for SMS codes), Argon2id password hash (empty until the admin sets it by SMS code), `status` `active` or `suspended`. Separate from accounts |
| Staff | admin_sessions | One row per logged-in admin browser | Like `sessions`, but ends 12 hours after login however active it is |
| Listings | properties | Every listing | `purpose` `sale` or `rent` (one per listing); `property_type` `apartment`, `builder_floor`, `independent_house`, `plot`, `commercial_office`, `commercial_shop`; `price` in whole rupees (monthly for rent); `bhk` in its own column for homes only (the database checks this); map pin as two columns `latitude`/`longitude`; `details` holds type-specific fields; `status` follows section 8. No drafts. Review: `reviewed_by` (admin), `reviewed_at`, `rejection_reason` (only while `rejected`, 10 to 500 characters, cleared on resubmit); `published_at` (first went live), `paused_at`, `sold_at`; the database checks each status has its dates. Expiry and the PostGIS map point come with the steps that need them |
| Listings | property_photos | One row per photo of a listing | Created together with the listing (or when it's edited), never at upload. `upload_key` (unique, so an upload can't be used twice) and `photo_key` (its permanent S3 folder); `sort_order` 0 is the cover (unique per listing, checked at commit so photos can swap places); `status` `processing`, `ready` or `failed` (with `failure_reason` for the dealer). Stores S3 keys only, never images or full URLs |
| Enquiries | leads | Each customer enquiry to a dealer | `request_id` is unique per customer, so a double tap can't create two leads; `dealer_id` is copied from the listing; `status` `new`, `delivering`, `delivered` or `failed` (after 5 attempts; the lead stays in the inbox); `contact_shared_at` records the customer agreeing to share their details with the dealer; `seen_at` when the dealer first opened it; a customer can't enquire about their own listing (database check) |
| Memberships | plans | Plan definitions | `code` is a stable name such as `free`. For now only Free: price 0, `listing_limit` 10, `duration_days` empty (never expires). What the limit counts is decided with Listings |
| Consent | policy_versions | Every published version of the Terms of Use and Privacy Policy | `policy_type` is `terms` or `privacy`. The newest version already in effect is the current one. `content_sha256` is a fingerprint of the text that proves it hasn't changed; the database refuses edits, so a change is always a new version |
| Consent | consents | Who agreed to which policy version, when and from which IP address | Written in the same transaction as the new account. Never deleted; withdrawing consent sets `withdrawn_at`, once (the database enforces both) |
| Memberships | dealer_subscriptions | Which dealer is on which plan, and until when | `status` `active`, `expired` or `cancelled`; at most one active per dealer (database rule). Free starts when an admin approves the dealer, in the same transaction as the approval; `ends_at` is empty for Free |

## 3. Database rules and indexes

Six rules apply to every table, and twelve indexes keep the busiest queries fast at 500+ concurrent users.

### Rules for every table

| Rule | Why |
| --- | --- |
| Primary key is a generated `bigint id`, or the parent's id for one-to-one profile tables | IDs never change; phone numbers do |
| Every table has `created_at`; edited tables also have `updated_at` | Auditing and cache refreshes |
| Rows are hidden with a `status` column, not deleted | Leads, history and reports keep making sense |
| Money is whole rupees in `bigint` | No rounding errors |
| Fixed choices (status, role, type) are short text checked by the database | Readable data; invalid values rejected |
| Every foreign key column is indexed | Lookups and joins stay fast |

### Indexes

| Table | Index | Serves |
| --- | --- | --- |
| properties | (status, locality_id, purpose, property_type, price) | Filter searches |
| properties | Spatial index on `location` (PostGIS), live listings only | Map and "near me" search |
| properties | (purpose, published_at, id), (purpose, price, id), (locality_id, purpose, published_at, id), live listings only | Customer search sorted newest first or by price, with "load more" paging |
| properties | (posted_by, status) | Dealer's listings and limit checks |
| properties | (locality_id), (reviewed_by) | Foreign keys |
| properties | (status, submitted_at) | Admin review queue, oldest first |
| property_photos | (property_id, sort_order), unique; (dealer_id) | A listing's photos in order; foreign key |
| leads | (dealer_id, created_at) | Dealer lead inbox, newest first |
| leads | (customer_id, property_id, created_at) | Repeat-enquiry check |
| leads | (customer_id, created_at), (property_id) | Customer's "My enquiries"; foreign key |
| leads | (created_at) for undelivered leads only | The sweeper |
| leads | Unique on (`customer_id`, `request_id`) | Double-tap protection |
| sessions | Unique on `token_hash`; (account_id) | Token refresh; active-sessions screen |
| accounts | Unique on `phone`; unique on lower-cased `email` | Login by phone or email; one account per phone and per email |
| localities | Trigram index on `name` and `other_spellings` (through the immutable function `locality_search_text`); unique on (`city_id`, lower(`name`)) | Locality suggestions that tolerate typos |
| dealer_subscriptions | (dealer_id, status, ends_at) | Current-plan lookup |
| dealer_profiles | (status, submitted_at) | Admin's dealer review queue, oldest first |
| consents | (account_id); (policy_version_id); unique on (account_id, policy_version_id) while not withdrawn | A person's consents; who agreed to a version; no duplicate active consent |

With one server, the app's own database connection pool is enough. A separate connection pooler (PgBouncer) becomes necessary only once several servers share the database.

## 4. Workflow: sign-up, login and sessions

Customers and dealers sign up on separate forms. Both ask for full name, email, mobile number and password, and the dealer form adds business details. Both prove they own the phone (or, for a foreign number, the email) with a one-time code before the account exists. After that they log in with a password (logging in with a one-time code is planned for later). Verifying sign-up and every login create one `sessions` row for that browser and return an access token (1 hour) and a refresh token (30 days, renewed on every use). Every request also checks that the session is still active, so logging out or removing a session stops its tokens at once.

### Where one-time codes are sent

The phone number's country code decides, not whether the person is an NRI. At login we don't know someone's residence yet, but we always know the number they typed.

| Phone number | Code sent by |
| --- | --- |
| Starts with `+91` | SMS |
| Any other country code | Email, to the account's verified address |

An NRI who kept an Indian number gets SMS; anyone who switches to a `+91` number moves to SMS automatically.

### Sign-up

```mermaid
sequenceDiagram
    participant B as Browser
    participant App as Web app
    participant R as Redis
    participant Q as Queue
    participant W as Worker
    participant DB as PostgreSQL
    B->>App: GET current policies (Terms, Privacy)
    B->>App: full name, email, mobile + country, password, accepted policy ids
    App->>App: check fields, normalise phone
    App->>DB: accepted policies are exactly the current ones?
    App->>R: sign-up rate limit ok for phone, email and IP?
    App->>DB: phone or email already registered?
    App->>R: keep pending sign-up + code for 10 minutes
    App->>Q: job: send code (SMS if +91, else email)
    Q->>W: send code
    W-->>B: code by SMS or email
    B->>App: enters code
    App->>R: code matches?
    App->>DB: one transaction: account (+ verified phone or email), role, profile, consent rows
    App->>DB: insert sessions row (login_method, browser, city, token hash)
    App-->>B: access token (1 hour) + refresh token (30 days)
```

The account row is created only after the code is correct. Until then the pending sign-up waits in Redis, so nobody can claim someone else's phone number or leave half-made accounts behind.

#### Sign-up API (customer)

| Step | Call | Success (`200`) |
| --- | --- | --- |
| Load the form | `GET /api/v1/policies/current` and `GET /api/v1/countries` | The current Terms and Privacy versions; countries with ISO and dialling codes |
| Submit the customer form | `POST /api/v1/auth/signup/customer` with `fullName`, `email`, `mobile`, `mobileCountryCode` (ISO code such as `IN`), `password`, `acceptedPolicyIds` | `signupId`, `channel` (`sms` or `email`), `sentTo` (masked, e.g. `+91 98*****210`), `resendAfterSeconds`, `expiresInSeconds` |
| Submit the dealer form | `POST /api/v1/auth/signup/dealer` with the customer fields plus `companyName` (optional) and `reraNumber` (required) | The same as the customer form |
| Resend the code | `POST /api/v1/auth/signup/resend` with `signupId` (either kind) | The same as submitting the form |
| Enter the code | `POST /api/v1/auth/signup/verify` with `signupId`, `code` (either kind) | Tokens plus `account`: `accountId`, `fullName`, `roles` (`customer` or `dealer`), and for dealers `dealerStatus: pending_review`. The person is logged in. |

Submitting the form runs these checks in order and stops at the first that fails. **Rate limits come before "already registered"**, so the "already registered" answer can't be collected for thousands of numbers quickly.

| Check | Failure |
| --- | --- |
| Fields present and well-formed; password 8 to 64 characters | `400 validation_failed`, every bad field listed in `errors` |
| Mobile number real and a mobile, for the chosen country | `400 validation_failed`, error on `mobile` |
| Dealers only: RERA number, after tidying spaces, is 5 to 60 letters, digits, spaces, `/`, `-` or `.` | `400 validation_failed`, error on `reraNumber` |
| Accepted policy ids are exactly the current versions | `409 policies_changed` |
| Rate limits | `429 too_many_requests`, with `Retry-After` |
| Mobile or email already has an account | `409 already_registered`, error on `mobile` or `email` |

Entering the code can fail with `400 wrong_code` (with `attemptsLeft`), `410 too_many_attempts` (the sign-up is thrown away), `410 signup_expired`, or `409 already_registered` if someone took the phone or email in the meantime.

Every error uses the standard problem-details JSON (RFC 9457) plus a stable `code` the UI switches on and, for invalid input, an `errors` map from field name to message.

### Login, tokens and sessions

| Endpoint | Request | Success (`200`) |
| --- | --- | --- |
| `POST /api/v1/auth/login/password` | `identifier` (mobile number or email), `mobileCountryCode` (ISO, defaults to `IN`; ignored for emails), `password` | Tokens and account (below) |
| `POST /api/v1/auth/refresh` | `refreshToken` | A new pair of tokens and the account; the old refresh token stops working |
| `POST /api/v1/auth/logout` | `Authorization: Bearer <accessToken>` | Ends the current session |
| `GET /api/v1/me` | `Authorization: Bearer <accessToken>` | `accountId`, `fullName`, `roles`, and for dealers `dealerStatus` (and `rejectionReason` when rejected) |

Sign-up verify, login and refresh all return the same body: `tokenType` (`Bearer`), `accessToken`, `accessTokenExpiresIn` (3600), `refreshToken`, `refreshTokenExpiresIn` (2592000) and `account`. **Tokens travel in the response body and the `Authorization` header, never in cookies**: the UI keeps the access token in memory and the refresh token in storage, and because browsers never send the tokens on their own, no CSRF protection is needed. The API allows calls only from the UI's own address (CORS, a setting).

| Token | What it is | Lifetime |
| --- | --- | --- |
| Access token | A signed JWT naming the account, the session and the roles. Checked on every request without the database. | 1 hour |
| Refresh token | 32 random bytes; the database keeps only its SHA-256 hash in `sessions.token_hash` | 30 days, renewed on every refresh |

**Every authenticated request** checks the token's signature and expiry, then asks Redis whether its session is still active (falling back to the `sessions` table if Redis doesn't know). Logout, reuse detection and suspension mark the session ended in Redis, so its access token is refused at once, not when it expires.

**Refresh token rotation:** each refresh swaps in a new refresh token and keeps the old one's hash in `previous_token_hash`. If that old token is ever used again, someone kept a copy, so the whole session is revoked. Two refreshes racing with the same token can't both succeed.

| Error | When |
| --- | --- |
| `401 invalid_credentials` | Wrong phone/email or password; one message for both, and an unknown account takes as long to answer as a wrong password |
| `429 too_many_attempts` | 5 wrong passwords for one phone/email within 15 minutes, or 50 attempts from one IP within 10 minutes; with `Retry-After` |
| `403 account_suspended` | The password was right but the account is suspended (only ever shown to the real owner) |
| `401 session_expired` | Refresh token unknown, expired, revoked or reused |
| `401 unauthenticated` | Missing, invalid or expired access token, or the session has ended |

### Forgot password

| Endpoint | Request | Success (`200`) |
| --- | --- | --- |
| `POST /api/v1/auth/password-reset/start` | `identifier` (mobile or email), `mobileCountryCode` (defaults to `IN`) | `resetId`, `resendAfterSeconds`, `expiresInSeconds` |
| `POST /api/v1/auth/password-reset/resend` | `resetId` | The same |
| `POST /api/v1/auth/password-reset/complete` | `resetId`, `code`, `newPassword` (8 to 64) | Tokens and account, as for login |

- **Never reveals whether an account exists.** Start and resend answer the same for every identifier, and the UI says "If an account exists, we've sent a code to its registered mobile number or email". For an unknown, suspended or deleted account a reset is still created and wrong-code answers look identical, but no code is sent and it can never complete.
- **The code follows the account's phone, not what was typed:** SMS for a `+91` phone, email otherwise. An Indian user who types their email still gets an SMS, because only the phone was proven at sign-up.
- **Completing, in one transaction:** the new password hash and `password_changed_at` are saved, every session of the account is ended (database and Redis), wrong-password counts are cleared, and a new session starts on this device (`login_method` `sms_otp` or `email_otp`).
- **"Your password was changed" alert** by SMS or email, sent only after the change is saved.
- Errors: `400 wrong_code` (with `attemptsLeft`), `410 too_many_attempts`, `410 reset_expired`, `429 too_many_requests`, `400 validation_failed`.

**One-time codes are one shared mechanism** for every purpose (sign-up and password reset now, OTP login later): the waiting request is parked in Redis under `identity:code:{purpose}:{id}`, the code is stored only as a keyed hash, at most 5 wrong guesses, usable once, everything expires after 10 minutes. Each purpose has its own keys and its own rate limits, so a sign-up code can never complete a password reset.

### Profiles

| Endpoint | Request | Success (`200`) |
| --- | --- | --- |
| `GET /api/v1/customer/profile` | Customer token | `fullName`, `email` + `emailVerified`, `phone` + `phoneVerified`, `residenceCountry` (ISO code and name) and `nri`, `budgetMin`, `budgetMax`, `signedUpAt`, `lastLoginAt` |
| `PUT /api/v1/customer/profile` | `fullName`, `residenceCountry` (ISO code, or `null` to clear), `budgetMin`, `budgetMax` (whole rupees, min ≤ max) | The saved profile |
| `GET /api/v1/dealer/profile` | Dealer token | Personal details (as above) plus `companyName`, `reraNumber`, the review `status`, `submittedAt`, `reviewedAt`, `rejectionReason` |
| `PUT /api/v1/dealer/profile` | `fullName`, `companyName`, `reraNumber` | The saved profile |
| `GET /api/v1/dealer/plan` | Dealer token | The current plan (kept separate because Plans depends on Identity, not the other way round) |

- **PUT saves the whole form:** a field sent as `null` (or left out) is cleared, so the UI always sends every editable field.
- **Email and phone can never be changed**, by the person or through these endpoints; extra fields in the body are ignored.
- **Customers** edit their name, residence country (this is how NRIs are recorded, and what the admin's residency filter reads) and budget. Unknown countries and a maximum below the minimum are refused with field errors.
- **Dealers** edit their name, company and RERA number while `pending_review` (keeping their place in the queue) or `rejected` (which puts them back in the queue). **Once approved, the whole dealer profile is locked** (`409 approved_profile_locked`); changes go through Propzen support.
- Each role reaches only its own profile: a customer gets `403` on the dealer profile and the reverse.

### Places

| Endpoint | Request | Success (`200`) |
| --- | --- | --- |
| `GET /api/v1/cities` | Public | Active cities by name, each with its state |
| `GET /api/v1/localities/suggest?cityId=…&q=…` | Public; `q` is 2 to 50 characters | Up to 10 localities in that city, best match first |

- **Suggestions tolerate typos and other spellings** ("sohana road" finds Sohna Road, "noida extension" finds Greater Noida West, "gk 2" finds Greater Kailash 2) using pg_trgm word similarity, with a cut-off of 0.55 measured on the NCR data: real typos score about 0.6, while names that only share a word such as "road" score 0.5 or less.
- **Order:** names starting with the typed text, then the most similar, then the closest whole name, then alphabetical. Suggestions never cross into another city.
- **Changing places later:** adding localities (for example Noida sectors), renaming, or retiring one (`status = inactive`) is a new migration; listings keep pointing at retired localities. Never edit a migration that has run.
- **Customers** can choose a preferred city on their profile (`preferredCityId`).

### Who can do what

Logging in depends on the account; acting as a dealer depends on the dealer status. Roles go into the access token because they rarely change. Dealer status is not in the token: it is checked live through `Dealers.isApproved()`, so an approval takes effect at once.

| Person | Can log in | Customer actions | Dealer actions (listings, leads, plans) |
| --- | --- | --- | --- |
| Customer, active | Yes | Yes | |
| Dealer, `pending_review` | Yes | | No: `403 dealer_not_approved` |
| Dealer, `rejected` | Yes; `/me` shows the reason | | No, until they fix their details and are approved |
| Dealer, `approved` | Yes | | Yes |
| Customer and dealer, dealer pending | Yes | Yes | No, until approved |
| Suspended account | No | No | No |

### Rules

- **Phone numbers** are cleaned up and stored in international format with the country code (`+919876543210`, `+971501234567`), using Google's libphonenumber. The database rejects any other format.
- **Passwords:** the backend enforces 8 to 64 characters (the maximum also stops huge inputs from tying up the server while hashing). Spaces are allowed and there are no forced symbol or digit rules. Strength meters or common-password warnings are left to the UI. Only an Argon2id hash is stored, never the password.
- **One vague error for password login:** "Phone/email or password is incorrect", so the login page never reveals which emails or numbers are registered. Sign-up does say "already registered"; rate limits keep that from being used to scan for accounts.
- **Failed-password limits:** after 5 wrong passwords for a phone or email within 15 minutes, login for it waits until the 15 minutes are up; there's also a limit per IP address. Wrong passwords are counted whether or not an account exists, so the limit can't reveal which ones are registered.
- **OTP limits**, for example at most 3 codes per phone or email per 10 minutes, a 30-second wait before resending, a cap on wrong guesses per code, and limits per IP address.
- **Verification:** sign-up proves the phone (`+91`) or the email (other countries) and records `phone_verified_at` or `email_verified_at`. Indian users then get a "verify your email" link; an email must be verified before login codes or anything important are sent to it. Foreign phone numbers are never verified, since we can't SMS them; this is accepted.
- **Email codes** may be slower than SMS or land in spam, so the screen says where the code went (for example "y\*\*\*@gmail.com") and to check spam.
- **Forgot password:** see "Forgot password" below.
- **New customers** get an active `accounts` row, a `customer` role and a `customer_profiles` row, and can use everything straight away.
- **New dealers** get an active `accounts` row, a `dealer` role and a `dealer_profiles` row in `pending_review`. They can log in, but can't act as a dealer until an admin approves them (see "Dealer review" below).
- **Already registered:** if the phone or email belongs to an existing account, sign-up refuses and says so. A customer who wants to become a dealer (or the reverse) logs in and adds the other role from their account; they never get a second account.
- **Endpoints:** `POST /api/v1/auth/signup/customer` and `POST /api/v1/auth/signup/dealer` start a sign-up; `POST /api/v1/auth/signup/resend` and `POST /api/v1/auth/signup/verify` are shared, since the pending sign-up remembers which kind it is. A correct code logs the user straight in: the session is created in the same transaction as the account, with `login_method` `sms_otp` or `email_otp`.
- **Active sessions screen:** lists the user's sessions with browser, city, login method and last active time. Removing one sets `revoked_at` and clears its Redis entry.
- **"Log out all other sessions"** revokes everything except the current one. Suspending an account, or changing or resetting its password, revokes all of them. (Email and phone can never be changed.)
- **Admins** log in separately; see section 4a.

### Dealer review

Two separate questions are kept apart: **can this person log in** (`accounts.status`: `active`, `suspended`, `deleted`) and **can this person act as a dealer** (`dealer_profiles.status`). A dealer under review can still log in to see their status and fix their details, and a customer who applies to be a dealer keeps using the customer side while they wait.

```mermaid
stateDiagram-v2
    [*] --> pending_review: sign-up code verified
    pending_review --> approved: admin approves
    pending_review --> rejected: admin rejects, with a reason
    rejected --> pending_review: dealer fixes details and resubmits
```

| Dealer status | Dealer can | Dealer can't |
| --- | --- | --- |
| `pending_review` | Log in, see their status, edit business details | Post listings, receive leads, buy plans |
| `rejected` | Log in, see the admin's reason, fix details and resubmit | The same as pending |
| `approved` | Everything a dealer does | |

- **The admin review queue** lists `pending_review` dealers oldest first. Approving records `reviewed_by` and `reviewed_at`; rejecting also records `rejection_reason`, which the dealer sees. Only a pending dealer can be decided (`409 dealer_not_pending` otherwise).
- **Events:** Identity publishes `DealerApproved` or `DealerRejected`. Plans starts the Free plan on `DealerApproved` inside the approval's own transaction, so an approved dealer always has a plan (a repeated event never creates a second one). Once the decision is saved, Notifications tells the dealer by SMS or email, with the reason when rejected.
- **The dealer's plan:** `GET /api/v1/dealer/plan` returns the active plan (name, listing limit, dates), or `404 no_plan` while waiting for approval.
- **The dealer's own profile:** see "Profiles" below.
- **One gate:** `plans.canDealer(dealerId, action)` also asks Identity whether the dealer is approved, so listings, leads and everything else get the rule without their own status checks.

## 4a. Workflow: admin login and the dealer review queue

Admins are staff, completely separate from customers and dealers: their own table, their own endpoints under `/api/v1/admin/**`, and access tokens signed with a different secret. A customer or dealer token never works on an admin endpoint, and an admin token never works anywhere else. Spring Security checks the two as separate rule sets.

**The first admin** is created on the server with a one-off command, which starts no web server and exits:

```
java -jar propzen.jar --create-admin --email=you@propzen.in --name="Your Name" --phone=9876543210
```

It refuses if any admin already exists, and sets no password, so no password is ever printed or logged. The admin then opens the admin panel and uses "Set your password". There is no admin sign-up endpoint.

| Endpoint | Request | Success (`200`) |
| --- | --- | --- |
| `POST /api/v1/admin/auth/password/start` | `email` | `resetId`, `resendAfterSeconds`, `expiresInSeconds` (the same answer whether or not the admin exists) |
| `POST /api/v1/admin/auth/password/resend` | `resetId` | The same |
| `POST /api/v1/admin/auth/password/complete` | `resetId`, `code`, `newPassword` | Saved; every admin session ends and a "password changed" SMS is sent. Not logged in. |
| `POST /api/v1/admin/auth/login` | `email`, `password` | `loginId`, `sentTo` (masked phone), `resendAfterSeconds`, `expiresInSeconds`; an SMS code is sent. **No tokens yet.** |
| `POST /api/v1/admin/auth/login/resend` | `loginId` | The same |
| `POST /api/v1/admin/auth/login/verify` | `loginId`, `code` | `accessToken` (1 hour), `refreshToken`, `sessionEndsIn` (at most 12 hours), `admin` |
| `POST /api/v1/admin/auth/refresh` | `refreshToken` | A new pair; the session's end doesn't move |
| `POST /api/v1/admin/auth/logout`, `GET /api/v1/admin/me` | Admin token | |
| `GET /api/v1/admin/dealers/pending?limit=50` | Admin token | Pending dealers, oldest first (at most 100) |
| `GET /api/v1/admin/dealers/{id}` | Admin token | One application |
| `POST /api/v1/admin/dealers/{id}/approve` | Admin token | The updated application |
| `POST /api/v1/admin/dealers/{id}/reject` | Admin token, `reason` (required, up to 500 characters) | The updated application |

- **Two-step login:** a correct password only sends an SMS code to the admin's phone; tokens come after the code. SMS codes use the shared code mechanism under `admin:code:login` and `admin:code:password`, with their own rate limits.
- **Phones:** admins need an Indian mobile for now, because SMS needs DLT. Until DLT is set up, codes go to the log like all other SMS.
- **The same protections as user login:** one vague error for wrong email or password, an unknown admin takes as long as a wrong password, 5 wrong passwords lock that email for 15 minutes, a per-IP limit, refresh token rotation with reuse detection, and session checks against Redis on every request.
- **Sessions end 12 hours after login** however active the admin is, so each working day starts with a fresh password and SMS code.
- **One admin role** for now: every admin can do everything.

### Admin dashboard lists

| Endpoint | Request body (every field optional) | Success (`200`) |
| --- | --- | --- |
| `POST /api/v1/admin/customers/search` | `search` (name, email or phone), `status` (list; default `["active"]`), `residency` (`resident` / `nri` / `unknown`), `residenceCountry` (ISO code), `signedUpFrom` / `signedUpTo` (whole days, India time), `sort` (`newest` / `oldest` / `name` / `lastLogin`), `page` (from 0), `size` (default 20, at most 100) | `items`, `page`, `size`, `totalItems`, `totalPages` |
| `GET /api/v1/admin/customers/{id}` | | One customer, or `404 customer_not_found` |
| `POST /api/v1/admin/dealers/search` | `search` (also company name and RERA number), `dealerStatus` (list; default all three), `status` (list; default `["active"]`), `signedUpFrom` / `signedUpTo`, `sort` (`newest` / `oldest` / `name` / `submitted`), `page`, `size` | The same page format; each dealer row includes their current plan |

- **Suspended and deleted accounts are hidden** unless the `status` list asks for them.
- **Search** matches any part of the name or email (any case), plus company name and RERA number for dealers. Text that looks like a phone number (digits, spaces, `+`, `-`, brackets) also matches phones by their digits.
- **Admins see full phone numbers and emails**, to contact people.
- **Module boundaries:** Admin assembles the lists through public APIs: Identity's `AccountDirectory` (filtering, sorting, counting in the database), Plans' `currentPlans` (one query per page, not one per dealer) and Location's `Countries` (residence country names). Filters are built with Spring Data JPA Specifications, adding a condition only for filters that are given.
- **Bad filters** get `400 validation_failed` with every problem listed in `errors`, e.g. an unknown status, size over 100, a date range back to front, or an unknown country code.

## 5. Workflow: a dealer posts a property

The dealer fills in one form, adds photos and submits. **There are no drafts:** the listing exists from the moment it's submitted, waiting for review. Photos go straight from the browser to S3, into the dealer's own area, and are linked to the listing at submit. (Status: listings (P2) and photos (P3) are built; going live is P4.)

```mermaid
sequenceDiagram
    participant D as Dealer's browser
    participant App as Web app
    participant DB as PostgreSQL
    participant S3 as S3
    participant Q as Queue
    participant W as Worker
    D->>App: upload links for 6 photos (no database rows yet)
    App-->>D: 6 presigned URLs into uploads/{dealerId}/ (5 min, one exact file each)
    D->>S3: upload each photo directly
    D->>App: submit: form + the 6 upload keys, in order
    App->>S3: check each upload exists, is a JPEG up to 10 MB, under 20 hours old
    App->>App: lock this dealer; plans.canDealer(post_listing, slots in use)?
    App->>DB: one transaction: properties row (pending_review) + 6 property_photos rows
    App->>Q: after commit: one job per photo
    Q->>W: process photo
    W->>S3: write large / medium / thumb, copy original.jpg, delete the upload
    W->>DB: photo status ready, width, height
```

The web app only writes small rows and hands out upload links. Moving and resizing photo bytes happens between the browser, S3 and the workers.

### Steps and rules

1. **Upload links.** `POST /api/v1/dealer/photos/upload-links` with `{"files": [{"contentType": "image/jpeg", "sizeBytes": 2400000}, ...]}` (approved dealers only). No database row is created. Each link is a presigned S3 `PUT` for one key, `uploads/{dealerId}/{random}.jpg`, with the content type and **exact size signed in**, valid for 5 minutes. S3 itself refuses a different file name, type or size. **JPEG only for now**, up to 10 MB; at most 15 links per request and 60 per dealer per 10 minutes (`429 too_many_requests`).
2. **Direct upload.** The browser sends each file straight to S3 with the given URL, method and headers. A failed upload is retried with a fresh link.
3. **Submit.** The form and `photos` (in order, the first is the cover) go to `POST /api/v1/dealer/listings`. The dealer must be approved (checked first). The backend checks the form and the photo list, and reports every problem at once:
   - **4 to 15 photos** (`photos`);
   - each upload is **this dealer's** (`photos[2]`, for example);
   - it's **really in S3**, a JPEG of at most 10 MB;
   - it's **under 20 hours old**, so S3's daily cleanup can't delete it before the worker copies it;
   - it's **not used by another listing** and not listed twice.

   These S3 checks happen before any database transaction opens.
4. **Permission and slots.** With a per-dealer lock held (so two quick submits can't both take the last slot), `plans.canDealer()` checks the dealer is approved, has a plan, and has a free slot.
5. **Saved together.** The listing (`pending_review`) and its photo rows (`dealer_id`, `property_id`, order, status `processing`) are created in one transaction. Each photo's permanent folder is chosen now, so a retried job writes to the same place. Only after the commit is one `media-process-photo` job queued per photo.
6. **Processing.** The worker (one photo at a time per server, to protect memory) does the following for each photo:
   - checks the first bytes really are a JPEG (`FF D8 FF`), whatever the file claimed to be;
   - reads only the header to refuse images over 40 megapixels before decoding them;
   - builds **large (1600px), medium (800px) and thumb (320px)** JPEG versions on the longest side, never enlarged. Built from pixels only, so **GPS location, camera details and dates are not carried over**. **Photos are not rotated** (a decision; some phone photos may appear sideways, see open decisions);
   - **copies the upload byte for byte to `original.jpg`** (private, kept exactly as uploaded, including its metadata);
   - marks the photo `ready` with width and height, then deletes the upload.

   A file that isn't a usable JPEG becomes `failed` with a reason for the dealer, and isn't retried. S3 or database hiccups are retried by the queue. A job delivered twice is harmless.
7. **Editing (while `pending_review`).** `PUT` sends the full photo list in its new order: `{"id": 41}` for photos the listing has, `{"uploadKey": ...}` for new ones. Photos left out are deleted: their rows at once, their files by a `media-delete-photo-files` job after commit.
8. **Go live (P4, built).** An admin reviews the listing and approves it (`active`) or rejects it with a reason; the dealer is told by SMS or email (section 8).

**Abandoned uploads** never get a database row; S3's lifecycle rule deletes anything under `uploads/` after a day. The rule can only match a fixed beginning, which is why the temporary area is `uploads/{dealerId}/` rather than `dealers/{dealerId}/uploads/`.

**In listing responses:** `coverPhoto` and `photos` (each with `id`, `order`, `status`, `width`, `height`, `failureReason`, and `urls` {`thumb`, `medium`, `large`} once `ready`). The "my listings" search carries `coverPhoto` only.

### Listing API (built)

| Endpoint | Does |
| --- | --- |
| `POST /api/v1/dealer/listings` | Submit a listing; it waits for review |
| `POST /api/v1/dealer/listings/search` | My listings: `status` (list), `purpose`, `propertyType`, `sort` (`newest` / `oldest` / `priceLow` / `priceHigh`), `page`, `size` |
| `GET /api/v1/dealer/listings/{id}` | One of my listings (`404 listing_not_found` for anyone else's) |
| `PUT /api/v1/dealer/listings/{id}` | Replace the whole form while `pending_review`, or after a rejection, which **resubmits** it (back to `pending_review`, needs a free slot). Live, paused and sold listings can't be edited for now (`409 listing_not_editable`) |
| `POST /api/v1/dealer/listings/{id}/pause` | `active` → `paused`: hidden from customers, keeps its slot |
| `POST /api/v1/dealer/listings/{id}/resume` | `paused` → `active` |
| `POST /api/v1/dealer/listings/{id}/sold` | `active` or `paused` → `sold` (sold or rented; final, frees the slot). Any other change: `409 listing_status_change_not_allowed` with the current `status` |
| `GET /api/v1/dealer/listings/usage` | `inUse` and `limit` |

**The form:** `purpose`, `propertyType`, `title` (10 to 120 characters), `description` (30 to 5000), `localityId` (an active locality), optional `addressLine`, `price`, `areaSqft`, `latitude`, `longitude`, and `details`:

| Property type | Required details | Optional details |
| --- | --- | --- |
| apartment, builder floor, independent house | `bhk`, `bathrooms` | `furnishing` (`unfurnished` / `semi` / `fully`), `floor`, `totalFloors`, `parkingSpots`, `ageYears`, `facing` |
| plot | `plotLengthFt`, `plotWidthFt` | `cornerPlot` |
| office, shop | | `furnishing`, `floor`, `totalFloors`, `parkingSpots`, `ageYears` |
| any rental, in addition | | `securityDeposit`, `maintenancePerMonth`, `availableFrom` |

Unknown detail fields are refused, the floor can't be above the total floors, and every problem is reported at once (`details.bhk`, `latitude`, ...). Errors: `400 validation_failed`, `403 dealer_not_approved`, `403 no_plan`, `409 listing_limit_reached` (with `limit`).

**Slots:** listings `pending_review`, `active` or `paused` use one of the plan's slots (10 on Free); `rejected` and `sold` don't. Selling or renting a listing frees its slot.

## 6. Workflow: a customer searches and browses

Searching and browsing make up about 85% of Propzen's traffic. No login is needed. Searches run on PostgreSQL using indexes, repeated searches and listing pages come from Redis, and photos load straight from S3. (Built; filter counts and a relevance score are future work.)

```mermaid
sequenceDiagram
    participant C as Customer's browser
    participant App as Web app
    participant R as Redis
    participant DB as PostgreSQL
    participant S3 as S3
    C->>App: Gurugram, rent, 2 BHK, under 40k
    App->>R: cached results for exactly this search?
    R-->>App: miss
    App->>DB: indexed query, 20 results after the last one seen
    App->>R: keep results 60 s, total 5 min
    App-->>C: result cards with thumbnail URLs, total, "next" cursor
    C->>S3: load thumbnails
    C->>App: open listing 512
    App->>R: listing 512?
    R-->>App: hit
    App-->>C: listing page
    C->>S3: load medium and large photos
```

The first person to run a search or open a listing costs one database query. Everyone after them for a while gets the cached copy.

### Endpoints (public, built)

| Endpoint | Does |
| --- | --- |
| `GET /api/v1/listings/{id}` | A live listing's page: details, place, map pin, **ready photos only**, and the dealer's **name and company only** (no phone, email or RERA number; customers contact dealers through Leads). Anything not live (unknown, waiting, rejected, paused, sold) is `404 listing_not_found` |
| `POST /api/v1/listings/search` | One page of result cards, the `total`, a `next` cursor and `limitReached` |

**Search filters** (body): `cityId` and `purpose` are required; optional `localityIds` (up to 20, within the city), `propertyTypes`, `priceMin`/`priceMax` (monthly for rent), `bhk` (`5` means 5 or more), `areaMin`/`areaMax`, `furnishing`, `bounds` {north, south, east, west} for "search this area", and `near` {latitude, longitude, radiusKm up to 25}. **Sort:** `newest` (default), `priceLow`, `priceHigh`, `nearest` (needs `near`). **Size:** default 20, at most 50.

**Result cards** carry just enough for a list or map pin: title, purpose, type, price, area, BHK, locality and city, the first ready photo (thumb and medium) and photo count, latitude/longitude, `publishedAt`, the dealer's company, and `distanceKm` for "near me".

### How it stays fast

| Technique | What it does |
| --- | --- |
| Partial indexes on live listings only | Newest-first and price sorts read results straight from an index, in order |
| PostGIS `location` (a generated column) with a spatial index | Map area and "near me" without scanning the table; the database keeps it in sync with latitude/longitude itself |
| "Load more" paging by the last row seen (keyset) | Each page continues right after the previous one; no slow "skip 10,000 rows". The opaque `next` cursor is tied to its search (reused with other filters: `400`), and scrolling stops at 1,000 results (`limitReached`) |
| Cached results (60 s) and totals (5 min) | Repeated searches skip the database. A newly live listing appears within a minute; a sold one may linger in cached results for up to a minute but its page is gone at once |
| Cached listing pages (10 min) | Cleared at once when a listing is paused, sold or resumed (`ListingPublished` / `ListingUnpublished` events). "Not live" answers are never cached, so an approved listing shows immediately |
| Thumbnails only in result cards | Light pages; large photos load only on the listing page |
| 120 searches per minute per IP address | Discourages scraping (`429 too_many_requests`) |

**Measured** with 50,000 generated live listings: first and deep "load more" pages, filters and price sorts in under 0.2 ms; "near me" and the total about 4 to 5 ms (the total is cached). If the table grows to millions of listings, the total is the first thing to watch.

## 7. Workflow: a customer contacts a dealer

Creating a lead takes one quick database write, and the dealer is told in the background. Double taps, network retries and repeat enquiries never create duplicate leads, and a saved lead is never lost. (Built.)

```mermaid
sequenceDiagram
    participant C as Customer's browser
    participant App as Web app
    participant DB as PostgreSQL
    participant Q as Queue
    participant W as Worker
    participant D as Dealer
    C->>App: Contact dealer (requestId, message, shareContact)
    App->>App: customer logged in? listing live? not their own?
    App->>DB: same requestId? same listing in last 7 days?
    App->>App: under 20 new enquiries this hour?
    App->>DB: insert lead, status new
    App-->>C: "Your enquiry was sent. The dealer will contact you."
    App->>Q: after commit: deliver lead
    Q->>W: deliver lead
    W->>DB: claim it (new -> delivering)
    W->>D: SMS (or email): enquiry with the customer's name and phone
    W->>DB: status delivered
```

### Endpoints (built)

| Endpoint | Who | Does |
| --- | --- | --- |
| `POST /api/v1/listings/{id}/leads` | Customer | `{"requestId", "message" (optional, up to 1000), "shareContact": true}`. Returns `leadId`, `alreadyContacted` and a message; never the dealer's contacts |
| `POST /api/v1/customer/leads/search` | Customer | "My enquiries", newest first: the listing (and whether it's still live), the dealer's name and company, my message, when, `delivered` |
| `POST /api/v1/dealer/leads/search` | Dealer | Inbox, newest first; filters `listingId`, `unseenOnly`, `receivedFrom`/`receivedTo` (India dates). Each lead: listing, the customer's **name, phone and email**, message, `receivedAt`, `seenAt` |
| `GET /api/v1/dealer/leads/summary` | Dealer | `total` and `unseen` (for a "3 new" badge) |
| `GET /api/v1/dealer/leads/{id}` | Dealer | One lead; the first open marks it seen. Another dealer's lead is `404 lead_not_found` |

### Rules

1. **Logged-in customers only** (`403` for dealer-only accounts, `401` without login). Sign-up proved their phone (or, for a foreign number, their email).
2. **Live listings only** (`404 listing_not_found`, as in Search), and **not your own** (`409 own_listing`, for someone who is both a dealer and a customer).
3. **The customer must agree** that their name, phone and email are shared with this dealer (`shareContact: true`, otherwise `400`); the time is stored in `contact_shared_at` (DPDP notice).
4. **Same tap, same lead.** The app makes a `requestId` once per "Contact dealer" tap; sending it again returns the same lead. Each customer's enquiries run one at a time (a database lock), so even two copies arriving together make one lead.
5. **Repeat enquiries.** An enquiry about the same listing within 7 days returns the earlier lead with `alreadyContacted: true`, and the dealer isn't messaged again.
6. **Rate limit.** At most 20 new enquiries per customer per hour (`429`); repeats and resent taps don't count.
7. **The customer doesn't see the dealer's phone or email;** the dealer calls back. No SMS confirmation is sent to the customer.

### Delivery that never loses a lead

- The lead is saved as `new` before anything is sent; the delivery job is queued only after the save commits.
- **The worker claims the lead first** with a single update that only succeeds from `new` (or from a claim abandoned for 10 minutes), so a job that runs twice, or on two servers, sends one message.
- It hands the message to Notifications (SMS to Indian numbers, email otherwise; Notifications retries sending on its own), then marks the lead `delivered`. "Delivered" means "handed to the SMS/email sender".
- If that fails, the lead goes back to `new`; after 5 attempts it's `failed`. Either way it is in the dealer's inbox.
- **A sweeper runs every 2 minutes** (the app's first scheduled job): it re-queues leads still `new` after 2 minutes and claims abandoned for 10 minutes, a batch at a time. Safe on several servers, because delivery claims each lead.

## 8. Workflow: moderation, lifecycle and expiry

Every listing is reviewed by an admin before customers can see it (built in P4). Automatic checks are future work. For now listings don't expire: a listing stays live until the dealer pauses it or marks it sold or rented. Expiry and renewal are future work too.

### Listing lifecycle

```mermaid
stateDiagram-v2
    [*] --> pending_review: dealer submits (no drafts)
    pending_review --> active: admin approves
    pending_review --> rejected: admin rejects, with a reason
    rejected --> pending_review: dealer fixes and resubmits (needs a free slot)
    active --> paused: dealer hides it
    paused --> active: dealer resumes
    active --> sold: sold or rented
    paused --> sold: sold or rented
```

Only these status changes are allowed; the Listings module refuses any other (and the entity refuses them again as a last line of defence). Slots: `pending_review`, `active` and `paused` use one; `rejected` and `sold` don't.

### Admin review (built)

The Admin module drives the screens through Listings' public `ListingReviews`; listing statuses belong to Listings.

| Endpoint | Does |
| --- | --- |
| `POST /api/v1/admin/listings/search` | Filters: `status` (list, default `pending_review`), `cityId`, `localityId`, `dealerId`, `purpose`, `propertyType`, `sort` (`oldest` default, `newest`, by (re)submission), `page`, `size`. Each row: the listing with its cover, the dealer (name, company, RERA, phone, email) and `reviewedBy` |
| `GET /api/v1/admin/listings/{id}` | The listing with all photos (failed ones with reasons), `reviewedBy`, and the dealer with `listingsByStatus` |
| `POST /api/v1/admin/listings/{id}/approve` | `pending_review` → `active` |
| `POST /api/v1/admin/listings/{id}/reject` | `{"reason": "..."}` (10 to 500 characters, shown to the dealer): `pending_review` → `rejected` |

- **Photos must be ready to approve:** none still processing, and at least 4 `ready`; failed photos are simply never shown. Otherwise `409 listing_photos_not_ready` with the reason.
- **First decision wins.** The listing row is locked while deciding, so two admins (or an admin and the dealer editing) can't act at once; the later one gets `409 listing_already_reviewed` with the current `status`.
- **The dealer is told** by SMS or email once the decision is saved: "...is approved and now live" or "...wasn't approved: {reason}. Log in to fix it and resubmit."
- **Events:** `ListingApproved` / `ListingRejected` (for the alerts), and `ListingPublished` (approved, resumed) / `ListingUnpublished` (paused, sold from live) for Search to refresh results and the cache later.
- A resubmitted listing starts clean: the old reason and reviewer are cleared and `submitted_at` is reset, so it joins the queue in order.

### Future review work

```mermaid
flowchart TD
    S[Listing submitted] --> W[Worker runs<br/>automatic checks]
    W -->|all clear| A[active]
    W -->|clearly bad| R[rejected<br/>reason sent to dealer]
    W -->|unsure| QU[Admin review queue]
    QU -->|approve| A
    QU -->|reject| R
    A -->|customer reports it| QU
```

Possible automatic checks later:

| Check | Result if it fails |
| --- | --- |
| Price far outside the normal range for that locality and type | Admin review |
| Dealer's phone on a block list | Rejected |
| Contact details written in the description | Admin review |
| Too many listings posted in a short time | Admin review |

### Scheduled jobs (run by the workers)

- **Cleanup:** re-queues leads stuck in `new`. (Abandoned photo uploads have no rows; the S3 lifecycle rule removes them.)
- **Future, with expiry and renewal:** nightly expiry of old listings (a few hundred at a time), "still available?" reminders before expiry, and renewal.

## 9. Launch scope and principles

With the database and workflows in place, these are the infrastructure choices Propzen launches with. The next section shows how they fit together.

| Decision | Launch choice |
| --- | --- |
| Platform | Web application only |
| Servers | One app server running the web app, background workers and Redis |
| Database | Managed PostgreSQL with automatic backups, kept off the app server |
| Photos | Amazon S3, uploaded directly from the browser |
| Queue | Amazon SQS |
| Monitoring | None at launch; application logs are still stored (CERT-In requires 180 days in India) |
| Load target | 500+ concurrent customers, dealers and admins |
| Hosting region | India (AWS Mumbai) |

### Principles

- **Read-heavy by design.** About 95% of traffic only reads, so repeated reads are answered from Redis.
- **Slow work never blocks a user.** Photo processing, SMS and email run in background workers.
- **Photo files never pass through the app.** The browser uploads straight to S3.
- **The database is the single source of truth.** Everything in Redis is a temporary copy that can be rebuilt.
- **Built to grow without rewrites.** Sessions and caches live in Redis rather than server memory, so adding a second server later only needs a load balancer in front.

## 10. Launch architecture

At launch, everything Propzen runs sits on one server. Data lives in managed PostgreSQL, photos in S3, and slow jobs pass through a queue. Nothing in this diagram is optional at launch; everything that can wait is covered in section 13.

```mermaid
flowchart TD
    U[Browser<br/>customers, dealers, admins] -->|HTTPS| NG
    U -->|photo upload, presigned URL| S3
    U -->|loads resized photos| S3
    subgraph SRV[Single app server]
        NG[Nginx<br/>HTTPS, compression]
        APP[Propzen web app<br/>all modules]
        WK[Background workers]
        RD[(Redis<br/>cache, OTPs, limits, sessions,<br/>pending sign-ups)]
        NG --> APP
        APP --> RD
    end
    APP --> DB[(Managed PostgreSQL<br/>18 tables, daily backups)]
    APP --> Q[Queue<br/>Amazon SQS]
    Q --> WK
    WK --> DB
    WK --> S3[(S3<br/>property photos)]
    WK --> MSG[SMS + email<br/>providers]
    APP --> MAP[Maps API]
    APP --> LOG[(Log storage<br/>180 days, India)]
```

The browser talks to one server for pages and data, and talks directly to S3 for photos. Inside the server, the web app answers quickly and hands slow jobs to the workers through the queue.

### Components

| Component | Where it runs | What it does |
| --- | --- | --- |
| Nginx | App server | Accepts HTTPS, compresses responses, passes requests to the app |
| Propzen web app | App server | Runs all modules: login, listings, photos, search, leads, plans, admin |
| Background workers | App server, as separate processes | Photo resizing, SMS and email, lead delivery, expiry jobs |
| Redis | App server | Caches searches and listings, stores OTPs, pending sign-ups, rate-limit and failed-password counters, and active-session checks |
| PostgreSQL | Managed service (Amazon RDS) | All 18 tables; automatic backups and point-in-time restore |
| Queue | Amazon SQS (managed) | Holds jobs until a worker picks them up |
| S3 | AWS | Original and resized property photos |
| SMS + email providers | External | SMS: OTPs for `+91` numbers and lead alerts (needs DLT registration). Email: OTPs for foreign numbers, email verification, password resets, lead copies |
| Maps API | External | Map pin when posting a property |
| Log storage | AWS | Keeps application logs for 180 days in India |

A process manager (such as systemd or PM2) restarts the app and workers automatically if they crash.

### How photos are stored and served at launch

> [!IMPORTANT]
> **Local photo storage is a stand-in for Amazon S3.** For now we mimic the S3 flow with **MinIO**, a storage server on your own Mac that speaks the same S3 language. Uploads, presigned links, "does this file exist?" checks, copies and the 24-hour cleanup rule really happen, so the whole photo flow can be tested end to end. The files are kept in a local folder instead of AWS. The app's code is the same in both places; only the storage address and keys change (MinIO locally, real S3 in production). Before going live, the flow must be checked once against a real S3 bucket.

- **Uploads use presigned URLs:** a one-time link, valid for about 5 minutes, that lets the browser upload one file to one exact S3 location.
- **Photos live in each dealer's area:** uploads land in `uploads/{dealerId}/` (deleted by S3 after a day unless used), and the worker copies used ones to their permanent folder, e.g. `dealers/57/photos/9f3c.../original.jpg`, with `large.jpg`, `medium.jpg` and `thumb.jpg` alongside.
- **The database stores the S3 key, not a full URL.** The app builds photo URLs from the key.
- **Originals stay private.** Only the web versions (`thumb.jpg`, `medium.jpg`, `large.jpg`) are publicly readable, through an S3 bucket policy naming exactly those file names. Originals and uploads need the app's keys.
- **JPEG only for now**, for uploads and web versions. WebP versions (about 30% smaller) can be added later by regenerating from the kept originals; it needs a native image tool (libvips) on the worker.
- **Each photo gets a new key and is never overwritten**, so browsers can cache photos for a long time.
- **Unused uploads are deleted after a day** by an S3 lifecycle rule on `uploads/`. S3 runs it daily, so leftovers go 24 to 48 hours after upload; uploads older than 20 hours are refused at submit for that reason.

Because only keys are stored, putting a CDN in front of S3 later changes only the URL the app builds, with no data migration.

## 11. Modules

The web app is one codebase split into nine modules. Each module owns its tables and offers functions to the others, such as `listings.getById()`; no module reads another module's tables directly. This keeps the code organised, and any module can later move into its own service along a boundary that already exists.

```mermaid
flowchart LR
    ID[Identity] --> LS[Listings]
    LOC[Location] --> LS
    MD[Media] --> LS
    PL[Plans] --> LS
    LS --> SR[Search]
    SR --> LD[Leads]
    ID --> LD
    AD[Admin] --> LS
    CS[Consent] --> ID
```

An approved dealer (Identity) creates a listing in a locality (Location), with photos (Media), within its plan limit (Plans). Admins review it, Search shows it, and a customer's enquiry becomes a lead.

| Module | Owns these tables | Main jobs |
| --- | --- | --- |
| Identity | accounts, account_roles, customer_profiles, dealer_profiles, sessions | Customer and dealer sign-up, password login, sessions and tokens, password reset, roles, profiles, dealer review status, active sessions |
| Admin | admins, admin_sessions | Staff login (password, then SMS code), dealer review queue (through Identity's `DealerReviews`), later the listing review queue |
| Location | countries, states, cities, localities | Master list of places, locality suggestions, country list (with dialling codes) for residence and mobile numbers |
| Consent | policy_versions, consents | Current Terms and Privacy Policy, recording and withdrawing consent |
| Listings | properties | Create, edit, status lifecycle, expiry |
| Media | property_photos | Upload links, checking photo lists, processing (sizes, original), ordering and cover; S3 access |
| Search | none (reads properties) | Filters, sorting, map search, filter counts |
| Leads | leads | Contact dealer, duplicate blocking, delivery tracking |
| Plans | plans, dealer_subscriptions | Free plan on approval, the dealer's current plan; later limits and the single "can this dealer do X?" check (which includes "is this dealer approved?") |

Notifications (SMS and email) are a shared service run by the background workers and own no tables.

## 12. Handling 500+ concurrent users on one server

A single 4-core, 8 GB server can serve Propzen's estimated 500-user peak, as long as the database is indexed, repeated reads come from Redis, and slow work stays in the workers. The cost of starting with one server is lower headroom and no redundancy, not lack of capacity.

| Step | Estimate |
| --- | --- |
| Users active at once | 500 |
| One click per user | About every 15 seconds |
| Average load | About 130 requests per second |
| Peak load (3× average) | About 400 requests per second |
| Share that only reads | About 95% |

These are planning estimates. A load test before launch, with 500 simulated users doing a realistic mix of searching, viewing, enquiring and posting, replaces them with measured numbers.

### What keeps one server fast

- **Indexes** on every busy query (section 3).
- **Redis caching** for searches, filter counts, listing pages, locality lists, session checks and plan limits.
- **Photos served by S3**, never through the app.
- **Background workers as separate processes**, so photo processing or SMS never holds up a page.
- **Rate limits** on OTPs, password attempts, sign-ups, searches, leads and upload links, so a single abuser can't consume the server.
- **A process manager** that restarts the app or workers within seconds if one crashes.

### Trade-offs accepted at launch

| Trade-off | Effect | Mitigation now |
| --- | --- | --- |
| One server, no redundancy | Brief downtime if it crashes or during deploys | Auto-restart; deploy at quiet hours; database is separate and backed up |
| No monitoring | Problems are noticed when users report them | Logs are stored (180 days, CERT-In), so issues can be investigated afterwards |
| Redis on the app server | Cache is lost if the server restarts | Only temporary data lives there; it refills automatically |
| Workers share the server's CPU | Heavy photo batches could slow pages slightly | Limit how many photo jobs run at once |

## 13. Needed now vs added later

Propzen launches with ten services. Everything else waits until a clear signal appears; add each one when its signal shows up, not because large portals use it.

### Needed at launch

| Service | Purpose |
| --- | --- |
| One app server (4 cores, 8 GB) with Nginx | Runs the web app and background workers |
| Managed PostgreSQL with automatic backups | Source of truth for all 18 tables |
| Redis (on the app server) | OTPs, rate limits, session checks, caching |
| Queue: Amazon SQS | Hands slow work to the workers |
| S3 | Property photos |
| SMS provider with DLT registration | OTPs for `+91` numbers and lead alerts |
| Email provider (such as Amazon SES) | OTPs for foreign numbers, email verification, password resets, lead copies and receipts. Needs domain verification (SPF, DKIM, DMARC) and leaving the SES sandbox; start a few days before launch |
| Maps API | Map pin when posting a property |
| Secrets manager | Keeps passwords and API keys out of the code |
| Log storage | Application logs kept 180 days in India (CERT-In) |

### Add later: servers and infrastructure

| Add | Signal to add it |
| --- | --- |
| Second app server + load balancer | CPU regularly above about 60%, deploy downtime becomes a problem, or paying dealers expect uptime |
| Workers on their own server | Photo processing or notifications start slowing pages |
| Managed Redis | More than one app server needs to share the cache |
| Connection pooler (PgBouncer) | Several servers share the database |
| Basic monitoring + error tracking (CloudWatch, Sentry) | The first outage you hear about from a user, or the first paying dealers |
| Infrastructure as code (Terraform) | Before adding a second server or a staging environment |
| Containers (ECS / Fargate) | Deploys get painful, or you run several services |
| Kubernetes | Many services and a larger team; often never needed |
| Microservices | One module needs to scale or deploy on its own, such as search |
| Multi-region setup | Downtime becomes very costly |

### Add later: delivery and protection

| Add | Signal to add it |
| --- | --- |
| CDN (CloudFront) | Photo traffic grows, users spread beyond one city, or SEO pages launch |
| Firewall / bot protection (AWS WAF) | Scraping or bot traffic appears |

### Add later: search and data

| Add | Signal to add it |
| --- | --- |
| Search engine (OpenSearch) | Several hundred thousand listings, or search slower than 500 ms with good indexes |
| Database read replicas | Database CPU regularly above about 60% |
| Table partitioning | Leads or sessions reach tens of millions of rows |
| BI dashboards (Metabase) | The team keeps asking engineers for numbers |
| Data warehouse | Analytics too heavy even for a replica |
| Product analytics (PostHog, Mixpanel) | You want to see where users drop off |

### Add later: messaging

| Add | Signal to add it |
| --- | --- |
| Kafka (if you start with SQS) | Many systems need the same events at very high volume |
| WhatsApp Business API | Dealers ask for leads on WhatsApp |
| Real-time chat (WebSockets) | You want customer–dealer chat inside Propzen |

### Add later: product features

| Add | Signal to add it |
| --- | --- |
| Payment gateway (Razorpay, Cashfree) | You launch paid plans |
| Feature flags | You want to release features to some users first |
| A/B testing | Traffic is high enough for results to mean something |
| Smarter ranking | Months of search and click data |
| Duplicate listing detection | Customers see the same flat many times |
| Automatic image moderation | Manual photo review takes too much time |
| Video tours | Dealers want to upload video |
| Multiple languages | You expand beyond English-first users |
| Support desk | Support email becomes unmanageable |

## 14. Growth path and open decisions

Propzen grows in five stages, and each stage plugs into the launch design without rewrites. Sessions and caches already live in Redis, photos in S3 under stored keys, and slow work behind a queue.

```mermaid
flowchart LR
    L[Launch<br/>1 server, PostgreSQL,<br/>S3, queue] --> F[First signals<br/>monitoring, CDN,<br/>firewall]
    F --> P[Paying dealers<br/>2nd server + load balancer,<br/>managed Redis, own workers]
    P --> G[Growth<br/>OpenSearch, read replicas,<br/>payments, feature flags]
    G --> S[Scale<br/>containers, split services,<br/>multi-region]
```

Each arrow is crossed only when that stage's signals from section 13 appear, not on a calendar.

### Planned features (not in the launch schema)

| Feature | What it does | Adds later |
| --- | --- | --- |
| Achievements and badges | "First sale," "10 sales," "First home found," "One year with us," shown on profiles for recognition only | `achievements`, `earned_achievements` |
| Extra listings beyond the plan limit | When a dealer hits the limit, they wait for a free slot or pay to post one more now | An extra-listings credit ledger |

The launch schema already records what both need (account creation date, last login, sold date).

### Decided

- [x] Backend: Java 21, Spring Boot 4, built as a Spring Modulith (one package per module, private code under `internal/`), with Maven.
- [x] Data access: Spring Data JPA (Hibernate). Migrations: Flyway. Redis client: Spring Data Redis.
- [x] Queue: Amazon SQS (ElasticMQ stands in for it locally). Kafka stays an "add later" option behind the `queue` module.
- [x] Sign-up asks for full name, email, mobile and password; all are required.
- [x] Login by password (phone or email) or by one-time code. Codes go by SMS to `+91` numbers and by email to all other numbers.
- [x] Phone numbers are stored in international format with the country code.
- [x] NRIs are identified by `customer_profiles.residence_country_id` (any country other than India). No separate OCI category; the field is optional.
- [x] Foreign phone numbers are not verified; only the email is proven for those users.
- [x] Separate customer and dealer sign-up forms sharing one code flow. Dealers start in `pending_review` and can act as dealers only after an admin approves them; the Free plan starts on approval.
- [x] The backend checks password length (8 to 64); strength checks are left to the UI.
- [x] Consent: `policy_versions` and `consents` tables in a separate Consent module, with DRAFT texts until real ones are written and reviewed by a lawyer. One checkbox accepts both Terms and Privacy and creates one consent row per document.
- [x] Mobile numbers are sent with an ISO country code (`IN`, `AE`), not a dialling code; the countries endpoint provides dialling codes for display.
- [x] Successful sign-up calls return `200`.
- [x] Dealer form: company name optional, RERA number required (basic checks only; the admin verifies it). A dealer sign-up gives only the dealer role.
- [x] Tokens in the response body and `Authorization: Bearer` header, not cookies. Access token 1 hour, refresh token 30 days renewed on each use, with rotation and reuse detection.
- [x] Logging in with a one-time code is future scope; password login only for now.
- [x] Forgot password: never reveals whether an account exists, logs the user in after resetting, ends every other session, and sends a "password changed" alert.
- [x] Plans: only the Free plan for now (listing limit 10, never expires), started automatically when an admin approves a dealer.
- [x] Listings (P2): one purpose per listing; six property types including builder floor; no drafts; the limit counts slots in use (`pending_review`, `active`, `paused`); map pin as two columns; type-specific details checked per type.
- [x] Photos (P3, built): presigned uploads into `uploads/{dealerId}/` with no database rows; upload keys sent with the listing in order (first is the cover); 4 to 15 photos; JPEG only, up to 10 MB; photo rows created with the listing; one job per photo makes JPEG large/medium/thumb versions (no location data) and keeps the original byte for byte; no rotation; unused uploads expire after a day. Locally S3 is mimicked by MinIO.
- [x] Places: all states and union territories; launch cities Delhi, Gurugram, Noida, Greater Noida, Ghaziabad, Faridabad and Meerut; localities are corridors and named areas, not sectors (sectors can be added later).
- [x] Profiles: customers edit name, residence country, preferred city and budget; dealers edit name, company and RERA until approved, then the whole dealer profile is locked. Email and phone can never be changed.
- [x] Admin dashboard lists of customers and dealers: POST with filters in the body, pages with totals, suspended and deleted accounts hidden by default, dealer rows show the current plan, admins see full contact details.
- [x] Admins: separate login, endpoints and token secret; password then SMS code (SMS chosen over an authenticator app for now); 1-hour access tokens, sessions end 12 hours after login; Indian mobiles only; one admin role; the first admin comes from the `--create-admin` command and sets their own password by SMS code.

### Open decisions

- [ ] Paid plans, changing plans, plan expiry and payments.
- [ ] Listing expiry and renewal (and "still available?" reminders, "report: already sold").
- [ ] Amenities on listings (lift, power backup, gym, ...).
- [ ] Before launch: run the photo flow once against a real S3 bucket (locally it runs on MinIO, which mimics S3), and set up in AWS the bucket's 1-day rule on `uploads/`, the public-read rule for `large`/`medium`/`thumb.jpg`, and a CORS rule letting the UI's address upload (MinIO allows all origins by default, AWS doesn't).
- [ ] Photo rotation: photos aren't rotated, so phone photos saved sideways with a "rotate" note may show sideways. If that shows up, copy only the rotation note into the web versions (pixels unchanged).
- [ ] Photos stuck in `processing`: if queueing the jobs fails right after a listing is saved (queue down), those photos stay `processing`. Add a scheduled sweep that re-queues them, like the lead sweeper (logged as an error meanwhile).
- [ ] Originals keep their metadata (including GPS) as uploaded; they're private. Revisit if a privacy review asks for it.
- [ ] WebP web versions and more upload types (PNG, WebP, HEIC).
- [x] Listing review (P4): every listing is approved or rejected by an admin; rejected listings can be fixed and resubmitted (needs a free slot); approve needs at least 4 ready photos, failed ones hidden; dealer told by SMS or email; dealer can pause, resume and mark sold (or rented).
- [ ] Editing live listings (for example a price change): needs a rule, such as "changes go back to review" or "only price and description stay live".
- [ ] Admin takedown of a live listing (for example after a complaint), together with customer reports ("already sold", "fake") and an admin audit log.
- [ ] Automatic listing checks before admin review (section 8).
- [x] Search (built): public listing pages and search with filters, map area and "near me" (PostGIS), newest/price/nearest sorts, keyset "load more" capped at 1,000, Redis caching, 120 searches/min per IP; dealer shown by name and company only; anything not live is 404.
- [ ] Filter counts next to each filter option (e.g. "2 BHK (128)"), with their own caching.
- [ ] A relevance score for the default sort (freshness, photo count, ...), once there's real data to tune it.
- [ ] Hiding a dealer's live listings if their account is suspended (needs the admin suspend feature).
- [ ] Search: report cross-field mistakes (e.g. lowest price above highest) together with simple ones; today they appear in a second round.
- [x] Leads (built): customers only, live listings only, not their own; `shareContact` required and recorded; same tap and 7-day repeats return the earlier lead; 20 new enquiries per hour; dealer told by SMS (or email) with the customer's name and phone; claim-based delivery with a sweeper; dealer inbox with seen/unseen; "My enquiries" for customers.
- [ ] Dealer lead management: marking leads "contacted", "not interested", notes, follow-up reminders.
- [ ] Showing the customer the dealer's phone after enquiring (as on 99acres); for now "the dealer will contact you".
- [ ] SMS confirmation to the customer after enquiring (decided against for now: costs an SMS per lead).
- [ ] Admin view of leads (spam, abuse, disputes).
- [ ] Request logging for CERT-In: one log line per API request (time, client IP, user, method, path, status), kept 180 days in India.
- [ ] A standard `code` on every 404 for unknown addresses (today an unknown address answers `401` without login, and a plain 404 with login).
- [ ] Are brokers mostly solo, or agencies with several agents? Agencies would need an organizations table.
- [ ] Will dealers pay by subscription, per lead, or both?
- [ ] Do individual owners need their own role, or are they dealers on the Free plan?
- [ ] What counts as an "active" account for the one-year badge?
- [ ] Sign-up says "already registered", which lets someone check whether a number has an account; rate limits only slow this down. Revisit a design that never reveals it (always reply "code sent" and tell the real owner by SMS or email)?
- [ ] Replace the DRAFT Terms and Privacy Policy with real texts reviewed by a lawyer, before launch.
- [ ] Logging in with a one-time code (SMS or email): future scope. `sessions.login_method` already allows `sms_otp` and `email_otp`.
- [ ] Admin roles beyond one (for example super admin and reviewer), adding admins from the admin panel, and an audit log of admin actions (including who viewed customer contact details).
- [ ] A search index for the admin lists ("contains" search reads the whole accounts table; fine for thousands of accounts) once they get slow.
- [ ] Authenticator-app codes for admins instead of SMS, to remove the SIM-swap risk.
- [ ] Check the draft NCR locality list (`docs/data/ncr-localities.csv`) before launch; add sectors if dealers or customers need them.
- [ ] Dealer type (individual, agency, builder) on the dealer form: future scope.
- [ ] Dealer's city of operation (the cities table now exists).
- [ ] Dealer documents (RERA certificate, PAN) for the admin review: for now the admin checks only the typed details.
- [ ] Admin review screen should show other dealers using the same RERA number, to catch impersonation.
- [ ] Add RERA number and QR fields for builder project listings in states that require them?
