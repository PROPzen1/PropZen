# Propzen

Backend for Propzen, a web property marketplace for India: customers search for property to buy or rent, dealers list properties and receive enquiries, and admins keep listings clean.

- **Design:** [`docs/architecture.md`](docs/architecture.md): schema, workflows, launch architecture and what can wait.
- **Stack:** Java 21, Spring Boot 4, Spring Modulith, Spring Data JPA (Hibernate), Flyway, PostgreSQL, Redis, Amazon SQS, Maven.

## Project layout

Each package directly under `com.propzen` is one module, and each has a README saying what it owns. A module's top-level package is its public API; everything under `internal/` is private to it. `ModularityTests` fails the build if a module uses another module's internal code.

```
src/main/java/com/propzen/
├── identity/       sign-up, login, sessions, customer and dealer profiles
├── admin/          staff login and the review queue
├── location/       countries, states, cities, localities
├── listings/       properties and their lifecycle
├── media/          property photos
├── search/         customer search
├── leads/          customer enquiries to dealers
├── plans/          dealer plans and limits
├── notifications/  SMS and email sending
├── queue/          the only code that talks to SQS
└── shared/         small cross-cutting helpers
src/main/resources/
├── application*.yml
└── db/migration/   Flyway migrations (V1__..., V2__...)
```

## Running locally

### 1. Install

| Tool | Version | Install |
| --- | --- | --- |
| Java | 21 | `brew install openjdk@21` |
| PostgreSQL | 17 | `brew install postgresql@17` or [Postgres.app](https://postgresapp.com) |
| Redis | 7 or later | `brew install redis` then `brew services start redis` |
| ElasticMQ (local SQS) | 1.7 | Download `elasticmq-server-all-*.jar` from [its releases page](https://github.com/softwaremill/elasticmq/releases) and keep it outside this repo. Not needed until background jobs are added. |

Maven doesn't need installing: use the included `./mvnw`.

### 2. Create the databases

Connect to PostgreSQL as an admin user and run (choose your own password):

```sql
create role propzen login password 'choose-a-password';
create database propzen owner propzen;
create database propzen_test owner propzen;
```

### 3. Personal settings

```
cp .env.example .env
```

Edit `.env` with your ports and the password from step 2. Git ignores `.env`, so your settings and passwords never get committed.

### 4. Build, test and run

Make sure Java 21 is used, for example with `export JAVA_HOME=/opt/homebrew/opt/openjdk@21` in the terminal, or by setting the project SDK in IntelliJ.

```
./mvnw verify            # compile and run all tests (needs PostgreSQL and Redis running)
./mvnw spring-boot:run   # start the app on http://localhost:8080
```

Check it's up at <http://localhost:8080/actuator/health>.

## Tests

- `*Tests` classes are fast unit tests and need nothing running.
- `*IT` classes start the whole app against the `propzen_test` database and Redis database 15. They run during `./mvnw verify`.

## Database changes

Never edit a migration that has already been merged. Add a new file `V<next number>__<what_it_does>.sql` in `src/main/resources/db/migration/`. Hibernate only checks that the code matches the schema (`ddl-auto: validate`); it never changes the database itself.
