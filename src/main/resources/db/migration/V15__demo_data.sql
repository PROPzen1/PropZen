-- TEMPORARY DEMO DATA, so everyone running this code locally starts with the same accounts, listings and enquiries.
--
-- Inserted only where the Flyway placeholder demo_data is 'true': application-local.yml sets it; application.yml
-- defaults it to 'false', so tests and production run this migration but insert nothing.
--
-- Photos: the files are in demo-data/photos/ (made by demo-data/GenDemoPhotos.java) and are copied into the local
-- photo bucket at startup by media's DemoPhotosUpload. Rows here point at dealers/demo/photos/<id>.
--
-- To remove the demo data later, DON'T delete this file: Flyway refuses to start on any database that already ran it.
-- Add a new migration that deletes these rows instead (they are all tied to the @demo.propzen.in accounts and the
-- admin admin@demo.propzen.in), then remove demo-data/ and DemoPhotosUpload. See demo-data/README.md.
--
-- Passwords: customers and dealers 'Demo pass 2026', admin 'Admin demo pass 2026' (Argon2id, the app's settings).

-- ---------------------------------------------------------------------------------------------------------- admin

insert into admins (email, name, phone, password_hash, status, created_at, updated_at)
select 'admin@demo.propzen.in', 'Demo Admin', '+919811100901',
       '$argon2id$v=19$m=19456,t=2,p=1$vYJaxWYuFMPDtloImqdhYw$fiw88TmDtr5ep2ftg3c7+ZtSNZYfJTqzPiWuWkV89HI',
       'active', now() - interval '30 days', now() - interval '30 days'
where '${demo_data}' = 'true';

-- ------------------------------------------------------------------------------------------ customers and dealers

insert into accounts (phone, full_name, email, password_hash, status, phone_verified_at, email_verified_at,
                      password_changed_at, created_at, updated_at, last_login_at)
select a.phone, a.full_name, a.email,
       '$argon2id$v=19$m=19456,t=2,p=1$5cKJI7QPCsuvNv1OdAJk8g$anNddYqLf4hZfrtaly05RMLcRAVD2C8mEH97o+8MFW8',
       'active',
       case when a.phone like '+91%' then now() - a.age end,
       case when a.phone like '+91%' then null else now() - a.age end,
       now() - a.age, now() - a.age, now() - a.age, now() - a.age
from (values
    ('+919811100101', 'Ananya Sharma', 'ananya.sharma@demo.propzen.in', interval '20 days'),
    ('+919811100102', 'Vikram Mehta', 'vikram.mehta@demo.propzen.in', interval '19 days'),
    ('+919811100103', 'Neha Kapoor', 'neha.kapoor@demo.propzen.in', interval '18 days'),
    ('+971501112233', 'Sameer Khan', 'sameer.khan@demo.propzen.in', interval '17 days'),
    ('+919811100201', 'Arjun Malhotra', 'arjun@malhotraestates.demo.propzen.in', interval '25 days'),
    ('+919811100202', 'Kavya Reddy', 'kavya@reddyrealty.demo.propzen.in', interval '3 days')
) as a (phone, full_name, email, age)
where '${demo_data}' = 'true';

insert into account_roles (account_id, role, granted_at)
select a.id, case when a.email like '%@%.demo.propzen.in' then 'dealer' else 'customer' end, a.created_at
from accounts a
where '${demo_data}' = 'true' and a.email like '%demo.propzen.in';

-- Indian residents and one NRI living in the UAE.
insert into customer_profiles (account_id, residence_country_id, budget_min, budget_max, created_at, updated_at)
select a.id, (select id from countries where iso_code = p.country), p.budget_min, p.budget_max, a.created_at, a.created_at
from accounts a
join (values
    ('ananya.sharma@demo.propzen.in', 'IN', 15000000::bigint, 60000000::bigint),
    ('vikram.mehta@demo.propzen.in', 'IN', null, null),
    ('neha.kapoor@demo.propzen.in', 'IN', 8000000, 20000000),
    ('sameer.khan@demo.propzen.in', 'AE', 10000000, 25000000)
) as p (email, country, budget_min, budget_max) on p.email = a.email
where '${demo_data}' = 'true';

-- Everyone accepted the current Terms and Privacy Policy when they signed up.
insert into consents (account_id, policy_version_id, given_at, ip_address)
select a.id, pv.id, a.created_at, '127.0.0.1'
from accounts a
cross join (
    select distinct on (policy_type) id
    from policy_versions
    where effective_from <= now()
    order by policy_type, effective_from desc
) pv
where '${demo_data}' = 'true' and a.email like '%demo.propzen.in';

-- Arjun is approved (with the Free plan below); Kavya is waiting for review.
insert into dealer_profiles (account_id, company_name, rera_number, status, submitted_at, reviewed_at, reviewed_by,
                             created_at, updated_at)
select a.id, d.company, d.rera, d.status, a.created_at,
       case when d.status = 'approved' then a.created_at + interval '1 day' end,
       case when d.status = 'approved' then (select id from admins where email = 'admin@demo.propzen.in') end,
       a.created_at, a.created_at
from accounts a
join (values
    ('arjun@malhotraestates.demo.propzen.in', 'Malhotra Estates', 'RC/REP/HARERA/GGM/2024/1001', 'approved'),
    ('kavya@reddyrealty.demo.propzen.in', 'Reddy Realty', 'UPRERAAGT23456', 'pending_review')
) as d (email, company, rera, status) on d.email = a.email
where '${demo_data}' = 'true';

insert into dealer_subscriptions (dealer_id, plan_id, starts_at, ends_at, status, created_at, updated_at)
select dp.account_id, (select id from plans where code = 'free'), dp.reviewed_at, null, 'active', dp.reviewed_at, dp.reviewed_at
from dealer_profiles dp
join accounts a on a.id = dp.account_id
where '${demo_data}' = 'true' and a.email = 'arjun@malhotraestates.demo.propzen.in';

-- ------------------------------------------------------------------------------------------------------- listings

-- All six are Arjun's. Four live, one waiting for review, one paused. Prices are whole rupees (monthly for rent).
insert into properties (posted_by, locality_id, purpose, property_type, title, description, address_line, price,
                        area_sqft, bhk, latitude, longitude, details, status, submitted_at, created_at, updated_at,
                        reviewed_by, reviewed_at, published_at, paused_at)
select dealer.id, loc.id, l.purpose, l.property_type, l.title, l.description, l.address_line, l.price,
       l.area_sqft, l.bhk, l.latitude, l.longitude, l.details::jsonb, l.status,
       now() - l.age, now() - l.age, now() - l.age + interval '2 hours',
       case when l.status <> 'pending_review' then admin.id end,
       case when l.status <> 'pending_review' then now() - l.age + interval '2 hours' end,
       case when l.status in ('active', 'paused') then now() - l.age + interval '2 hours' end,
       case when l.status = 'paused' then now() - interval '1 day' end
from (values
    ('L1', 'GGN', 'Golf Course Road', 'sale', 'apartment',
     '3 BHK with golf course view, DLF The Crest',
     'Corner 3 BHK on the 21st floor with a wraparound balcony, modular kitchen, two covered parkings and a clear view of the golf course.',
     'Tower C, DLF The Crest, Sector 54', 51500000::bigint, 2350, 3, 28.448900::numeric, 77.101200::numeric,
     '{"bhk": 3, "bathrooms": 4, "furnishing": "semi", "floor": 21, "totalFloors": 35, "parkingSpots": 2, "facing": "north_east"}',
     'active', interval '10 days'),
    ('L2', 'GGN', 'Sohna Road', 'rent', 'apartment',
     'Semi-furnished 2 BHK near Sohna Road, ready to move',
     'Bright 2 BHK in a gated society with power backup, a clubhouse, a pool and a school within walking distance.',
     null, 48000, 1250, 2, 28.411500, 77.042300,
     '{"bhk": 2, "bathrooms": 2, "furnishing": "semi", "floor": 7, "totalFloors": 18, "securityDeposit": 96000, "maintenancePerMonth": 4000, "availableFrom": "2027-01-15"}',
     'active', interval '8 days'),
    ('L3', 'NOI', 'Noida Expressway', 'sale', 'apartment',
     'New 3 BHK on Noida Expressway with park view',
     'Two-year-old 3 BHK facing a landscaped central park, with a large living room, three bathrooms and one covered parking.',
     'Tower 4, Sector 150', 18500000, 1850, 3, 28.420100, 77.522800,
     '{"bhk": 3, "bathrooms": 3, "furnishing": "unfurnished", "floor": 12, "totalFloors": 30, "parkingSpots": 1, "facing": "east", "ageYears": 2}',
     'active', interval '6 days'),
    ('L4', 'DEL', 'Nehru Place', 'rent', 'commercial_office',
     'Furnished office for 30 people in Nehru Place',
     'Fully furnished office with 30 workstations, two cabins, a meeting room and a pantry, five minutes from the metro.',
     'Eros Corporate Tower, Nehru Place', 120000, 2200, null, 28.549300, 77.251500,
     '{"furnishing": "fully", "floor": 6, "totalFloors": 15, "parkingSpots": 4, "securityDeposit": 720000, "maintenancePerMonth": 15000, "availableFrom": "2027-01-01"}',
     'active', interval '5 days'),
    ('L5', 'GGN', 'Sohna Road', 'sale', 'plot',
     '250 sq yd corner plot near Sohna Road, gated township',
     'Freehold corner plot in a gated township with wide roads, a park, underground wiring and 24x7 security.',
     null, 9800000, 2250, null, 28.387000, 77.054000,
     '{"plotLengthFt": 50, "plotWidthFt": 45, "cornerPlot": true}',
     'pending_review', interval '1 day'),
    ('L6', 'NOI', 'Noida City Centre', 'rent', 'apartment',
     'Fully furnished 1 BHK next to Noida City Centre metro',
     'Compact fully furnished 1 BHK with a modular kitchen, air conditioning and a two-minute walk to the metro station.',
     null, 22000, 650, 1, 28.574600, 77.356000,
     '{"bhk": 1, "bathrooms": 1, "furnishing": "fully", "floor": 4, "totalFloors": 14, "securityDeposit": 44000, "availableFrom": "2027-02-01"}',
     'paused', interval '12 days')
) as l (code, city_code, locality, purpose, property_type, title, description, address_line, price, area_sqft, bhk,
        latitude, longitude, details, status, age)
join cities c on c.code = l.city_code
join localities loc on loc.city_id = c.id and lower(loc.name) = lower(l.locality)
cross join (select id from accounts where email = 'arjun@malhotraestates.demo.propzen.in') dealer
cross join (select id from admins where email = 'admin@demo.propzen.in') admin
where '${demo_data}' = 'true';

-- --------------------------------------------------------------------------------------------------------- photos

-- Already processed (ready); the first of each listing is its cover. Sizes come from demo-data/photos/manifest.tsv.
insert into property_photos (property_id, dealer_id, upload_key, photo_key, sort_order, status, size_bytes, width,
                             height, created_at, processed_at)
select p.id, p.posted_by, 'uploads/demo/' || ph.photo_id || '.jpg', 'dealers/demo/photos/' || ph.photo_id,
       ph.sort_order, 'ready', ph.size_bytes, ph.width, ph.height, p.submitted_at, p.submitted_at + interval '1 minute'
from (values
    ('3 BHK with golf course view, DLF The Crest', 'a55acb69-03cb-312e-9e44-312049660972', 0, 2000, 1500, 196234),
    ('3 BHK with golf course view, DLF The Crest', '216fc26c-0807-323d-b9dd-9a8cd8c1f4ac', 1, 2000, 1500, 113321),
    ('3 BHK with golf course view, DLF The Crest', '58a1709e-8f26-3c1f-85b8-852d51f374f0', 2, 1500, 2000, 116054),
    ('3 BHK with golf course view, DLF The Crest', '9edc19db-c63d-3c61-9372-f38736bf17c8', 3, 2000, 1500, 114753),
    ('3 BHK with golf course view, DLF The Crest', 'a71e7d36-81da-3e51-ad84-e0aeeb4c7118', 4, 2000, 1500, 123904),
    ('Semi-furnished 2 BHK near Sohna Road, ready to move', '5e085a9f-ee1f-3f90-b201-114777bcdb75', 0, 2000, 1500, 113775),
    ('Semi-furnished 2 BHK near Sohna Road, ready to move', '31927e5d-e480-3fb4-a3e7-f9029ec46bab', 1, 2000, 1500, 114505),
    ('Semi-furnished 2 BHK near Sohna Road, ready to move', 'd2673917-baa9-3f0e-9caf-65e2030bdc49', 2, 2000, 1500, 108977),
    ('Semi-furnished 2 BHK near Sohna Road, ready to move', '345b3f59-ea6c-31bc-91ac-de90dc49dc77', 3, 1500, 2000, 106707),
    ('Semi-furnished 2 BHK near Sohna Road, ready to move', '4e4f89db-5f1a-3980-a796-7306d245f561', 4, 2000, 1500, 111450),
    ('New 3 BHK on Noida Expressway with park view', '2c21ab26-9687-3e3a-aa0b-781432733c5f', 0, 2000, 1500, 195816),
    ('New 3 BHK on Noida Expressway with park view', 'bb5eefce-734a-38eb-8ad3-41f3e32af96e', 1, 2000, 1500, 118121),
    ('New 3 BHK on Noida Expressway with park view', '76bf0632-29d0-3663-9638-6393f415d98a', 2, 2000, 1500, 114563),
    ('New 3 BHK on Noida Expressway with park view', 'edafb8b3-4bfd-3742-bd85-0883ff44f3d6', 3, 2000, 1500, 109031),
    ('Furnished office for 30 people in Nehru Place', '1df5f366-9a6c-34bc-a197-a14aa2613e16', 0, 2000, 1500, 113958),
    ('Furnished office for 30 people in Nehru Place', '84455d8f-7a68-35f6-835e-2697e3559760', 1, 2000, 1500, 120761),
    ('Furnished office for 30 people in Nehru Place', 'b60676c2-a18b-3300-aea1-348f264dd91f', 2, 2000, 1500, 117316),
    ('Furnished office for 30 people in Nehru Place', '34a98b0b-694a-3b35-9717-ea09fc6f26ed', 3, 2000, 1500, 116494),
    ('250 sq yd corner plot near Sohna Road, gated township', '6e11d8fb-3c9a-39e9-928a-f753e0191ab5', 0, 2000, 1500, 134674),
    ('250 sq yd corner plot near Sohna Road, gated township', 'b0187cc9-90a8-3065-8b84-054360a6ed79', 1, 2000, 1500, 134092),
    ('250 sq yd corner plot near Sohna Road, gated township', 'd481ce82-c299-34b0-ac01-d1515bbb9ec0', 2, 2000, 1500, 124565),
    ('250 sq yd corner plot near Sohna Road, gated township', '6baef0ad-8e88-311a-9d2b-c4a3ef31a9ee', 3, 2000, 1500, 115757),
    ('Fully furnished 1 BHK next to Noida City Centre metro', '32235684-ce26-3032-bdd9-27639bf6e3f6', 0, 2000, 1500, 113987),
    ('Fully furnished 1 BHK next to Noida City Centre metro', '6fd09d7c-d7ff-3962-b808-fb25f035fe03', 1, 2000, 1500, 114735),
    ('Fully furnished 1 BHK next to Noida City Centre metro', '4fc69356-7f2a-3adc-9132-6e638b268156', 2, 2000, 1500, 109244),
    ('Fully furnished 1 BHK next to Noida City Centre metro', '1ce78b0f-2fa8-31cf-8028-463a3691e35d', 3, 1500, 2000, 106865)
) as ph (title, photo_id, sort_order, width, height, size_bytes)
join properties p on p.title = ph.title
join accounts dealer on dealer.id = p.posted_by and dealer.email = 'arjun@malhotraestates.demo.propzen.in'
where '${demo_data}' = 'true';

-- ------------------------------------------------------------------------------------------------------ enquiries

-- Already delivered to the dealer (so no alerts are sent at startup). Ananya's has been opened; the other two are new.
insert into leads (property_id, customer_id, dealer_id, request_id, message, status, delivery_attempts, claimed_at,
                   contact_shared_at, created_at, delivered_at, seen_at)
select p.id, customer.id, p.posted_by, e.request_id, e.message, 'delivered', 1, now() - e.age,
       now() - e.age, now() - e.age, now() - e.age + interval '1 minute',
       case when e.seen then now() - e.age + interval '3 hours' end
from (values
    ('ananya.sharma@demo.propzen.in', '3 BHK with golf course view, DLF The Crest', 'demo-lead-0001',
     'Is this still available? I can visit on Saturday morning.', true, interval '4 days'),
    ('vikram.mehta@demo.propzen.in', 'Semi-furnished 2 BHK near Sohna Road, ready to move', 'demo-lead-0002',
     'What is the maintenance charge, and are pets allowed?', false, interval '2 days'),
    ('sameer.khan@demo.propzen.in', 'New 3 BHK on Noida Expressway with park view', 'demo-lead-0003',
     'I live in Dubai. Can we do a video call walkthrough next week?', false, interval '1 day')
) as e (customer_email, title, request_id, message, seen, age)
join accounts customer on customer.email = e.customer_email
join properties p on p.title = e.title
join accounts dealer on dealer.id = p.posted_by and dealer.email = 'arjun@malhotraestates.demo.propzen.in'
where '${demo_data}' = 'true';
