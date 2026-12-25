# Demo data (temporary)

Everyone running this code locally starts with the same demo accounts, listings, photos and enquiries, so the UI can be
built and tested against real data. **This is temporary** and will be removed before launch (see the end of this file).

## How it gets into your database

- **Data:** `src/main/resources/db/migration/V15__demo_data.sql`, a normal Flyway migration. Its inserts run only
  when the Flyway placeholder `demo_data` is `true`. `application-local.yml` sets it; `application.yml` defaults it to
  `false`, so **tests and production run V15 but insert nothing**.
- **Photos:** the files are in `demo-data/photos/<photo id>/` (`original.jpg`, `large.jpg`, `medium.jpg`,
  `thumb.jpg`, the same versions the photo worker makes). At startup, `media`'s `DemoPhotosUpload` copies any missing
  ones into the local MinIO bucket as `dealers/demo/photos/<photo id>/...`. It runs only when
  `propzen.media.demo-photos-dir` is set (local profile). Start the app from the repo root so the folder is found.
- `demo-data/GenDemoPhotos.java` made the photos and `demo-data/photos/manifest.tsv` (sizes used by V15). You don't
  need to run it; it's kept so the photos can be remade: `java demo-data/GenDemoPhotos.java demo-data/photos`.

On a fresh database the demo data appears on the first start. On an existing local database it appears the next time
the app starts (V15 runs once), next to your own data.

## Accounts

Customers and dealers log in with `POST /api/v1/auth/login/password` (phone or email). The admin logs in at
`/api/v1/admin/auth/login`, then enters the SMS code from the app log (`[FAKE SMS, not sent]`).

| Who | Phone | Email | Password | State |
| --- | --- | --- | --- | --- |
| Demo Admin | +91 98111 00901 | admin@demo.propzen.in | `Admin demo pass 2026` | Admin |
| Ananya Sharma | +91 98111 00101 | ananya.sharma@demo.propzen.in | `Demo pass 2026` | Customer, India, budget ₹1.5–6 Cr |
| Vikram Mehta | +91 98111 00102 | vikram.mehta@demo.propzen.in | `Demo pass 2026` | Customer, India |
| Neha Kapoor | +91 98111 00103 | neha.kapoor@demo.propzen.in | `Demo pass 2026` | Customer, India, budget ₹80 L–2 Cr |
| Sameer Khan | +971 50 111 2233 | sameer.khan@demo.propzen.in | `Demo pass 2026` | Customer, NRI (UAE); log in with `mobileCountryCode: AE` |
| Arjun Malhotra, Malhotra Estates | +91 98111 00201 | arjun@malhotraestates.demo.propzen.in | `Demo pass 2026` | Dealer, **approved**, Free plan (10 listings, 6 in use) |
| Kavya Reddy, Reddy Realty | +91 98111 00202 | kavya@reddyrealty.demo.propzen.in | `Demo pass 2026` | Dealer, **pending review** |

## Listings (all Arjun's)

| Listing | City · locality | Price | Status | Photos |
| --- | --- | --- | --- | --- |
| 3 BHK with golf course view, DLF The Crest | Gurugram · Golf Course Road | ₹5.15 Cr | Live | 5 |
| Semi-furnished 2 BHK near Sohna Road, ready to move | Gurugram · Sohna Road | ₹48,000 / month | Live | 5 |
| New 3 BHK on Noida Expressway with park view | Noida · Noida Expressway | ₹1.85 Cr | Live | 4 |
| Furnished office for 30 people in Nehru Place | Delhi · Nehru Place | ₹1,20,000 / month | Live | 4 |
| 250 sq yd corner plot near Sohna Road, gated township | Gurugram · Sohna Road | ₹98 L | Waiting for review | 4 |
| Fully furnished 1 BHK next to Noida City Centre metro | Noida · Noida City Centre | ₹22,000 / month | Paused | 4 |

Photos are drawn pictures labelled "DEMO PHOTO". Listing ids differ between databases; find them with search.

## Enquiries (all to Arjun, already delivered)

| From | Listing | Seen by the dealer |
| --- | --- | --- |
| Ananya Sharma | 3 BHK, DLF The Crest | Yes |
| Vikram Mehta | 2 BHK near Sohna Road | No |
| Sameer Khan (NRI) | 3 BHK, Noida Expressway | No |

## Starting again from a clean demo database

```bash
psql -d postgres -c "drop database if exists propzen" -c "create database propzen owner propzen"
psql -d propzen -c "create extension postgis"
./mvnw spring-boot:run
```

This deletes everything in your local `propzen` database. PostGIS needs a PostgreSQL superuser (see the main README).

## Removing it later

1. **Don't delete or edit `V15__demo_data.sql`.** Any database that already ran it would refuse to start ("applied
   migration not resolved locally" or a checksum mismatch).
2. Add a new migration that deletes the demo rows: leads, property photos, properties, dealer subscriptions, consents
   (consents can't be deleted by design, so this step needs the trigger handled), profiles, roles and accounts of the
   `@demo.propzen.in` and `.demo.propzen.in` emails, and the admin `admin@demo.propzen.in`.
3. Remove `demo-data/`, `DemoPhotosUpload`, `MediaProperties.demoPhotosDir`, the `demo_data` placeholder lines in
   `application.yml` and `application-local.yml`, and this README.
