# Propzen

Backend for Propzen, a web property marketplace for India: customers search for property to buy or rent, dealers list properties and receive enquiries, and admins keep listings clean.

- **Design:** [`docs/architecture.md`](docs/architecture.md): schema, workflows, launch architecture and what can wait.
- **Stack:** Java 21, Spring Boot 4, Spring Modulith, Spring Data JPA (Hibernate), Flyway, PostgreSQL, Redis, Amazon SQS, Maven.

## Project layout

Each package directly under `com.propzen` is one module, and each has a README saying what it owns. A module's top-level package is its public API; everything under `internal/` is private to it. `ModularityTests` fails the build if a module uses another module's internal code.

```
src/main/java/com/propzen/
├── identity/       sign-up, login, sessions, customer and dealer profiles
├── admin/          staff login (password + SMS code) and the dealer review queue
├── location/       countries, states, cities, localities
├── listings/       properties and their lifecycle
├── media/          property photos
├── search/         customer search
├── leads/          customer enquiries to dealers
├── plans/          dealer plans and limits
├── consent/        Terms and Privacy Policy versions, and who agreed to them
├── notifications/  SMS and email sending
├── queue/          the only code that talks to SQS
└── shared/         small cross-cutting helpers
src/main/resources/
├── application*.yml
└── db/migration/   Flyway migrations (V1__..., V2__...)
demo-data/          TEMPORARY demo photos and their generator (see demo-data/README.md)
```

## Running locally

### 1. Install

| Tool | Version | Install |
| --- | --- | --- |
| Java | 21 | `brew install openjdk@21` |
| PostgreSQL | 17 | `brew install postgresql@17` or [Postgres.app](https://postgresapp.com) |
| PostGIS (map search) | 3.6 | `brew install postgis` (Postgres.app includes it) |
| Redis | 7 or later | `brew install redis` then `brew services start redis` |
| ElasticMQ (local SQS) | 1.7 | Download `elasticmq-server-all-*.jar` from [its releases page](https://github.com/softwaremill/elasticmq/releases) and keep it outside this repo. |
| MinIO (local S3) | 2025-10-15 | `brew install minio` |

Maven doesn't need installing: use the included `./mvnw`.

### 2. Create the databases

Connect to PostgreSQL as an admin user and run (choose your own password):

```sql
create role propzen login password 'choose-a-password';
create database propzen owner propzen;
create database propzen_test owner propzen;
```

Then switch on PostGIS in both databases. Only a database superuser can do this (the `propzen` user deliberately can't), so connect as your admin user once more:

```
psql -d propzen -c "create extension if not exists postgis"
psql -d propzen_test -c "create extension if not exists postgis"
```

### 3. Personal settings

```
cp .env.example .env
```

Edit `.env` with your ports and the password from step 2. Git ignores `.env`, so your settings and passwords never get committed.

### 4. Start ElasticMQ

Background jobs (sending codes, and later photos and lead alerts) go through a queue. Locally, ElasticMQ stands in for Amazon SQS. Run it in its own terminal and leave it running:

```
java -jar /path/to/elasticmq-server-all-1.7.1.jar
```

It listens on port 9324. The app creates the queues it needs on startup. Codes and other messages are not really sent locally: they are written to the app's log, marked `[FAKE SMS, not sent]` or `[FAKE EMAIL, not sent]`.

### 4a. Start MinIO (local stand-in for S3)

> [!IMPORTANT]
> **Local photo storage is a stand-in for Amazon S3.** For now we mimic the S3 flow with **MinIO**, a storage server on your own Mac that speaks the same S3 language. Uploads, presigned links, "does this file exist?" checks, copies and the 24-hour cleanup rule really happen, so the whole photo flow can be tested end to end. The files are kept in a local folder instead of AWS. The app's code is the same in both places; only the storage address and keys change (MinIO locally, real S3 in production). Before going live, the flow must be checked once against a real S3 bucket.

Listing photos are stored in S3. Locally, MinIO stands in for it. Run it in its own terminal and leave it running, keeping its data folder outside this repo:

```
MINIO_ROOT_USER=propzen-local MINIO_ROOT_PASSWORD=propzen-local-secret \
  minio server /path/to/minio-data --address :9000 --console-address :9001
```

The S3 address is `http://localhost:9000`. A web console for browsing uploaded files is at <http://localhost:9001> (log in with the user and password above). These are local-only credentials; never use them for real AWS.

Note: Homebrew marks the `minio` formula as deprecated (MinIO archived its open-source repository in 2025; Homebrew plans to disable it in February 2027). It works fine for local development. If it stops being installable, any S3-compatible local server (for example Adobe S3Mock or Garage) can replace it without code changes.

### 5. Build, test and run

Make sure Java 21 is used, for example with `export JAVA_HOME=/opt/homebrew/opt/openjdk@21` in the terminal, or by setting the project SDK in IntelliJ.

```
./mvnw verify            # compile and run all tests (needs PostgreSQL, Redis, ElasticMQ and MinIO running)
./mvnw spring-boot:run   # start the app on http://localhost:8080
```

Check it's up at <http://localhost:8080/actuator/health>.

### 5a. Demo data (temporary)

On its first start, the local app loads **demo data** from `V15__demo_data.sql`: an admin, 4 customers (one NRI), 2 dealers (one approved, one waiting for review), 6 listings with photos, and 3 enquiries. The photos are copied from `demo-data/photos/` into MinIO at startup. Tests and production get none of it.

Logins, listings and how to remove it later: [`demo-data/README.md`](demo-data/README.md). Passwords are `Demo pass 2026` (customers and dealers) and `Admin demo pass 2026` (`admin@demo.propzen.in`).

### 6. Create your admin (once)

With the demo data loaded you already have an admin (`admin@demo.propzen.in`), so you can skip this step.

There is no admin sign-up. Create the first admin with a one-off command (it starts no web server, and refuses if any admin already exists):

```
./mvnw spring-boot:run -Dspring-boot.run.arguments="--create-admin --email=you@propzen.in --name='Your Name' --phone=9876543210"
```

Then use the admin panel's "Set your password" with that email. The SMS code appears in the app's log as `[FAKE SMS, not sent]` until a real SMS provider is set up.

## Tests

- `*Tests` classes are fast unit tests and need nothing running.
- `*IT` classes start the whole app against the `propzen_test` database and Redis database 15. They run during `./mvnw verify`.

## Database changes

Never edit a migration that has already been merged. Add a new file `V<next number>__<what_it_does>.sql` in `src/main/resources/db/migration/`. Hibernate only checks that the code matches the schema (`ddl-auto: validate`); it never changes the database itself.

## API guide for the frontend

`docs/api/propzen-api-guide.html` walks through every API in the order a user meets it, with a ready-to-run `curl` and the real response for each step. Open it in a browser. After changing an API, regenerate it: see `docs/api/README.md`.
