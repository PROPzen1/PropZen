# Propzen API walkthrough

First run 2026-10-29T23:18:38; dashboard lists and profiles added later, last update 2026-10-30T10:15:04 (IST). Against a local Propzen app (`http://localhost:8080`): local PostgreSQL, Redis, ElasticMQ for the queue (mimics Amazon SQS) and, from section 14, MinIO for photos (mimics Amazon S3). SMS and email are not really sent locally; the fake senders write them to the app log, which is where the codes in this walkthrough came from.

**Result: 322 of 322 calls returned the expected status.**

Access and refresh tokens are shortened (`…(masked)`) so this file never contains working tokens. Passwords are demo values.

## People used

| Key | Who | Kind | Mobile | Email | Codes by |
| --- | --- | --- | --- | --- | --- |
| Admin | Demo Admin | admin | +919876500001 | admin@propzen-demo.in | SMS |
| C1 | Asha Rao | customer | +919876500101 | asha.rao@propzen-demo.in | SMS |
| C2 | Rahul Verma | customer | +919876500102 | rahul.verma@propzen-demo.in | SMS |
| C3 | Fatima Khan (NRI, UAE) | customer | +971501234567 | fatima.khan@propzen-demo.in | EMAIL |
| D1 | Ravi Kumar | dealer | +919876500201 | ravi@kumarrealty-demo.in | SMS |
| D2 | Meera Iyer | dealer | +919876500202 | meera@iyerhomes-demo.in | SMS |
| D3 | Sunil Shah | dealer | +919876500203 | sunil.shah@propzen-demo.in | SMS |

The admin was created beforehand with the one-off command:

```
java -jar propzen.jar --create-admin --email=admin@propzen-demo.in --name="Demo Admin" --phone=9876500001
```

## Summary of calls

| # | Step | Call | Expected | Got | |
| --- | --- | --- | --- | --- | --- |
| 1 | Current Terms of Use and Privacy Policy | `GET /api/v1/policies/current` | 200 | 200 | ✅ |
| 2 | Countries for the mobile-number picker and NRI residence (first 3 of 249 shown) | `GET /api/v1/countries` | 200 | 200 | ✅ |
| 3 | Admin: start setting a password | `POST /api/v1/admin/auth/password/start` | 200 | 200 | ✅ |
| 4 | Admin: enter the SMS code and the new password | `POST /api/v1/admin/auth/password/complete` | 200 | 200 | ✅ |
| 5 | C1: submit the customer sign-up form | `POST /api/v1/auth/signup/customer` | 200 | 200 | ✅ |
| 6 | C1: resend immediately (within the 30-second wait) | `POST /api/v1/auth/signup/resend` | 429 | 429 | ✅ |
| 7 | C1: resend after the wait | `POST /api/v1/auth/signup/resend` | 200 | 200 | ✅ |
| 8 | C1: the first code no longer works after a resend | `POST /api/v1/auth/signup/verify` | 400 | 400 | ✅ |
| 9 | C1: enter the new code (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 10 | C1: who am I | `GET /api/v1/me` | 200 | 200 | ✅ |
| 11 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 12 | C1: the old access token stops working at once | `GET /api/v1/me` | 401 | 401 | ✅ |
| 13 | C1: log in with a wrong password | `POST /api/v1/auth/login/password` | 401 | 401 | ✅ |
| 14 | C1: log in with the phone typed with a space | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 15 | C1: who am I | `GET /api/v1/me` | 200 | 200 | ✅ |
| 16 | C1: refresh the tokens | `POST /api/v1/auth/refresh` | 200 | 200 | ✅ |
| 17 | C1: the new access token works | `GET /api/v1/me` | 200 | 200 | ✅ |
| 18 | C1: a customer can't open the dealer profile | `GET /api/v1/dealer/profile` | 403 | 403 | ✅ |
| 19 | C1: replaying the old refresh token (treated as stolen) | `POST /api/v1/auth/refresh` | 401 | 401 | ✅ |
| 20 | C1: so the newest access token stops working too | `GET /api/v1/me` | 401 | 401 | ✅ |
| 21 | C1: log in again | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 22 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 23 | C2: submit the customer sign-up form | `POST /api/v1/auth/signup/customer` | 200 | 200 | ✅ |
| 24 | C2: enter a wrong code | `POST /api/v1/auth/signup/verify` | 400 | 400 | ✅ |
| 25 | C2: enter the right code (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 26 | C2: who am I | `GET /api/v1/me` | 200 | 200 | ✅ |
| 27 | C2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 28 | C2: log in with the email in capitals | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 29 | C2: forgot password: start | `POST /api/v1/auth/password-reset/start` | 200 | 200 | ✅ |
| 30 | C2: forgot password: an unknown email gets the same answer (no code sent) | `POST /api/v1/auth/password-reset/start` | 200 | 200 | ✅ |
| 31 | C2: forgot password: code and new password (logged in here) | `POST /api/v1/auth/password-reset/complete` | 200 | 200 | ✅ |
| 32 | C2: the earlier session (another device) was logged out | `GET /api/v1/me` | 401 | 401 | ✅ |
| 33 | C2: the old password no longer works | `POST /api/v1/auth/login/password` | 401 | 401 | ✅ |
| 34 | C2: who am I (new session) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 35 | C2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 36 | C3: submit the customer sign-up form | `POST /api/v1/auth/signup/customer` | 200 | 200 | ✅ |
| 37 | C3: enter the code from the email (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 38 | C3: who am I | `GET /api/v1/me` | 200 | 200 | ✅ |
| 39 | C3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 40 | C3: log in with the UAE mobile and country | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 41 | C3: who am I | `GET /api/v1/me` | 200 | 200 | ✅ |
| 42 | C3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 43 | D1: submit the dealer sign-up form | `POST /api/v1/auth/signup/dealer` | 200 | 200 | ✅ |
| 44 | D1: enter the code (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 45 | D1: who am I (pending review) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 46 | D1: my dealer profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 47 | D1: my plan (none until approved) | `GET /api/v1/dealer/plan` | 404 | 404 | ✅ |
| 48 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 49 | D2: submit the dealer sign-up form | `POST /api/v1/auth/signup/dealer` | 200 | 200 | ✅ |
| 50 | D2: enter the code (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 51 | D2: who am I (pending review) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 52 | D2: my dealer profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 53 | D2: my plan (none until approved) | `GET /api/v1/dealer/plan` | 404 | 404 | ✅ |
| 54 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 55 | D3: submit the dealer sign-up form | `POST /api/v1/auth/signup/dealer` | 200 | 200 | ✅ |
| 56 | D3: enter the code (account created, logged in) | `POST /api/v1/auth/signup/verify` | 200 | 200 | ✅ |
| 57 | D3: who am I (pending review) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 58 | D3: my dealer profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 59 | D3: my plan (none until approved) | `GET /api/v1/dealer/plan` | 404 | 404 | ✅ |
| 60 | D3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 61 | Admin: log in with a wrong password | `POST /api/v1/admin/auth/login` | 401 | 401 | ✅ |
| 62 | Admin: log in step 1, email and password (SMS code sent, no tokens yet) | `POST /api/v1/admin/auth/login` | 200 | 200 | ✅ |
| 63 | Admin: log in step 2, the SMS code | `POST /api/v1/admin/auth/login/verify` | 200 | 200 | ✅ |
| 64 | Admin: who am I | `GET /api/v1/admin/me` | 200 | 200 | ✅ |
| 65 | Admin: list customers (NOT BUILT YET) | `GET /api/v1/admin/customers` | 404 | 404 | ✅ |
| 66 | Admin: list all dealers (NOT BUILT YET) | `GET /api/v1/admin/dealers` | 404 | 404 | ✅ |
| 67 | Admin: pending dealer approvals, oldest first | `GET /api/v1/admin/dealers/pending` | 200 | 200 | ✅ |
| 68 | Admin: look at D3's application | `GET /api/v1/admin/dealers/6` | 200 | 200 | ✅ |
| 69 | Admin: reject without a reason | `POST /api/v1/admin/dealers/6/reject` | 400 | 400 | ✅ |
| 70 | Admin: reject D3 with a reason | `POST /api/v1/admin/dealers/6/reject` | 200 | 200 | ✅ |
| 71 | Admin: approve D1 | `POST /api/v1/admin/dealers/4/approve` | 200 | 200 | ✅ |
| 72 | Admin: approve D2 | `POST /api/v1/admin/dealers/5/approve` | 200 | 200 | ✅ |
| 73 | Admin: approving D3 now is refused (already decided) | `POST /api/v1/admin/dealers/6/approve` | 409 | 409 | ✅ |
| 74 | Admin: pending list is now empty | `GET /api/v1/admin/dealers/pending` | 200 | 200 | ✅ |
| 75 | Admin: log out | `POST /api/v1/admin/auth/logout` | 200 | 200 | ✅ |
| 76 | Admin: the admin token stops working | `GET /api/v1/admin/me` | 401 | 401 | ✅ |
| 77 | D1: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 78 | D1: who am I (approved) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 79 | D1: my plan (Free) | `GET /api/v1/dealer/plan` | 200 | 200 | ✅ |
| 80 | D1: my dealer profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 81 | D1: try to change approved business details | `PUT /api/v1/dealer/profile` | 409 | 409 | ✅ |
| 82 | D1: try an admin endpoint with a dealer token | `GET /api/v1/admin/dealers/pending` | 401 | 401 | ✅ |
| 83 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 84 | D2: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 85 | D2: who am I (approved) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 86 | D2: my plan (Free) | `GET /api/v1/dealer/plan` | 200 | 200 | ✅ |
| 87 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 88 | D3: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 89 | D3: who am I (rejected, with the reason) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 90 | D3: my dealer profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 91 | D3: my plan (none) | `GET /api/v1/dealer/plan` | 404 | 404 | ✅ |
| 92 | D3: fix the RERA number and resubmit | `PUT /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 93 | D3: who am I (back to pending review) | `GET /api/v1/me` | 200 | 200 | ✅ |
| 94 | D3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 95 | Admin: log in step 1, email and password | `POST /api/v1/admin/auth/login` | 200 | 200 | ✅ |
| 96 | Admin: log in step 2, the SMS code | `POST /api/v1/admin/auth/login/verify` | 200 | 200 | ✅ |
| 97 | Customers: no filters (active only, newest first, page 0 of size 20) | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 98 | Customers: search by name | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 99 | Customers: search by phone, typed with a space | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 100 | Customers: residence not given yet | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 101 | Customers: NRIs (none yet: residence not recorded) | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 102 | Customers: sorted by name, page 0 of size 2 | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 103 | Customers: sorted by name, page 1 of size 2 | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 104 | Customers: signed up today (India time) | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 105 | Customers: every status, including suspended and deleted | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 106 | Customers: bad filters are all reported together | `POST /api/v1/admin/customers/search` | 400 | 400 | ✅ |
| 107 | Customers: end date before start date | `POST /api/v1/admin/customers/search` | 400 | 400 | ✅ |
| 108 | Customers: unknown residence country | `POST /api/v1/admin/customers/search` | 400 | 400 | ✅ |
| 109 | Customer C3 (NRI by phone number) | `GET /api/v1/admin/customers/3` | 200 | 200 | ✅ |
| 110 | Customer view of a dealer's id | `GET /api/v1/admin/customers/4` | 404 | 404 | ✅ |
| 111 | Dealers: no filters (every review status, active accounts, newest first) | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 112 | Dealers: approved only (with their plan) | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 113 | Dealers: waiting for review (D3 resubmitted) | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 114 | Dealers: search by name or company | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 115 | Dealers: search by part of the RERA number | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 116 | Dealers: oldest submission first | `POST /api/v1/admin/dealers/search` | 200 | 200 | ✅ |
| 117 | Dealers: bad filters | `POST /api/v1/admin/dealers/search` | 400 | 400 | ✅ |
| 118 | C1: log in (to show customers can't use admin lists) | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 119 | C1: customer token on the admin customer list | `POST /api/v1/admin/customers/search` | 401 | 401 | ✅ |
| 120 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 121 | Admin: log out | `POST /api/v1/admin/auth/logout` | 200 | 200 | ✅ |
| 122 | C3 (NRI): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 123 | C3: my profile (no residence or budget yet) | `GET /api/v1/customer/profile` | 200 | 200 | ✅ |
| 124 | C3: save name, residence (UAE) and budget | `PUT /api/v1/customer/profile` | 200 | 200 | ✅ |
| 125 | C3: my profile now shows the UAE and NRI | `GET /api/v1/customer/profile` | 200 | 200 | ✅ |
| 126 | C3: a maximum below the minimum | `PUT /api/v1/customer/profile` | 400 | 400 | ✅ |
| 127 | C3: an unknown country | `PUT /api/v1/customer/profile` | 400 | 400 | ✅ |
| 128 | C3: email and phone in the form are ignored | `PUT /api/v1/customer/profile` | 200 | 200 | ✅ |
| 129 | C3: a customer can't open the dealer profile | `GET /api/v1/dealer/profile` | 403 | 403 | ✅ |
| 130 | C3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 131 | C1: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 132 | C1: record residence India and a budget | `PUT /api/v1/customer/profile` | 200 | 200 | ✅ |
| 133 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 134 | Admin: log in step 1 | `POST /api/v1/admin/auth/login` | 200 | 200 | ✅ |
| 135 | Admin: log in step 2, the SMS code | `POST /api/v1/admin/auth/login/verify` | 200 | 200 | ✅ |
| 136 | Admin: NRI customers now finds C3 | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 137 | Admin: Indian residents finds C1 | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 138 | Admin: residence not given yet finds C2 | `POST /api/v1/admin/customers/search` | 200 | 200 | ✅ |
| 139 | Admin: log out | `POST /api/v1/admin/auth/logout` | 200 | 200 | ✅ |
| 140 | D3 (pending review): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 141 | D3: my profile (personal and business details, review status) | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 142 | D3: save name and company (stays in the queue at the same place) | `PUT /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 143 | D3: a dealer can't open the customer profile | `GET /api/v1/customer/profile` | 403 | 403 | ✅ |
| 144 | D3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 145 | D1 (approved): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 146 | D1: my profile | `GET /api/v1/dealer/profile` | 200 | 200 | ✅ |
| 147 | D1: try to change the name (approved profile is locked) | `PUT /api/v1/dealer/profile` | 409 | 409 | ✅ |
| 148 | D1: my plan (separate endpoint) | `GET /api/v1/dealer/plan` | 200 | 200 | ✅ |
| 149 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 150 | Cities (public) | `GET /api/v1/cities` | 200 | 200 | ✅ |
| 151 | Gurugram: typing 'sohna' | `GET /api/v1/localities/suggest?cityId=2&q=sohna` | 200 | 200 | ✅ |
| 152 | Gurugram: a typo, 'sohana road' | `GET /api/v1/localities/suggest?cityId=2&q=sohana%20road` | 200 | 200 | ✅ |
| 153 | Gurugram: 'golf course' | `GET /api/v1/localities/suggest?cityId=2&q=golf%20course` | 200 | 200 | ✅ |
| 154 | Greater Noida: another spelling, 'noida extension' | `GET /api/v1/localities/suggest?cityId=5&q=noida%20extension` | 200 | 200 | ✅ |
| 155 | Delhi: an abbreviation, 'gk 2' | `GET /api/v1/localities/suggest?cityId=7&q=gk%202` | 200 | 200 | ✅ |
| 156 | Ghaziabad: a misspelling, 'indrapuram' | `GET /api/v1/localities/suggest?cityId=4&q=indrapuram` | 200 | 200 | ✅ |
| 157 | Meerut: 'pallav' | `GET /api/v1/localities/suggest?cityId=3&q=pallav` | 200 | 200 | ✅ |
| 158 | Gurugram: a Ghaziabad locality isn't suggested | `GET /api/v1/localities/suggest?cityId=2&q=indirapuram` | 200 | 200 | ✅ |
| 159 | Unknown city | `GET /api/v1/localities/suggest?cityId=999999&q=sohna` | 400 | 400 | ✅ |
| 160 | Too little text | `GET /api/v1/localities/suggest?cityId=2&q=s` | 400 | 400 | ✅ |
| 161 | C2: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 162 | C2: choose Gurugram as preferred city | `PUT /api/v1/customer/profile` | 200 | 200 | ✅ |
| 163 | C2: a city that isn't offered | `PUT /api/v1/customer/profile` | 400 | 400 | ✅ |
| 164 | C2: my profile | `GET /api/v1/customer/profile` | 200 | 200 | ✅ |
| 165 | C2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 166 | Cities | `GET /api/v1/cities` | 200 | 200 | ✅ |
| 167 | Gurugram localities matching 'golf course' | `GET /api/v1/localities/suggest?cityId=2&q=golf%20course` | 200 | 200 | ✅ |
| 168 | Gurugram localities matching 'sohna road' | `GET /api/v1/localities/suggest?cityId=2&q=sohna%20road` | 200 | 200 | ✅ |
| 169 | Gurugram localities matching 'dlf phase 4' | `GET /api/v1/localities/suggest?cityId=2&q=dlf%20phase%204` | 200 | 200 | ✅ |
| 170 | D1 (approved): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 171 | D1: slots before posting | `GET /api/v1/dealer/listings/usage` | 200 | 200 | ✅ |
| 172 | D1: post a 3 BHK apartment for rent | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 173 | D1: post a builder floor for sale | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 174 | D1: post a plot for sale | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 175 | D1: a form with several mistakes (all reported together) | `POST /api/v1/dealer/listings` | 400 | 400 | ✅ |
| 176 | D1: my listings | `POST /api/v1/dealer/listings/search` | 200 | 200 | ✅ |
| 177 | D1: my listings for sale, most expensive first | `POST /api/v1/dealer/listings/search` | 200 | 200 | ✅ |
| 178 | D1: one listing | `GET /api/v1/dealer/listings/1` | 200 | 200 | ✅ |
| 179 | D1: edit the rental while it waits for review (rent lowered) | `PUT /api/v1/dealer/listings/1` | 200 | 200 | ✅ |
| 180 | D1: slots after posting three | `GET /api/v1/dealer/listings/usage` | 200 | 200 | ✅ |
| 181 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 182 | D2 (approved): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 183 | D2: post an office for rent | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 184 | D2: someone else's listing looks like it doesn't exist | `GET /api/v1/dealer/listings/1` | 404 | 404 | ✅ |
| 185 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 186 | D3 (waiting for review): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 187 | D3: posting before approval is refused | `POST /api/v1/dealer/listings` | 403 | 403 | ✅ |
| 188 | D3: slots (no plan yet) | `GET /api/v1/dealer/listings/usage` | 200 | 200 | ✅ |
| 189 | D3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 190 | C1 (customer): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 191 | C1: a customer can't post listings | `POST /api/v1/dealer/listings` | 403 | 403 | ✅ |
| 192 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 193 | Cities | `GET /api/v1/cities` | 200 | 200 | ✅ |
| 194 | Gurugram localities matching 'golf course' | `GET /api/v1/localities/suggest?cityId=2&q=golf%20course` | 200 | 200 | ✅ |
| 195 | Gurugram localities matching 'sohna road' | `GET /api/v1/localities/suggest?cityId=2&q=sohna%20road` | 200 | 200 | ✅ |
| 196 | D1 (approved): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 197 | D1: upload links refuse PNG for now | `POST /api/v1/dealer/photos/upload-links` | 400 | 400 | ✅ |
| 198 | D1: upload links for 5 photos (living-room.jpg, bedroom.jpg, kitchen.jpg, balcony.jpg, view.jpg) | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 199 | D1's browser: upload living-room.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 200 | D1's browser: upload bedroom.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 201 | D1's browser: upload kitchen.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 202 | D1's browser: upload balcony.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/63ce6ec2-a04d-4f32-bfcd-c40ba999302e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 203 | D1's browser: upload view.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/ad513b52-0c51-4a6a-b718-65c633b2e453.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 204 | D1: one more upload link, to show a link only takes its exact file | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 205 | D1's browser: send a different file (other size) to that link: S3 refuses | `PUT http://localhost:9000/propzen-local-photos/uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 403 | 403 | ✅ |
| 206 | D1's browser: send the right file to that link | `PUT http://localhost:9000/propzen-local-photos/uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 207 | D1: post with only 3 photos (4 to 15 needed) | `POST /api/v1/dealer/listings` | 400 | 400 | ✅ |
| 208 | D1: post the apartment with 5 photos, in order (living room is the cover) | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 209 | D1: the listing after the worker ran | `GET /api/v1/dealer/listings/7` | 200 | 200 | ✅ |
| 210 | Anyone (no login): the cover's thumb | `GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg` | 200 | 200 | ✅ |
| 211 | Anyone (no login): the cover's medium version | `GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg` | 200 | 200 | ✅ |
| 212 | Anyone (no login): the cover's large version | `GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg` | 200 | 200 | ✅ |
| 213 | Anyone (no login): the original is private | `GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/original.jpg` | 403 | 403 | ✅ |
| 214 | D1: edit while waiting for review: kitchen becomes the cover, the view is removed, one new photo added | `PUT /api/v1/dealer/listings/7` | 200 | 200 | ✅ |
| 215 | D1: the listing after the edit was processed | `GET /api/v1/dealer/listings/7` | 200 | 200 | ✅ |
| 216 | D1: upload links for 4 photos (not-a-photo.jpg, plot-1.jpg, plot-2.jpg, plot-3.jpg) | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 217 | D1's browser: upload not-a-photo.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/639418a5-5109-42ac-bcfa-f9c3ec7f252d.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 218 | D1's browser: upload plot-1.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/ec9cdde8-b7aa-4bdc-924f-0141422c9abe.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 219 | D1's browser: upload plot-2.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/58329635-cc61-4eb2-8723-3f2018c148fd.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 220 | D1's browser: upload plot-3.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/907ea076-26b0-42a3-8f35-d75745577834.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 221 | D1: post a plot whose first 'photo' is really a text file | `POST /api/v1/dealer/listings` | 200 | 200 | ✅ |
| 222 | D1: the plot after processing: the fake photo failed, with a reason | `GET /api/v1/dealer/listings/8` | 200 | 200 | ✅ |
| 223 | D1: my listings (cover photo only per item) | `POST /api/v1/dealer/listings/search` | 200 | 200 | ✅ |
| 224 | D1: upload links for 1 photos (plot-4.jpg) | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 225 | D1's browser: upload plot-4.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/7972271a-b017-4673-a3b6-12410a285069.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 226 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 227 | D2 (approved): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 228 | D2: upload links for 3 photos (plot-1.jpg, plot-2.jpg, plot-3.jpg) | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 229 | D2's browser: upload plot-1.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/5/2b9a4ae5-e5e1-4bbf-a015-1faebdeac791.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 230 | D2's browser: upload plot-2.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/5/71e205d9-07e1-43cf-8ba9-9b2bfa4554e4.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 231 | D2's browser: upload plot-3.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/5/04f852ff-0359-4276-a721-a5c91e6c9f1e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 232 | D2: try to use one of D1's uploads | `POST /api/v1/dealer/listings` | 400 | 400 | ✅ |
| 233 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 234 | D3 (waiting for review): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 235 | D3: no upload links before approval | `POST /api/v1/dealer/photos/upload-links` | 403 | 403 | ✅ |
| 236 | D3: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 237 | Admin: log in step 1, email and password | `POST /api/v1/admin/auth/login` | 200 | 200 | ✅ |
| 238 | Admin: log in step 2, the SMS code | `POST /api/v1/admin/auth/login/verify` | 200 | 200 | ✅ |
| 239 | Admin: the review queue (waiting listings, oldest first) | `POST /api/v1/admin/listings/search` | 200 | 200 | ✅ |
| 240 | Cities | `GET /api/v1/cities` | 200 | 200 | ✅ |
| 241 | Admin: waiting rentals in Gurugram | `POST /api/v1/admin/listings/search` | 200 | 200 | ✅ |
| 242 | Admin: D1's newest waiting apartment | `POST /api/v1/admin/listings/search` | 200 | 200 | ✅ |
| 243 | Admin: D1's newest waiting plot | `POST /api/v1/admin/listings/search` | 200 | 200 | ✅ |
| 244 | Admin: open the apartment (all photos, dealer details, dealer's listings by status) | `GET /api/v1/admin/listings/5` | 200 | 200 | ✅ |
| 245 | Admin: approve listing 2, which has no photos | `POST /api/v1/admin/listings/2/approve` | 409 | 409 | ✅ |
| 246 | Admin: reject listing 2 with a reason | `POST /api/v1/admin/listings/2/reject` | 200 | 200 | ✅ |
| 247 | Admin: a reason that's too short | `POST /api/v1/admin/listings/3/reject` | 400 | 400 | ✅ |
| 248 | Admin: approve the apartment | `POST /api/v1/admin/listings/5/approve` | 200 | 200 | ✅ |
| 249 | Admin: approve it again (already decided) | `POST /api/v1/admin/listings/5/approve` | 409 | 409 | ✅ |
| 250 | Admin: approve the plot whose first photo failed (3 usable) | `POST /api/v1/admin/listings/6/approve` | 409 | 409 | ✅ |
| 251 | Admin: reject the plot so the dealer can replace that photo | `POST /api/v1/admin/listings/6/reject` | 200 | 200 | ✅ |
| 252 | D1: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 253 | D1: my rejected listings (with reasons) | `POST /api/v1/dealer/listings/search` | 200 | 200 | ✅ |
| 254 | D1: slots (rejected listings don't use one) | `GET /api/v1/dealer/listings/usage` | 200 | 200 | ✅ |
| 255 | D1: open the rejected plot | `GET /api/v1/dealer/listings/6` | 200 | 200 | ✅ |
| 256 | D1: upload links for 1 photos (plot-4.jpg) | `POST /api/v1/dealer/photos/upload-links` | 200 | 200 | ✅ |
| 257 | D1's browser: upload plot-4.jpg straight to S3 (MinIO) | `PUT http://localhost:9000/propzen-local-photos/uploads/4/64dae150-ccaa-4ae2-900c-80eadaa14156.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)` | 200 | 200 | ✅ |
| 258 | D1: fix and resubmit the plot (failed photo replaced by a new one, as the cover) | `PUT /api/v1/dealer/listings/6` | 200 | 200 | ✅ |
| 259 | Admin: approve the resubmitted plot | `POST /api/v1/admin/listings/6/approve` | 200 | 200 | ✅ |
| 260 | D1: pause the live apartment | `POST /api/v1/dealer/listings/5/pause` | 200 | 200 | ✅ |
| 261 | D1: pause it again | `POST /api/v1/dealer/listings/5/pause` | 409 | 409 | ✅ |
| 262 | D1: resume it | `POST /api/v1/dealer/listings/5/resume` | 200 | 200 | ✅ |
| 263 | D1: editing a live listing isn't possible yet | `PUT /api/v1/dealer/listings/5` | 409 | 409 | ✅ |
| 264 | D1: mark the apartment sold | `POST /api/v1/dealer/listings/5/sold` | 200 | 200 | ✅ |
| 265 | D1: resume a sold listing | `POST /api/v1/dealer/listings/5/resume` | 409 | 409 | ✅ |
| 266 | D1: slots after selling | `GET /api/v1/dealer/listings/usage` | 200 | 200 | ✅ |
| 267 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 268 | D2: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 269 | D2: try to pause D1's plot | `POST /api/v1/dealer/listings/6/pause` | 404 | 404 | ✅ |
| 270 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 271 | Admin: D1's listings that are live | `POST /api/v1/admin/listings/search` | 200 | 200 | ✅ |
| 272 | Admin: a dealer's token can't open admin endpoints | `POST /api/v1/admin/listings/search` | 401 | 401 | ✅ |
| 273 | Admin: log out | `POST /api/v1/admin/auth/logout` | 200 | 200 | ✅ |
| 274 | Cities | `GET /api/v1/cities` | 200 | 200 | ✅ |
| 275 | Gurugram localities matching 'sohna road' | `GET /api/v1/localities/suggest?cityId=2&q=sohna%20road` | 200 | 200 | ✅ |
| 276 | Buy in Gurugram (newest first) | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 277 | Buy in Gurugram: plots on Sohna Road | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 278 | Buy in Gurugram: 3 BHK under 6 crore, cheapest first | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 279 | Buy in Gurugram, one result per page | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 280 | Load more (the next cursor from the previous answer) | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 281 | The same cursor with different filters is refused | `POST /api/v1/listings/search` | 400 | 400 | ✅ |
| 282 | Search this map area (around Golf Course Road) | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 283 | Near me: within 5 km of a point on Sohna Road, nearest first | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 284 | Rent in Noida (nothing live there yet) | `POST /api/v1/listings/search` | 200 | 200 | ✅ |
| 285 | A search with mistakes | `POST /api/v1/listings/search` | 400 | 400 | ✅ |
| 286 | Sorting by nearest without a location | `POST /api/v1/listings/search` | 400 | 400 | ✅ |
| 287 | Open live listing 7 (ready photos, dealer name and company only) | `GET /api/v1/listings/7` | 200 | 200 | ✅ |
| 288 | Open it again (served from the cache) | `GET /api/v1/listings/7` | 200 | 200 | ✅ |
| 289 | Open listing 5 (sold): not found | `GET /api/v1/listings/5` | 404 | 404 | ✅ |
| 290 | Open listing 3 (waiting for review): not found | `GET /api/v1/listings/3` | 404 | 404 | ✅ |
| 291 | D1: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 292 | D1: pause listing 7 | `POST /api/v1/dealer/listings/7/pause` | 200 | 200 | ✅ |
| 293 | Customer: listing 7 is gone at once (its cached page was cleared) | `GET /api/v1/listings/7` | 404 | 404 | ✅ |
| 294 | D1: resume listing 7 | `POST /api/v1/dealer/listings/7/resume` | 200 | 200 | ✅ |
| 295 | Customer: listing 7 is back | `GET /api/v1/listings/7` | 200 | 200 | ✅ |
| 296 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 297 | C1 (customer): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 298 | C1: contact the dealer without agreeing to share contact details | `POST /api/v1/listings/7/leads` | 400 | 400 | ✅ |
| 299 | C1: contact the dealer of listing 7 | `POST /api/v1/listings/7/leads` | 200 | 200 | ✅ |
| 300 | C1: the same tap arrives again (network retry): same enquiry | `POST /api/v1/listings/7/leads` | 200 | 200 | ✅ |
| 301 | C1: a new enquiry about the same listing within 7 days | `POST /api/v1/listings/7/leads` | 200 | 200 | ✅ |
| 302 | C1: contact the dealer of listing 6, no message | `POST /api/v1/listings/6/leads` | 200 | 200 | ✅ |
| 303 | C1: listing 5 is sold | `POST /api/v1/listings/5/leads` | 404 | 404 | ✅ |
| 304 | C1: my enquiries (dealer's name and company, no contacts) | `POST /api/v1/customer/leads/search` | 200 | 200 | ✅ |
| 305 | C1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 306 | C2 (customer): log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 307 | C2: contact the dealer of listing 7 | `POST /api/v1/listings/7/leads` | 200 | 200 | ✅ |
| 308 | C2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 309 | Anyone (not logged in): contact a dealer | `POST /api/v1/listings/7/leads` | 401 | 401 | ✅ |
| 310 | D1: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 311 | D1: dealers can't send enquiries | `POST /api/v1/listings/6/leads` | 403 | 403 | ✅ |
| 312 | D1: inbox badge | `GET /api/v1/dealer/leads/summary` | 200 | 200 | ✅ |
| 313 | D1: inbox, newest first (customers' names, phones and emails) | `POST /api/v1/dealer/leads/search` | 200 | 200 | ✅ |
| 314 | D1: only leads for listing 7 | `POST /api/v1/dealer/leads/search` | 200 | 200 | ✅ |
| 315 | D1: open the oldest lead (marks it seen) | `GET /api/v1/dealer/leads/3` | 200 | 200 | ✅ |
| 316 | D1: unseen leads only | `POST /api/v1/dealer/leads/search` | 200 | 200 | ✅ |
| 317 | D1: inbox badge after opening one | `GET /api/v1/dealer/leads/summary` | 200 | 200 | ✅ |
| 318 | D1: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |
| 319 | D2: log in | `POST /api/v1/auth/login/password` | 200 | 200 | ✅ |
| 320 | D2: open one of D1's leads | `GET /api/v1/dealer/leads/5` | 404 | 404 | ✅ |
| 321 | D2: own inbox (empty) | `POST /api/v1/dealer/leads/search` | 200 | 200 | ✅ |
| 322 | D2: log out | `POST /api/v1/auth/logout` | 200 | 200 | ✅ |

## 1. Reference data for the sign-up forms

Public endpoints the forms load first: the policies to accept, and the country picker.

### 1. Current Terms of Use and Privacy Policy

`GET /api/v1/policies/current`: expected **200**, got **200** ✅ (60 ms)

Response:

```json
[
  {
    "id": 1,
    "type": "TERMS",
    "version": "draft-1",
    "effectiveFrom": "2026-09-30T18:30:00Z",
    "content": "DRAFT - NOT FOR LAUNCH. Propzen Terms of Use placeholder. The final terms will be written and reviewed by a lawyer before Propzen launches."
  },
  {
    "id": 2,
    "type": "PRIVACY",
    "version": "draft-1",
    "effectiveFrom": "2026-09-30T18:30:00Z",
    "content": "DRAFT - NOT FOR LAUNCH. Propzen Privacy Policy placeholder. The final policy, covering the Digital Personal Data Protection Act 2023, will be written and reviewed by a lawyer before Propzen launches."
  }
]
```

### 2. Countries for the mobile-number picker and NRI residence (first 3 of 249 shown)

`GET /api/v1/countries`: expected **200**, got **200** ✅ (35 ms)

Response:

```json
[
  {
    "id": 3,
    "isoCode": "AF",
    "name": "Afghanistan",
    "dialingCode": "+93"
  },
  {
    "id": 15,
    "isoCode": "AX",
    "name": "Åland Islands",
    "dialingCode": "+358"
  },
  {
    "id": 6,
    "isoCode": "AL",
    "name": "Albania",
    "dialingCode": "+355"
  },
  "… 246 more items, 249 in total"
]
```


## 2. The demo admin sets a password

The admin was created with `--create-admin` (no password). They set one with an SMS code; this does not log them in.

### 3. Admin: start setting a password

`POST /api/v1/admin/auth/password/start`: expected **200**, got **200** ✅ (58 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in"
}
```

Response:

```json
{
  "resetId": "rnSoy0OIWv2PjeuQxSbSpA",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 4. Admin: enter the SMS code and the new password

`POST /api/v1/admin/auth/password/complete`: expected **200**, got **200** ✅ (92 ms)

Request:

```json
{
  "resetId": "rnSoy0OIWv2PjeuQxSbSpA",
  "code": "878711",
  "newPassword": "Admin demo pass 2026"
}
```

Response: _(empty body)_


## 3. Customer C1: Asha Rao (Indian number)

Full customer journey: sign-up with an SMS code (including the resend rules), being logged in straight away, logout, password login (phone typed with a space, after one wrong password), refresh, refresh-token reuse protection, and logout.

### 5. C1: submit the customer sign-up form

`POST /api/v1/auth/signup/customer`: expected **200**, got **200** ✅ (40 ms)

Request:

```json
{
  "fullName": "Asha Rao",
  "email": "asha.rao@propzen-demo.in",
  "mobile": "98765 00101",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ]
}
```

Response:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw",
  "channel": "sms",
  "sentTo": "+91 98*****101",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 6. C1: resend immediately (within the 30-second wait)

`POST /api/v1/auth/signup/resend`: expected **429**, got **429** ✅ (10 ms)

_Codes to the same number are at least 30 seconds apart._

Request:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw"
}
```

Response header: `Retry-After: 29`

Response:

```json
{
  "detail": "Please wait 29 seconds before requesting another code.",
  "instance": "/api/v1/auth/signup/resend",
  "status": 429,
  "title": "Too Many Requests",
  "code": "too_many_requests",
  "retryAfterSeconds": 29
}
```

### 7. C1: resend after the wait

`POST /api/v1/auth/signup/resend`: expected **200**, got **200** ✅ (24 ms)

Request:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw"
}
```

Response:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw",
  "channel": "sms",
  "sentTo": "+91 98*****101",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 8. C1: the first code no longer works after a resend

`POST /api/v1/auth/signup/verify`: expected **400**, got **400** ✅ (8 ms)

Request:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw",
  "code": "237644"
}
```

Response:

```json
{
  "detail": "That code isn't right. 4 tries left.",
  "instance": "/api/v1/auth/signup/verify",
  "status": 400,
  "title": "Bad Request",
  "code": "wrong_code",
  "attemptsLeft": 4
}
```

### 9. C1: enter the new code (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (59 ms)

Request:

```json
{
  "signupId": "65sqT9k0pfrv3ygyaoGOvw",
  "code": "006386"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "oyHnjzvkqskz…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 10. C1: who am I

`GET /api/v1/me`: expected **200**, got **200** ✅ (10 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 1,
  "fullName": "Asha Rao",
  "roles": [
    "customer"
  ]
}
```

### 11. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 12. C1: the old access token stops working at once

`GET /api/v1/me`: expected **401**, got **401** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 13. C1: log in with a wrong password

`POST /api/v1/auth/login/password`: expected **401**, got **401** ✅ (25 ms)

Request:

```json
{
  "identifier": "98765 00101",
  "mobileCountryCode": "IN",
  "password": "not my password"
}
```

Response:

```json
{
  "detail": "Phone/email or password is incorrect.",
  "instance": "/api/v1/auth/login/password",
  "status": 401,
  "title": "Unauthorized",
  "code": "invalid_credentials"
}
```

### 14. C1: log in with the phone typed with a space

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (22 ms)

Request:

```json
{
  "identifier": "98765 00101",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "ZKj0Di_p9Oth…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 15. C1: who am I

`GET /api/v1/me`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 1,
  "fullName": "Asha Rao",
  "roles": [
    "customer"
  ]
}
```

### 16. C1: refresh the tokens

`POST /api/v1/auth/refresh`: expected **200**, got **200** ✅ (9 ms)

Request:

```json
{
  "refreshToken": "ZKj0Di_p9Oth…(masked)"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "nBen3IOxBPm-…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 17. C1: the new access token works

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 1,
  "fullName": "Asha Rao",
  "roles": [
    "customer"
  ]
}
```

### 18. C1: a customer can't open the dealer profile

`GET /api/v1/dealer/profile`: expected **403**, got **403** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You don't have access to this.",
  "status": 403,
  "title": "Forbidden",
  "code": "forbidden"
}
```

### 19. C1: replaying the old refresh token (treated as stolen)

`POST /api/v1/auth/refresh`: expected **401**, got **401** ✅ (4 ms)

_Reuse of an already-replaced refresh token ends the whole session._

Request:

```json
{
  "refreshToken": "ZKj0Di_p9Oth…(masked)"
}
```

Response:

```json
{
  "detail": "Your session has ended. Please log in again.",
  "instance": "/api/v1/auth/refresh",
  "status": 401,
  "title": "Unauthorized",
  "code": "session_expired"
}
```

### 20. C1: so the newest access token stops working too

`GET /api/v1/me`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 21. C1: log in again

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (19 ms)

Request:

```json
{
  "identifier": "asha.rao@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "7o3o0G09Co_4…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 22. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 4. Customer C2: Rahul Verma (Indian number)

Sign-up with one wrong code first, logout, login by email typed in capitals, forgot password, and logout.

### 23. C2: submit the customer sign-up form

`POST /api/v1/auth/signup/customer`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "fullName": "Rahul Verma",
  "email": "rahul.verma@propzen-demo.in",
  "mobile": "9876500102",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ]
}
```

Response:

```json
{
  "signupId": "5k6zMzft4DWfgjJFTrnP3w",
  "channel": "sms",
  "sentTo": "+91 98*****102",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 24. C2: enter a wrong code

`POST /api/v1/auth/signup/verify`: expected **400**, got **400** ✅ (3 ms)

Request:

```json
{
  "signupId": "5k6zMzft4DWfgjJFTrnP3w",
  "code": "000000"
}
```

Response:

```json
{
  "detail": "That code isn't right. 4 tries left.",
  "instance": "/api/v1/auth/signup/verify",
  "status": 400,
  "title": "Bad Request",
  "code": "wrong_code",
  "attemptsLeft": 4
}
```

### 25. C2: enter the right code (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (8 ms)

Request:

```json
{
  "signupId": "5k6zMzft4DWfgjJFTrnP3w",
  "code": "478071"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "W8ygg_ijfS7n…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 2,
    "fullName": "Rahul Verma",
    "roles": [
      "customer"
    ]
  }
}
```

### 26. C2: who am I

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 2,
  "fullName": "Rahul Verma",
  "roles": [
    "customer"
  ]
}
```

### 27. C2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 28. C2: log in with the email in capitals

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (23 ms)

Request:

```json
{
  "identifier": "RAHUL.VERMA@PROPZEN-DEMO.IN",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "y3vC_taRkj6g…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 2,
    "fullName": "Rahul Verma",
    "roles": [
      "customer"
    ]
  }
}
```

### 29. C2: forgot password: start

`POST /api/v1/auth/password-reset/start`: expected **200**, got **200** ✅ (9 ms)

Request:

```json
{
  "identifier": "rahul.verma@propzen-demo.in"
}
```

Response:

```json
{
  "resetId": "AYV8rp32gmNV_yR61vmY2A",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 30. C2: forgot password: an unknown email gets the same answer (no code sent)

`POST /api/v1/auth/password-reset/start`: expected **200**, got **200** ✅ (3 ms)

Request:

```json
{
  "identifier": "nobody@propzen-demo.in"
}
```

Response:

```json
{
  "resetId": "8q55hhzj7UEg8lReD1ucBA",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 31. C2: forgot password: code and new password (logged in here)

`POST /api/v1/auth/password-reset/complete`: expected **200**, got **200** ✅ (26 ms)

Request:

```json
{
  "resetId": "AYV8rp32gmNV_yR61vmY2A",
  "code": "303780",
  "newPassword": "Rahul new pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "PLz5Y-OV29tV…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 2,
    "fullName": "Rahul Verma",
    "roles": [
      "customer"
    ]
  }
}
```

### 32. C2: the earlier session (another device) was logged out

`GET /api/v1/me`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 33. C2: the old password no longer works

`POST /api/v1/auth/login/password`: expected **401**, got **401** ✅ (17 ms)

Request:

```json
{
  "identifier": "rahul.verma@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "detail": "Phone/email or password is incorrect.",
  "instance": "/api/v1/auth/login/password",
  "status": 401,
  "title": "Unauthorized",
  "code": "invalid_credentials"
}
```

### 34. C2: who am I (new session)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 2,
  "fullName": "Rahul Verma",
  "roles": [
    "customer"
  ]
}
```

### 35. C2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 5. Customer C3: Fatima Khan (NRI, UAE number)

A foreign number gets its codes by email instead of SMS. Sign-up, logout, login by phone with the UAE country code, logout.

### 36. C3: submit the customer sign-up form

`POST /api/v1/auth/signup/customer`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "fullName": "Fatima Khan (NRI, UAE)",
  "email": "fatima.khan@propzen-demo.in",
  "mobile": "050 123 4567",
  "mobileCountryCode": "AE",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ]
}
```

Response:

```json
{
  "signupId": "WCCqwUBea24A3oycXpEQ2Q",
  "channel": "email",
  "sentTo": "f***@propzen-demo.in",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 37. C3: enter the code from the email (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (8 ms)

Request:

```json
{
  "signupId": "WCCqwUBea24A3oycXpEQ2Q",
  "code": "383861"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "o2LKbRM8uCFo…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 3,
    "fullName": "Fatima Khan (NRI, UAE)",
    "roles": [
      "customer"
    ]
  }
}
```

### 38. C3: who am I

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan (NRI, UAE)",
  "roles": [
    "customer"
  ]
}
```

### 39. C3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 40. C3: log in with the UAE mobile and country

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "identifier": "050 123 4567",
  "mobileCountryCode": "AE",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "Vmw4H1IRyHka…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 3,
    "fullName": "Fatima Khan (NRI, UAE)",
    "roles": [
      "customer"
    ]
  }
}
```

### 41. C3: who am I

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan (NRI, UAE)",
  "roles": [
    "customer"
  ]
}
```

### 42. C3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 6. Dealers D1, D2, D3 sign up and wait for review

Each dealer signs up, is logged in straight away, sees `pending_review`, has no plan yet, and logs out. D3's RERA number is deliberately implausible, so the admin will reject it.

### 43. D1: submit the dealer sign-up form

`POST /api/v1/auth/signup/dealer`: expected **200**, got **200** ✅ (25 ms)

Request:

```json
{
  "fullName": "Ravi Kumar",
  "email": "ravi@kumarrealty-demo.in",
  "mobile": "9876500201",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ],
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234"
}
```

Response:

```json
{
  "signupId": "QqODqGmARR3kNdRwfVkvpw",
  "channel": "sms",
  "sentTo": "+91 98*****201",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 44. D1: enter the code (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (8 ms)

Request:

```json
{
  "signupId": "QqODqGmARR3kNdRwfVkvpw",
  "code": "206310"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "8gAXA6fxIGlk…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 45. D1: who am I (pending review)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 4,
  "fullName": "Ravi Kumar",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "pending_review"
}
```

### 46. D1: my dealer profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.101068Z"
}
```

### 47. D1: my plan (none until approved)

`GET /api/v1/dealer/plan`: expected **404**, got **404** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You'll get the Free plan once your dealer profile is approved.",
  "instance": "/api/v1/dealer/plan",
  "status": 404,
  "title": "Not Found",
  "code": "no_plan"
}
```

### 48. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 49. D2: submit the dealer sign-up form

`POST /api/v1/auth/signup/dealer`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "fullName": "Meera Iyer",
  "email": "meera@iyerhomes-demo.in",
  "mobile": "9876500202",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ],
  "companyName": "Iyer Homes",
  "reraNumber": "A51900012345"
}
```

Response:

```json
{
  "signupId": "epiZV2HPxNDVcrfR3H9xfw",
  "channel": "sms",
  "sentTo": "+91 98*****202",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 50. D2: enter the code (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (6 ms)

Request:

```json
{
  "signupId": "epiZV2HPxNDVcrfR3H9xfw",
  "code": "328651"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "N5a-_98JEfUH…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 51. D2: who am I (pending review)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 5,
  "fullName": "Meera Iyer",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "pending_review"
}
```

### 52. D2: my dealer profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "companyName": "Iyer Homes",
  "reraNumber": "A51900012345",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.146302Z"
}
```

### 53. D2: my plan (none until approved)

`GET /api/v1/dealer/plan`: expected **404**, got **404** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You'll get the Free plan once your dealer profile is approved.",
  "instance": "/api/v1/dealer/plan",
  "status": 404,
  "title": "Not Found",
  "code": "no_plan"
}
```

### 54. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 55. D3: submit the dealer sign-up form

`POST /api/v1/auth/signup/dealer`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "fullName": "Sunil Shah",
  "email": "sunil.shah@propzen-demo.in",
  "mobile": "9876500203",
  "mobileCountryCode": "IN",
  "password": "Demo pass 2026",
  "acceptedPolicyIds": [
    1,
    2
  ],
  "companyName": null,
  "reraNumber": "BAD-RERA-00001"
}
```

Response:

```json
{
  "signupId": "IKmcp3pzJgWNwnl0i2uC7A",
  "channel": "sms",
  "sentTo": "+91 98*****203",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 56. D3: enter the code (account created, logged in)

`POST /api/v1/auth/signup/verify`: expected **200**, got **200** ✅ (7 ms)

Request:

```json
{
  "signupId": "IKmcp3pzJgWNwnl0i2uC7A",
  "code": "124038"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "-lO8p16fASQN…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 6,
    "fullName": "Sunil Shah",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 57. D3: who am I (pending review)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 6,
  "fullName": "Sunil Shah",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "pending_review"
}
```

### 58. D3: my dealer profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "reraNumber": "BAD-RERA-00001",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.187310Z"
}
```

### 59. D3: my plan (none until approved)

`GET /api/v1/dealer/plan`: expected **404**, got **404** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You'll get the Free plan once your dealer profile is approved.",
  "instance": "/api/v1/dealer/plan",
  "status": 404,
  "title": "Not Found",
  "code": "no_plan"
}
```

### 60. D3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 7. Admin logs in and reviews the dealers

Admin login is two steps: email and password (which only sends an SMS code), then the code. The customer list and all-dealers list endpoints were requested but don't exist yet; their calls are recorded to show that.

### 61. Admin: log in with a wrong password

`POST /api/v1/admin/auth/login`: expected **401**, got **401** ✅ (19 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in",
  "password": "wrong"
}
```

Response:

```json
{
  "detail": "Email or password is incorrect.",
  "instance": "/api/v1/admin/auth/login",
  "status": 401,
  "title": "Unauthorized",
  "code": "invalid_credentials"
}
```

### 62. Admin: log in step 1, email and password (SMS code sent, no tokens yet)

`POST /api/v1/admin/auth/login`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in",
  "password": "Admin demo pass 2026"
}
```

Response:

```json
{
  "loginId": "9qmbj3RDibmsdfYIpYh4wQ",
  "sentTo": "+91 98*****001",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 63. Admin: log in step 2, the SMS code

`POST /api/v1/admin/auth/login/verify`: expected **200**, got **200** ✅ (8 ms)

Request:

```json
{
  "loginId": "9qmbj3RDibmsdfYIpYh4wQ",
  "code": "573254"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "nnnFU_01P3k7…(masked)",
  "sessionEndsIn": 43200,
  "admin": {
    "adminId": 1,
    "name": "Demo Admin",
    "email": "admin@propzen-demo.in"
  }
}
```

### 64. Admin: who am I

`GET /api/v1/admin/me`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "adminId": 1,
  "name": "Demo Admin",
  "email": "admin@propzen-demo.in"
}
```

### 65. Admin: list customers (NOT BUILT YET)

`GET /api/v1/admin/customers`: expected **404**, got **404** ✅ (3 ms)

_No such endpoint yet; requested in this walkthrough._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "No static resource api/v1/admin/customers.",
  "instance": "/api/v1/admin/customers",
  "status": 404,
  "title": "Not Found"
}
```

### 66. Admin: list all dealers (NOT BUILT YET)

`GET /api/v1/admin/dealers`: expected **404**, got **404** ✅ (2 ms)

_Only the pending list exists yet; requested in this walkthrough._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "No static resource api/v1/admin/dealers.",
  "instance": "/api/v1/admin/dealers",
  "status": 404,
  "title": "Not Found"
}
```

### 67. Admin: pending dealer approvals, oldest first

`GET /api/v1/admin/dealers/pending`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
[
  {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "email": "ravi@kumarrealty-demo.in",
    "phone": "+919876500201",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "status": "pending_review",
    "submittedAt": "2026-10-29T17:48:38.101068Z"
  },
  {
    "dealerId": 5,
    "fullName": "Meera Iyer",
    "email": "meera@iyerhomes-demo.in",
    "phone": "+919876500202",
    "companyName": "Iyer Homes",
    "reraNumber": "A51900012345",
    "status": "pending_review",
    "submittedAt": "2026-10-29T17:48:38.146302Z"
  },
  {
    "dealerId": 6,
    "fullName": "Sunil Shah",
    "email": "sunil.shah@propzen-demo.in",
    "phone": "+919876500203",
    "reraNumber": "BAD-RERA-00001",
    "status": "pending_review",
    "submittedAt": "2026-10-29T17:48:38.187310Z"
  }
]
```

### 68. Admin: look at D3's application

`GET /api/v1/admin/dealers/6`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "dealerId": 6,
  "fullName": "Sunil Shah",
  "email": "sunil.shah@propzen-demo.in",
  "phone": "+919876500203",
  "reraNumber": "BAD-RERA-00001",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.187310Z"
}
```

### 69. Admin: reject without a reason

`POST /api/v1/admin/dealers/6/reject`: expected **400**, got **400** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "reason": " "
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/dealers/6/reject",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "reason": "Give the dealer a reason, so they know what to fix."
  }
}
```

### 70. Admin: reject D3 with a reason

`POST /api/v1/admin/dealers/6/reject`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "reason": "RERA number BAD-RERA-00001 not found on the state RERA website"
}
```

Response:

```json
{
  "dealerId": 6,
  "fullName": "Sunil Shah",
  "email": "sunil.shah@propzen-demo.in",
  "phone": "+919876500203",
  "reraNumber": "BAD-RERA-00001",
  "status": "rejected",
  "submittedAt": "2026-10-29T17:48:38.187310Z",
  "reviewedAt": "2026-10-29T17:48:38.280858Z",
  "reviewedBy": 1,
  "rejectionReason": "RERA number BAD-RERA-00001 not found on the state RERA website"
}
```

### 71. Admin: approve D1

`POST /api/v1/admin/dealers/4/approve`: expected **200**, got **200** ✅ (11 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "dealerId": 4,
  "fullName": "Ravi Kumar",
  "email": "ravi@kumarrealty-demo.in",
  "phone": "+919876500201",
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
  "status": "approved",
  "submittedAt": "2026-10-29T17:48:38.101068Z",
  "reviewedAt": "2026-10-29T17:48:38.288854Z",
  "reviewedBy": 1
}
```

### 72. Admin: approve D2

`POST /api/v1/admin/dealers/5/approve`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "dealerId": 5,
  "fullName": "Meera Iyer",
  "email": "meera@iyerhomes-demo.in",
  "phone": "+919876500202",
  "companyName": "Iyer Homes",
  "reraNumber": "A51900012345",
  "status": "approved",
  "submittedAt": "2026-10-29T17:48:38.146302Z",
  "reviewedAt": "2026-10-29T17:48:38.299520Z",
  "reviewedBy": 1
}
```

### 73. Admin: approving D3 now is refused (already decided)

`POST /api/v1/admin/dealers/6/approve`: expected **409**, got **409** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "This dealer isn't waiting for review (currently rejected).",
  "instance": "/api/v1/admin/dealers/6/approve",
  "status": 409,
  "title": "Conflict",
  "code": "dealer_not_pending"
}
```

### 74. Admin: pending list is now empty

`GET /api/v1/admin/dealers/pending`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
[]
```

### 75. Admin: log out

`POST /api/v1/admin/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 76. Admin: the admin token stops working

`GET /api/v1/admin/me`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```


## 8. Approved dealers D1 and D2 log in

Approved dealers have the Free plan (listing limit 10, never expires). Approved business details can't be changed by the dealer. Dealer tokens never work on admin endpoints.

### 77. D1: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (27 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "i1wD6ZNQvPGd…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 78. D1: who am I (approved)

`GET /api/v1/me`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 4,
  "fullName": "Ravi Kumar",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "approved"
}
```

### 79. D1: my plan (Free)

`GET /api/v1/dealer/plan`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "planCode": "free",
  "name": "Free",
  "listingLimit": 10,
  "startsAt": "2026-10-29T17:48:38.288854Z",
  "endsAt": null
}
```

### 80. D1: my dealer profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
  "status": "approved",
  "submittedAt": "2026-10-29T17:48:38.101068Z"
}
```

### 81. D1: try to change approved business details

`PUT /api/v1/dealer/profile`: expected **409**, got **409** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "companyName": "Kumar Realty Pvt Ltd",
  "reraNumber": "A51900099999"
}
```

Response:

```json
{
  "detail": "Your profile is approved. To change your business details, please contact Propzen support.",
  "instance": "/api/v1/dealer/profile",
  "status": 409,
  "title": "Conflict",
  "code": "approved_details_locked"
}
```

### 82. D1: try an admin endpoint with a dealer token

`GET /api/v1/admin/dealers/pending`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 83. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 84. D2: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (22 ms)

Request:

```json
{
  "identifier": "meera@iyerhomes-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "grAVsB4hGLbx…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 85. D2: who am I (approved)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 5,
  "fullName": "Meera Iyer",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "approved"
}
```

### 86. D2: my plan (Free)

`GET /api/v1/dealer/plan`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "planCode": "free",
  "name": "Free",
  "listingLimit": 10,
  "startsAt": "2026-10-29T17:48:38.299520Z",
  "endsAt": null
}
```

### 87. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 9. Rejected dealer D3 logs in

A rejected dealer can log in, sees the admin's reason, has no plan, and can fix their details, which puts them back in the review queue.

### 88. D3: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "identifier": "sunil.shah@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "ISwb8IF33wvl…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 6,
    "fullName": "Sunil Shah",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "rejected",
    "rejectionReason": "RERA number BAD-RERA-00001 not found on the state RERA website"
  }
}
```

### 89. D3: who am I (rejected, with the reason)

`GET /api/v1/me`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 6,
  "fullName": "Sunil Shah",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "rejected",
  "rejectionReason": "RERA number BAD-RERA-00001 not found on the state RERA website"
}
```

### 90. D3: my dealer profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "reraNumber": "BAD-RERA-00001",
  "status": "rejected",
  "submittedAt": "2026-10-29T17:48:38.187310Z",
  "rejectionReason": "RERA number BAD-RERA-00001 not found on the state RERA website"
}
```

### 91. D3: my plan (none)

`GET /api/v1/dealer/plan`: expected **404**, got **404** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You'll get the Free plan once your dealer profile is approved.",
  "instance": "/api/v1/dealer/plan",
  "status": 404,
  "title": "Not Found",
  "code": "no_plan"
}
```

### 92. D3: fix the RERA number and resubmit

`PUT /api/v1/dealer/profile`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "companyName": "Shah Properties",
  "reraNumber": "P52100045678"
}
```

Response:

```json
{
  "companyName": "Shah Properties",
  "reraNumber": "P52100045678",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.424124Z"
}
```

### 93. D3: who am I (back to pending review)

`GET /api/v1/me`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 6,
  "fullName": "Sunil Shah",
  "roles": [
    "dealer"
  ],
  "dealerStatus": "pending_review"
}
```

### 94. D3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 10. Admin dashboard lists (added after the first walkthrough)

The customer and dealer lists were built after calls 65 and 66 showed they didn't exist. Filters go in the request body; every filter is optional. Suspended and deleted accounts are hidden unless the status filter asks for them. Same local data as above: customers C1 to C3 (ids 1 to 3), dealers D1 to D3 (ids 4 to 6).

### 95. Admin: log in step 1, email and password

`POST /api/v1/admin/auth/login`: expected **200**, got **200** ✅ (121 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in",
  "password": "Admin demo pass 2026"
}
```

Response:

```json
{
  "loginId": "4DgAUXc4w6eUg35LWuCDVg",
  "sentTo": "+91 98*****001",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 96. Admin: log in step 2, the SMS code

`POST /api/v1/admin/auth/login/verify`: expected **200**, got **200** ✅ (58 ms)

Request:

```json
{
  "loginId": "4DgAUXc4w6eUg35LWuCDVg",
  "code": "223905"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "GOzhZNr7YYPs…(masked)",
  "sessionEndsIn": 43200,
  "admin": {
    "adminId": 1,
    "name": "Demo Admin",
    "email": "admin@propzen-demo.in"
  }
}
```

### 97. Customers: no filters (active only, newest first, page 0 of size 20)

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (61 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [
    {
      "customerId": 3,
      "fullName": "Fatima Khan (NRI, UAE)",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T17:48:38.063991Z"
    },
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    },
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 98. Customers: search by name

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (14 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "search": "rahul"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 99. Customers: search by phone, typed with a space

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (10 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "search": "98765 00101"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 100. Customers: residence not given yet

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (18 ms)

_Residence country isn't on the sign-up form, so all three customers are 'unknown' until profile editing exists._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residency": "unknown"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 3,
      "fullName": "Fatima Khan (NRI, UAE)",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T17:48:38.063991Z"
    },
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    },
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 101. Customers: NRIs (none yet: residence not recorded)

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residency": "nri"
}
```

Response:

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalItems": 0,
  "totalPages": 0
}
```

### 102. Customers: sorted by name, page 0 of size 2

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (9 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "sort": "name",
  "size": 2
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    },
    {
      "customerId": 3,
      "fullName": "Fatima Khan (NRI, UAE)",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T17:48:38.063991Z"
    }
  ],
  "page": 0,
  "size": 2,
  "totalItems": 3,
  "totalPages": 2
}
```

### 103. Customers: sorted by name, page 1 of size 2

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "sort": "name",
  "size": 2,
  "page": 1
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    }
  ],
  "page": 1,
  "size": 2,
  "totalItems": 3,
  "totalPages": 2
}
```

### 104. Customers: signed up today (India time)

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (9 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "signedUpFrom": "2026-10-29",
  "signedUpTo": "2026-10-29",
  "sort": "lastLogin"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 3,
      "fullName": "Fatima Khan (NRI, UAE)",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T17:48:38.063991Z"
    },
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    },
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 105. Customers: every status, including suspended and deleted

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "status": [
    "active",
    "suspended",
    "deleted"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 3,
      "fullName": "Fatima Khan (NRI, UAE)",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T17:48:38.063991Z"
    },
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    },
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T17:48:37.871731Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 106. Customers: bad filters are all reported together

`POST /api/v1/admin/customers/search`: expected **400**, got **400** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "status": [
    "banned"
  ],
  "size": 500,
  "residency": "abroad"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/customers/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "residency": "Residency must be resident, nri or unknown.",
    "size": "Size must be 1 to 100.",
    "status[0]": "Status must be active, suspended or deleted."
  }
}
```

### 107. Customers: end date before start date

`POST /api/v1/admin/customers/search`: expected **400**, got **400** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "signedUpFrom": "2026-10-10",
  "signedUpTo": "2026-10-01"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/customers/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "signedUpTo": "The end date must be on or after the start date."
  }
}
```

### 108. Customers: unknown residence country

`POST /api/v1/admin/customers/search`: expected **400**, got **400** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residenceCountry": "ZZ"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/customers/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "residenceCountry": "Unknown country code."
  }
}
```

### 109. Customer C3 (NRI by phone number)

`GET /api/v1/admin/customers/3`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "customerId": 3,
  "fullName": "Fatima Khan (NRI, UAE)",
  "email": "fatima.khan@propzen-demo.in",
  "phone": "+971501234567",
  "status": "active",
  "phoneVerified": false,
  "emailVerified": true,
  "signedUpAt": "2026-10-29T17:48:38.033552Z",
  "lastLoginAt": "2026-10-29T17:48:38.063991Z"
}
```

### 110. Customer view of a dealer's id

`GET /api/v1/admin/customers/4`: expected **404**, got **404** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "No customer with this id.",
  "instance": "/api/v1/admin/customers/4",
  "status": 404,
  "title": "Not Found",
  "code": "customer_not_found"
}
```

### 111. Dealers: no filters (every review status, active accounts, newest first)

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (22 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 6,
      "fullName": "Sunil Shah",
      "email": "sunil.shah@propzen-demo.in",
      "phone": "+919876500203",
      "status": "active",
      "companyName": "Shah Properties",
      "reraNumber": "P52100045678",
      "dealerStatus": "pending_review",
      "submittedAt": "2026-10-29T17:48:38.424124Z",
      "signedUpAt": "2026-10-29T17:48:38.187477Z",
      "lastLoginAt": "2026-10-29T17:48:38.412618Z"
    },
    {
      "dealerId": 5,
      "fullName": "Meera Iyer",
      "email": "meera@iyerhomes-demo.in",
      "phone": "+919876500202",
      "status": "active",
      "companyName": "Iyer Homes",
      "reraNumber": "A51900012345",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.146302Z",
      "reviewedAt": "2026-10-29T17:48:38.299520Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.146464Z",
      "lastLoginAt": "2026-10-29T17:48:38.382658Z"
    },
    {
      "dealerId": 4,
      "fullName": "Ravi Kumar",
      "email": "ravi@kumarrealty-demo.in",
      "phone": "+919876500201",
      "status": "active",
      "companyName": "Kumar Realty",
      "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.101068Z",
      "reviewedAt": "2026-10-29T17:48:38.288854Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.101218Z",
      "lastLoginAt": "2026-10-29T17:48:38.339185Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 112. Dealers: approved only (with their plan)

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerStatus": [
    "approved"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 5,
      "fullName": "Meera Iyer",
      "email": "meera@iyerhomes-demo.in",
      "phone": "+919876500202",
      "status": "active",
      "companyName": "Iyer Homes",
      "reraNumber": "A51900012345",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.146302Z",
      "reviewedAt": "2026-10-29T17:48:38.299520Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.146464Z",
      "lastLoginAt": "2026-10-29T17:48:38.382658Z"
    },
    {
      "dealerId": 4,
      "fullName": "Ravi Kumar",
      "email": "ravi@kumarrealty-demo.in",
      "phone": "+919876500201",
      "status": "active",
      "companyName": "Kumar Realty",
      "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.101068Z",
      "reviewedAt": "2026-10-29T17:48:38.288854Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.101218Z",
      "lastLoginAt": "2026-10-29T17:48:38.339185Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 113. Dealers: waiting for review (D3 resubmitted)

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerStatus": [
    "pending_review"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 6,
      "fullName": "Sunil Shah",
      "email": "sunil.shah@propzen-demo.in",
      "phone": "+919876500203",
      "status": "active",
      "companyName": "Shah Properties",
      "reraNumber": "P52100045678",
      "dealerStatus": "pending_review",
      "submittedAt": "2026-10-29T17:48:38.424124Z",
      "signedUpAt": "2026-10-29T17:48:38.187477Z",
      "lastLoginAt": "2026-10-29T17:48:38.412618Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 114. Dealers: search by name or company

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "search": "kumar"
}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 4,
      "fullName": "Ravi Kumar",
      "email": "ravi@kumarrealty-demo.in",
      "phone": "+919876500201",
      "status": "active",
      "companyName": "Kumar Realty",
      "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.101068Z",
      "reviewedAt": "2026-10-29T17:48:38.288854Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.101218Z",
      "lastLoginAt": "2026-10-29T17:48:38.339185Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 115. Dealers: search by part of the RERA number

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "search": "a519"
}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 5,
      "fullName": "Meera Iyer",
      "email": "meera@iyerhomes-demo.in",
      "phone": "+919876500202",
      "status": "active",
      "companyName": "Iyer Homes",
      "reraNumber": "A51900012345",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.146302Z",
      "reviewedAt": "2026-10-29T17:48:38.299520Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.146464Z",
      "lastLoginAt": "2026-10-29T17:48:38.382658Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 116. Dealers: oldest submission first

`POST /api/v1/admin/dealers/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "sort": "submitted"
}
```

Response:

```json
{
  "items": [
    {
      "dealerId": 4,
      "fullName": "Ravi Kumar",
      "email": "ravi@kumarrealty-demo.in",
      "phone": "+919876500201",
      "status": "active",
      "companyName": "Kumar Realty",
      "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.101068Z",
      "reviewedAt": "2026-10-29T17:48:38.288854Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.101218Z",
      "lastLoginAt": "2026-10-29T17:48:38.339185Z"
    },
    {
      "dealerId": 5,
      "fullName": "Meera Iyer",
      "email": "meera@iyerhomes-demo.in",
      "phone": "+919876500202",
      "status": "active",
      "companyName": "Iyer Homes",
      "reraNumber": "A51900012345",
      "dealerStatus": "approved",
      "submittedAt": "2026-10-29T17:48:38.146302Z",
      "reviewedAt": "2026-10-29T17:48:38.299520Z",
      "reviewedBy": 1,
      "plan": {
        "code": "free",
        "name": "Free"
      },
      "signedUpAt": "2026-10-29T17:48:38.146464Z",
      "lastLoginAt": "2026-10-29T17:48:38.382658Z"
    },
    {
      "dealerId": 6,
      "fullName": "Sunil Shah",
      "email": "sunil.shah@propzen-demo.in",
      "phone": "+919876500203",
      "status": "active",
      "companyName": "Shah Properties",
      "reraNumber": "P52100045678",
      "dealerStatus": "pending_review",
      "submittedAt": "2026-10-29T17:48:38.424124Z",
      "signedUpAt": "2026-10-29T17:48:38.187477Z",
      "lastLoginAt": "2026-10-29T17:48:38.412618Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 117. Dealers: bad filters

`POST /api/v1/admin/dealers/search`: expected **400**, got **400** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerStatus": [
    "waiting"
  ],
  "sort": "best"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/dealers/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "sort": "Sort must be newest, oldest, name or submitted.",
    "dealerStatus[0]": "Dealer status must be pending_review, approved or rejected."
  }
}
```

### 118. C1: log in (to show customers can't use admin lists)

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (32 ms)

Request:

```json
{
  "identifier": "asha.rao@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "h0V-jyeRArKz…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 119. C1: customer token on the admin customer list

`POST /api/v1/admin/customers/search`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 120. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 121. Admin: log out

`POST /api/v1/admin/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 11. Customer and dealer profiles (added after the dashboard lists)

Each role reads its profile with GET and saves the editable fields with PUT (the whole form). Customers edit their name, residence country and budget; dealers their name, company and RERA number until approved, after which the whole dealer profile is locked. Email and phone can never be changed.

### 122. C3 (NRI): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (142 ms)

Request:

```json
{
  "identifier": "fatima.khan@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "s3m4y-VrhHmu…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 3,
    "fullName": "Fatima Khan (NRI, UAE)",
    "roles": [
      "customer"
    ]
  }
}
```

### 123. C3: my profile (no residence or budget yet)

`GET /api/v1/customer/profile`: expected **200**, got **200** ✅ (14 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan (NRI, UAE)",
  "email": "fatima.khan@propzen-demo.in",
  "emailVerified": true,
  "phone": "+971501234567",
  "phoneVerified": false,
  "signedUpAt": "2026-10-29T17:48:38.033552Z",
  "lastLoginAt": "2026-10-29T18:17:03.413Z"
}
```

### 124. C3: save name, residence (UAE) and budget

`PUT /api/v1/customer/profile`: expected **200**, got **200** ✅ (19 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Fatima Khan",
  "residenceCountry": "AE",
  "budgetMin": 7500000,
  "budgetMax": 12000000
}
```

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan",
  "email": "fatima.khan@propzen-demo.in",
  "emailVerified": true,
  "phone": "+971501234567",
  "phoneVerified": false,
  "residenceCountry": {
    "isoCode": "AE",
    "name": "United Arab Emirates"
  },
  "nri": true,
  "budgetMin": 7500000,
  "budgetMax": 12000000,
  "signedUpAt": "2026-10-29T17:48:38.033552Z",
  "lastLoginAt": "2026-10-29T18:17:03.413Z"
}
```

### 125. C3: my profile now shows the UAE and NRI

`GET /api/v1/customer/profile`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan",
  "email": "fatima.khan@propzen-demo.in",
  "emailVerified": true,
  "phone": "+971501234567",
  "phoneVerified": false,
  "residenceCountry": {
    "isoCode": "AE",
    "name": "United Arab Emirates"
  },
  "nri": true,
  "budgetMin": 7500000,
  "budgetMax": 12000000,
  "signedUpAt": "2026-10-29T17:48:38.033552Z",
  "lastLoginAt": "2026-10-29T18:17:03.413Z"
}
```

### 126. C3: a maximum below the minimum

`PUT /api/v1/customer/profile`: expected **400**, got **400** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Fatima Khan",
  "residenceCountry": "AE",
  "budgetMin": 9000000,
  "budgetMax": 100
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/customer/profile",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "budgetMax": "The maximum budget must be at least the minimum."
  }
}
```

### 127. C3: an unknown country

`PUT /api/v1/customer/profile`: expected **400**, got **400** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Fatima Khan",
  "residenceCountry": "ZZ"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/customer/profile",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "residenceCountry": "Choose a country from the list."
  }
}
```

### 128. C3: email and phone in the form are ignored

`PUT /api/v1/customer/profile`: expected **200**, got **200** ✅ (5 ms)

_Email and phone can never be changed; extra fields are simply not read._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Fatima Khan",
  "residenceCountry": "AE",
  "budgetMin": 7500000,
  "budgetMax": 12000000,
  "email": "someone.else@example.com",
  "phone": "+919999999999"
}
```

Response:

```json
{
  "accountId": 3,
  "fullName": "Fatima Khan",
  "email": "fatima.khan@propzen-demo.in",
  "emailVerified": true,
  "phone": "+971501234567",
  "phoneVerified": false,
  "residenceCountry": {
    "isoCode": "AE",
    "name": "United Arab Emirates"
  },
  "nri": true,
  "budgetMin": 7500000,
  "budgetMax": 12000000,
  "signedUpAt": "2026-10-29T17:48:38.033552Z",
  "lastLoginAt": "2026-10-29T18:17:03.413Z"
}
```

### 129. C3: a customer can't open the dealer profile

`GET /api/v1/dealer/profile`: expected **403**, got **403** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You don't have access to this.",
  "status": 403,
  "title": "Forbidden",
  "code": "forbidden"
}
```

### 130. C3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 131. C1: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "identifier": "asha.rao@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "BoyV4BMxoAc6…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 132. C1: record residence India and a budget

`PUT /api/v1/customer/profile`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Asha Rao",
  "residenceCountry": "IN",
  "budgetMin": 4000000,
  "budgetMax": 6000000
}
```

Response:

```json
{
  "accountId": 1,
  "fullName": "Asha Rao",
  "email": "asha.rao@propzen-demo.in",
  "emailVerified": false,
  "phone": "+919876500101",
  "phoneVerified": true,
  "residenceCountry": {
    "isoCode": "IN",
    "name": "India"
  },
  "nri": false,
  "budgetMin": 4000000,
  "budgetMax": 6000000,
  "signedUpAt": "2026-10-29T17:48:37.714343Z",
  "lastLoginAt": "2026-10-29T18:17:03.542018Z"
}
```

### 133. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 134. Admin: log in step 1

`POST /api/v1/admin/auth/login`: expected **200**, got **200** ✅ (43 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in",
  "password": "Admin demo pass 2026"
}
```

Response:

```json
{
  "loginId": "rffHIzv-BvtuY4wwBPtRGA",
  "sentTo": "+91 98*****001",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 135. Admin: log in step 2, the SMS code

`POST /api/v1/admin/auth/login/verify`: expected **200**, got **200** ✅ (10 ms)

Request:

```json
{
  "loginId": "rffHIzv-BvtuY4wwBPtRGA",
  "code": "361993"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "MZkOEH-8Kq2k…(masked)",
  "sessionEndsIn": 43200,
  "admin": {
    "adminId": 1,
    "name": "Demo Admin",
    "email": "admin@propzen-demo.in"
  }
}
```

### 136. Admin: NRI customers now finds C3

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (41 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residency": "nri"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 3,
      "fullName": "Fatima Khan",
      "email": "fatima.khan@propzen-demo.in",
      "phone": "+971501234567",
      "status": "active",
      "phoneVerified": false,
      "emailVerified": true,
      "residenceCountry": {
        "isoCode": "AE",
        "name": "United Arab Emirates"
      },
      "nri": true,
      "signedUpAt": "2026-10-29T17:48:38.033552Z",
      "lastLoginAt": "2026-10-29T18:17:03.413Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 137. Admin: Indian residents finds C1

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (12 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residency": "resident"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 1,
      "fullName": "Asha Rao",
      "email": "asha.rao@propzen-demo.in",
      "phone": "+919876500101",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "residenceCountry": {
        "isoCode": "IN",
        "name": "India"
      },
      "nri": false,
      "signedUpAt": "2026-10-29T17:48:37.714343Z",
      "lastLoginAt": "2026-10-29T18:17:03.542018Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 138. Admin: residence not given yet finds C2

`POST /api/v1/admin/customers/search`: expected **200**, got **200** ✅ (10 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "residency": "unknown"
}
```

Response:

```json
{
  "items": [
    {
      "customerId": 2,
      "fullName": "Rahul Verma",
      "email": "rahul.verma@propzen-demo.in",
      "phone": "+919876500102",
      "status": "active",
      "phoneVerified": true,
      "emailVerified": false,
      "signedUpAt": "2026-10-29T17:48:37.906718Z",
      "lastLoginAt": "2026-10-29T17:48:37.961096Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1,
  "totalPages": 1
}
```

### 139. Admin: log out

`POST /api/v1/admin/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 140. D3 (pending review): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (24 ms)

Request:

```json
{
  "identifier": "sunil.shah@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "xiXqS06We6xn…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 6,
    "fullName": "Sunil Shah",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 141. D3: my profile (personal and business details, review status)

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 6,
  "fullName": "Sunil Shah",
  "email": "sunil.shah@propzen-demo.in",
  "emailVerified": false,
  "phone": "+919876500203",
  "phoneVerified": true,
  "companyName": "Shah Properties",
  "reraNumber": "P52100045678",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.424124Z",
  "signedUpAt": "2026-10-29T17:48:38.187477Z",
  "lastLoginAt": "2026-10-29T18:17:03.697408Z"
}
```

### 142. D3: save name and company (stays in the queue at the same place)

`PUT /api/v1/dealer/profile`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Sunil  Shah",
  "companyName": "Shah Properties LLP",
  "reraNumber": "P52100045678"
}
```

Response:

```json
{
  "accountId": 6,
  "fullName": "Sunil Shah",
  "email": "sunil.shah@propzen-demo.in",
  "emailVerified": false,
  "phone": "+919876500203",
  "phoneVerified": true,
  "companyName": "Shah Properties LLP",
  "reraNumber": "P52100045678",
  "status": "pending_review",
  "submittedAt": "2026-10-29T17:48:38.424124Z",
  "signedUpAt": "2026-10-29T17:48:38.187477Z",
  "lastLoginAt": "2026-10-29T18:17:03.697408Z"
}
```

### 143. D3: a dealer can't open the customer profile

`GET /api/v1/customer/profile`: expected **403**, got **403** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "You don't have access to this.",
  "status": 403,
  "title": "Forbidden",
  "code": "forbidden"
}
```

### 144. D3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 145. D1 (approved): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "sXr3yMbyXNc0…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 146. D1: my profile

`GET /api/v1/dealer/profile`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 4,
  "fullName": "Ravi Kumar",
  "email": "ravi@kumarrealty-demo.in",
  "emailVerified": false,
  "phone": "+919876500201",
  "phoneVerified": true,
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
  "status": "approved",
  "submittedAt": "2026-10-29T17:48:38.101068Z",
  "reviewedAt": "2026-10-29T17:48:38.288854Z",
  "signedUpAt": "2026-10-29T17:48:38.101218Z",
  "lastLoginAt": "2026-10-29T18:17:03.735354Z"
}
```

### 147. D1: try to change the name (approved profile is locked)

`PUT /api/v1/dealer/profile`: expected **409**, got **409** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Ravi Kumar Sharma",
  "companyName": "Kumar Realty",
  "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234"
}
```

Response:

```json
{
  "detail": "Your profile is approved and can no longer be edited. To change it, please contact Propzen support.",
  "instance": "/api/v1/dealer/profile",
  "status": 409,
  "title": "Conflict",
  "code": "approved_profile_locked"
}
```

### 148. D1: my plan (separate endpoint)

`GET /api/v1/dealer/plan`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "planCode": "free",
  "name": "Free",
  "listingLimit": 10,
  "startsAt": "2026-10-29T17:48:38.288854Z",
  "endsAt": null
}
```

### 149. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 12. Places: cities and locality suggestions (added with the property module, part 1)

All 36 states and union territories, the Delhi NCR launch cities, and a draft list of 317 localities (corridors and named areas, no sectors). Suggestions tolerate typos and other spellings, and stay within the chosen city. Customers can now choose a preferred city.

### 150. Cities (public)

`GET /api/v1/cities`: expected **200**, got **200** ✅ (57 ms)

Response:

```json
[
  {
    "id": 7,
    "code": "DEL",
    "name": "Delhi",
    "stateCode": "DL",
    "stateName": "Delhi"
  },
  {
    "id": 1,
    "code": "FBD",
    "name": "Faridabad",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 4,
    "code": "GZB",
    "name": "Ghaziabad",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 5,
    "code": "GNO",
    "name": "Greater Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 2,
    "code": "GGN",
    "name": "Gurugram",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 3,
    "code": "MRT",
    "name": "Meerut",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 6,
    "code": "NOI",
    "name": "Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  }
]
```

### 151. Gurugram: typing 'sohna'

`GET /api/v1/localities/suggest?cityId=2&q=sohna`: expected **200**, got **200** ✅ (23 ms)

Response:

```json
[
  {
    "id": 165,
    "name": "Sohna"
  },
  {
    "id": 157,
    "name": "Sohna Road"
  }
]
```

### 152. Gurugram: a typo, 'sohana road'

`GET /api/v1/localities/suggest?cityId=2&q=sohana%20road`: expected **200**, got **200** ✅ (5 ms)

Response:

```json
[
  {
    "id": 157,
    "name": "Sohna Road"
  }
]
```

### 153. Gurugram: 'golf course'

`GET /api/v1/localities/suggest?cityId=2&q=golf%20course`: expected **200**, got **200** ✅ (4 ms)

Response:

```json
[
  {
    "id": 155,
    "name": "Golf Course Road"
  },
  {
    "id": 156,
    "name": "Golf Course Extension Road"
  }
]
```

### 154. Greater Noida: another spelling, 'noida extension'

`GET /api/v1/localities/suggest?cityId=5&q=noida%20extension`: expected **200**, got **200** ✅ (3 ms)

Response:

```json
[
  {
    "id": 197,
    "name": "Greater Noida West"
  }
]
```

### 155. Delhi: an abbreviation, 'gk 2'

`GET /api/v1/localities/suggest?cityId=7&q=gk%202`: expected **200**, got **200** ✅ (5 ms)

Response:

```json
[
  {
    "id": 74,
    "name": "Greater Kailash 2"
  },
  {
    "id": 73,
    "name": "Greater Kailash 1"
  }
]
```

### 156. Ghaziabad: a misspelling, 'indrapuram'

`GET /api/v1/localities/suggest?cityId=4&q=indrapuram`: expected **200**, got **200** ✅ (3 ms)

Response:

```json
[
  {
    "id": 235,
    "name": "Indirapuram"
  }
]
```

### 157. Meerut: 'pallav'

`GET /api/v1/localities/suggest?cityId=3&q=pallav`: expected **200**, got **200** ✅ (2 ms)

Response:

```json
[
  {
    "id": 296,
    "name": "Pallavpuram"
  }
]
```

### 158. Gurugram: a Ghaziabad locality isn't suggested

`GET /api/v1/localities/suggest?cityId=2&q=indirapuram`: expected **200**, got **200** ✅ (3 ms)

Response:

```json
[]
```

### 159. Unknown city

`GET /api/v1/localities/suggest?cityId=999999&q=sohna`: expected **400**, got **400** ✅ (4 ms)

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/localities/suggest",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "cityId": "Choose a city from the list."
  }
}
```

### 160. Too little text

`GET /api/v1/localities/suggest?cityId=2&q=s`: expected **400**, got **400** ✅ (2 ms)

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/localities/suggest",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "q": "Type 2 to 50 characters."
  }
}
```

### 161. C2: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (101 ms)

Request:

```json
{
  "identifier": "rahul.verma@propzen-demo.in",
  "password": "Rahul new pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "A1DoR-bsOS3F…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 2,
    "fullName": "Rahul Verma",
    "roles": [
      "customer"
    ]
  }
}
```

### 162. C2: choose Gurugram as preferred city

`PUT /api/v1/customer/profile`: expected **200**, got **200** ✅ (23 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Rahul Verma",
  "residenceCountry": "IN",
  "preferredCityId": 2,
  "budgetMin": 30000,
  "budgetMax": 45000
}
```

Response:

```json
{
  "accountId": 2,
  "fullName": "Rahul Verma",
  "email": "rahul.verma@propzen-demo.in",
  "emailVerified": false,
  "phone": "+919876500102",
  "phoneVerified": true,
  "residenceCountry": {
    "isoCode": "IN",
    "name": "India"
  },
  "nri": false,
  "preferredCity": {
    "id": 2,
    "name": "Gurugram"
  },
  "budgetMin": 30000,
  "budgetMax": 45000,
  "signedUpAt": "2026-10-29T17:48:37.906718Z",
  "lastLoginAt": "2026-10-29T18:41:36.137634Z"
}
```

### 163. C2: a city that isn't offered

`PUT /api/v1/customer/profile`: expected **400**, got **400** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "fullName": "Rahul Verma",
  "preferredCityId": 999999
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/customer/profile",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "preferredCityId": "Choose a city from the list."
  }
}
```

### 164. C2: my profile

`GET /api/v1/customer/profile`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "accountId": 2,
  "fullName": "Rahul Verma",
  "email": "rahul.verma@propzen-demo.in",
  "emailVerified": false,
  "phone": "+919876500102",
  "phoneVerified": true,
  "residenceCountry": {
    "isoCode": "IN",
    "name": "India"
  },
  "nri": false,
  "preferredCity": {
    "id": 2,
    "name": "Gurugram"
  },
  "budgetMin": 30000,
  "budgetMax": 45000,
  "signedUpAt": "2026-10-29T17:48:37.906718Z",
  "lastLoginAt": "2026-10-29T18:41:36.137634Z"
}
```

### 165. C2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 13. Dealer listings (property module, part 2)

Approved dealers post listings with no drafts; each listing waits for review and uses one of the 10 slots on the Free plan. Type-specific details are checked per property type. Photos (P3) and going live (P4) come later. D1 and D2 are approved; D3 is waiting for review again; C1 is a customer.

### 166. Cities

`GET /api/v1/cities`: expected **200**, got **200** ✅ (57 ms)

Response:

```json
[
  {
    "id": 7,
    "code": "DEL",
    "name": "Delhi",
    "stateCode": "DL",
    "stateName": "Delhi"
  },
  {
    "id": 1,
    "code": "FBD",
    "name": "Faridabad",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 4,
    "code": "GZB",
    "name": "Ghaziabad",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 5,
    "code": "GNO",
    "name": "Greater Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 2,
    "code": "GGN",
    "name": "Gurugram",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 3,
    "code": "MRT",
    "name": "Meerut",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 6,
    "code": "NOI",
    "name": "Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  }
]
```

### 167. Gurugram localities matching 'golf course'

`GET /api/v1/localities/suggest?cityId=2&q=golf%20course`: expected **200**, got **200** ✅ (24 ms)

Response:

```json
[
  {
    "id": 155,
    "name": "Golf Course Road"
  },
  {
    "id": 156,
    "name": "Golf Course Extension Road"
  }
]
```

### 168. Gurugram localities matching 'sohna road'

`GET /api/v1/localities/suggest?cityId=2&q=sohna%20road`: expected **200**, got **200** ✅ (5 ms)

Response:

```json
[
  {
    "id": 157,
    "name": "Sohna Road"
  }
]
```

### 169. Gurugram localities matching 'dlf phase 4'

`GET /api/v1/localities/suggest?cityId=2&q=dlf%20phase%204`: expected **200**, got **200** ✅ (4 ms)

Response:

```json
[
  {
    "id": 127,
    "name": "DLF Phase 4"
  },
  {
    "id": 124,
    "name": "DLF Phase 1"
  },
  {
    "id": 125,
    "name": "DLF Phase 2"
  },
  {
    "id": 126,
    "name": "DLF Phase 3"
  },
  {
    "id": 128,
    "name": "DLF Phase 5"
  }
]
```

### 170. D1 (approved): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (100 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "LKl7ISmGkYPn…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 171. D1: slots before posting

`GET /api/v1/dealer/listings/usage`: expected **200**, got **200** ✅ (20 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "inUse": 0,
  "limit": 10
}
```

### 172. D1: post a 3 BHK apartment for rent

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (28 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "rent",
  "propertyType": "apartment",
  "title": "Semi-furnished 3 BHK near Golf Course Road",
  "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
  "localityId": 155,
  "addressLine": "Tower B, DLF Park Place",
  "price": 75000,
  "areaSqft": 1850,
  "latitude": 28.4421,
  "longitude": 77.1003,
  "details": {
    "bhk": 3,
    "bathrooms": 3,
    "furnishing": "semi",
    "floor": 7,
    "totalFloors": 18,
    "parkingSpots": 1,
    "ageYears": 4,
    "facing": "east",
    "securityDeposit": 150000,
    "maintenancePerMonth": 6000,
    "availableFrom": "2026-12-01"
  }
}
```

Response:

```json
{
  "id": 1,
  "status": "pending_review",
  "purpose": "rent",
  "propertyType": "apartment",
  "title": "Semi-furnished 3 BHK near Golf Course Road",
  "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": "Tower B, DLF Park Place",
  "price": 75000,
  "areaSqft": 1850,
  "latitude": 28.4421,
  "longitude": 77.1003,
  "details": {
    "bhk": 3,
    "bathrooms": 3,
    "furnishing": "semi",
    "floor": 7,
    "totalFloors": 18,
    "parkingSpots": 1,
    "ageYears": 4,
    "facing": "east",
    "securityDeposit": 150000,
    "maintenancePerMonth": 6000,
    "availableFrom": "2026-12-01"
  },
  "submittedAt": "2026-10-30T02:42:02.873162Z",
  "updatedAt": "2026-10-30T02:42:02.873459Z"
}
```

### 173. D1: post a builder floor for sale

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (10 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "builder_floor",
  "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
  "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
  "localityId": 127,
  "price": 32500000,
  "areaSqft": 2400,
  "latitude": 28.4652,
  "longitude": 77.0866,
  "details": {
    "bhk": 4,
    "bathrooms": 4,
    "furnishing": "fully",
    "floor": 2,
    "totalFloors": 4,
    "parkingSpots": 2
  }
}
```

Response:

```json
{
  "id": 2,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "builder_floor",
  "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
  "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
  "locality": {
    "id": 127,
    "name": "DLF Phase 4"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 32500000,
  "areaSqft": 2400,
  "latitude": 28.4652,
  "longitude": 77.0866,
  "details": {
    "bhk": 4,
    "bathrooms": 4,
    "furnishing": "fully",
    "floor": 2,
    "totalFloors": 4,
    "parkingSpots": 2
  },
  "submittedAt": "2026-10-30T02:42:02.887112Z",
  "updatedAt": "2026-10-30T02:42:02.887195Z"
}
```

### 174. D1: post a plot for sale

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "plot",
  "title": "Corner plot on Sohna Road, 300 sq yd",
  "description": "East facing corner plot in a gated society, close to the main road and schools.",
  "localityId": 157,
  "price": 12500000,
  "areaSqft": 2700,
  "latitude": 28.39,
  "longitude": 77.05,
  "details": {
    "plotLengthFt": 60,
    "plotWidthFt": 45,
    "cornerPlot": true
  }
}
```

Response:

```json
{
  "id": 3,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "plot",
  "title": "Corner plot on Sohna Road, 300 sq yd",
  "description": "East facing corner plot in a gated society, close to the main road and schools.",
  "locality": {
    "id": 157,
    "name": "Sohna Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 12500000,
  "areaSqft": 2700,
  "latitude": 28.39,
  "longitude": 77.05,
  "details": {
    "plotLengthFt": 60,
    "plotWidthFt": 45,
    "cornerPlot": true
  },
  "submittedAt": "2026-10-30T02:42:02.896608Z",
  "updatedAt": "2026-10-30T02:42:02.896685Z"
}
```

### 175. D1: a form with several mistakes (all reported together)

`POST /api/v1/dealer/listings`: expected **400**, got **400** ✅ (8 ms)

_Latitude and longitude are swapped, BHK is missing, the furnishing value is unknown, the floor is above the total, and a deposit isn't a sale field._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK flat for sale here",
  "description": "Spacious flat with good ventilation and a clubhouse in the society.",
  "localityId": 155,
  "price": 8500000,
  "areaSqft": 1650,
  "latitude": 77.1003,
  "longitude": 28.4421,
  "details": {
    "bathrooms": 2,
    "furnishing": "luxury",
    "floor": 20,
    "totalFloors": 12,
    "securityDeposit": 100000
  }
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/dealer/listings",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "details.floor": "The floor can't be above the total number of floors.",
    "latitude": "The map pin must be in India. Check latitude and longitude aren't swapped.",
    "details.securityDeposit": "Not a field for this type of property.",
    "details.bhk": "This is required for this type of property.",
    "details.furnishing": "Must be one of: fully, semi, unfurnished."
  }
}
```

### 176. D1: my listings

`POST /api/v1/dealer/listings/search`: expected **200**, got **200** ✅ (17 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [
    {
      "id": 3,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "Corner plot on Sohna Road, 300 sq yd",
      "description": "East facing corner plot in a gated society, close to the main road and schools.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 12500000,
      "areaSqft": 2700,
      "latitude": 28.39,
      "longitude": 77.05,
      "details": {
        "cornerPlot": true,
        "plotWidthFt": 45,
        "plotLengthFt": 60
      },
      "submittedAt": "2026-10-30T02:42:02.896608Z",
      "updatedAt": "2026-10-30T02:42:02.896685Z"
    },
    {
      "id": 2,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "builder_floor",
      "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
      "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
      "locality": {
        "id": 127,
        "name": "DLF Phase 4"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 32500000,
      "areaSqft": 2400,
      "latitude": 28.4652,
      "longitude": 77.0866,
      "details": {
        "bhk": 4,
        "floor": 2,
        "bathrooms": 4,
        "furnishing": "fully",
        "totalFloors": 4,
        "parkingSpots": 2
      },
      "submittedAt": "2026-10-30T02:42:02.887112Z",
      "updatedAt": "2026-10-30T02:42:02.887195Z"
    },
    {
      "id": 1,
      "status": "pending_review",
      "purpose": "rent",
      "propertyType": "apartment",
      "title": "Semi-furnished 3 BHK near Golf Course Road",
      "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": "Tower B, DLF Park Place",
      "price": 75000,
      "areaSqft": 1850,
      "latitude": 28.4421,
      "longitude": 77.1003,
      "details": {
        "bhk": 3,
        "floor": 7,
        "facing": "east",
        "ageYears": 4,
        "bathrooms": 3,
        "furnishing": "semi",
        "totalFloors": 18,
        "parkingSpots": 1,
        "availableFrom": "2026-12-01",
        "securityDeposit": 150000,
        "maintenancePerMonth": 6000
      },
      "submittedAt": "2026-10-30T02:42:02.873162Z",
      "updatedAt": "2026-10-30T02:42:02.873459Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 177. D1: my listings for sale, most expensive first

`POST /api/v1/dealer/listings/search`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "sort": "priceHigh"
}
```

Response:

```json
{
  "items": [
    {
      "id": 2,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "builder_floor",
      "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
      "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
      "locality": {
        "id": 127,
        "name": "DLF Phase 4"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 32500000,
      "areaSqft": 2400,
      "latitude": 28.4652,
      "longitude": 77.0866,
      "details": {
        "bhk": 4,
        "floor": 2,
        "bathrooms": 4,
        "furnishing": "fully",
        "totalFloors": 4,
        "parkingSpots": 2
      },
      "submittedAt": "2026-10-30T02:42:02.887112Z",
      "updatedAt": "2026-10-30T02:42:02.887195Z"
    },
    {
      "id": 3,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "Corner plot on Sohna Road, 300 sq yd",
      "description": "East facing corner plot in a gated society, close to the main road and schools.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 12500000,
      "areaSqft": 2700,
      "latitude": 28.39,
      "longitude": 77.05,
      "details": {
        "cornerPlot": true,
        "plotWidthFt": 45,
        "plotLengthFt": 60
      },
      "submittedAt": "2026-10-30T02:42:02.896608Z",
      "updatedAt": "2026-10-30T02:42:02.896685Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 178. D1: one listing

`GET /api/v1/dealer/listings/1`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 1,
  "status": "pending_review",
  "purpose": "rent",
  "propertyType": "apartment",
  "title": "Semi-furnished 3 BHK near Golf Course Road",
  "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": "Tower B, DLF Park Place",
  "price": 75000,
  "areaSqft": 1850,
  "latitude": 28.4421,
  "longitude": 77.1003,
  "details": {
    "bhk": 3,
    "floor": 7,
    "facing": "east",
    "ageYears": 4,
    "bathrooms": 3,
    "furnishing": "semi",
    "totalFloors": 18,
    "parkingSpots": 1,
    "availableFrom": "2026-12-01",
    "securityDeposit": 150000,
    "maintenancePerMonth": 6000
  },
  "submittedAt": "2026-10-30T02:42:02.873162Z",
  "updatedAt": "2026-10-30T02:42:02.873459Z"
}
```

### 179. D1: edit the rental while it waits for review (rent lowered)

`PUT /api/v1/dealer/listings/1`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "rent",
  "propertyType": "apartment",
  "title": "Semi-furnished 3 BHK near Golf Course Road",
  "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
  "localityId": 155,
  "addressLine": "Tower B, DLF Park Place",
  "price": 72000,
  "areaSqft": 1850,
  "latitude": 28.4421,
  "longitude": 77.1003,
  "details": {
    "bhk": 3,
    "bathrooms": 3,
    "furnishing": "semi",
    "floor": 7,
    "totalFloors": 18,
    "parkingSpots": 1,
    "ageYears": 4,
    "facing": "east",
    "securityDeposit": 144000,
    "maintenancePerMonth": 6000,
    "availableFrom": "2026-12-01"
  }
}
```

Response:

```json
{
  "id": 1,
  "status": "pending_review",
  "purpose": "rent",
  "propertyType": "apartment",
  "title": "Semi-furnished 3 BHK near Golf Course Road",
  "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": "Tower B, DLF Park Place",
  "price": 72000,
  "areaSqft": 1850,
  "latitude": 28.4421,
  "longitude": 77.1003,
  "details": {
    "bhk": 3,
    "bathrooms": 3,
    "furnishing": "semi",
    "floor": 7,
    "totalFloors": 18,
    "parkingSpots": 1,
    "ageYears": 4,
    "facing": "east",
    "securityDeposit": 144000,
    "maintenancePerMonth": 6000,
    "availableFrom": "2026-12-01"
  },
  "submittedAt": "2026-10-30T02:42:02.873162Z",
  "updatedAt": "2026-10-30T02:42:02.943715Z"
}
```

### 180. D1: slots after posting three

`GET /api/v1/dealer/listings/usage`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "inUse": 3,
  "limit": 10
}
```

### 181. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 182. D2 (approved): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (24 ms)

Request:

```json
{
  "identifier": "meera@iyerhomes-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "YfBwME7zkQlV…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 183. D2: post an office for rent

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "rent",
  "propertyType": "commercial_office",
  "title": "Furnished office, 40 seats, Golf Course Road",
  "description": "Plug-and-play office with 40 workstations, two cabins, a meeting room and a pantry.",
  "localityId": 155,
  "price": 260000,
  "areaSqft": 3200,
  "latitude": 28.45,
  "longitude": 77.099,
  "details": {
    "furnishing": "fully",
    "floor": 9,
    "totalFloors": 14,
    "parkingSpots": 6,
    "securityDeposit": 1560000
  }
}
```

Response:

```json
{
  "id": 4,
  "status": "pending_review",
  "purpose": "rent",
  "propertyType": "commercial_office",
  "title": "Furnished office, 40 seats, Golf Course Road",
  "description": "Plug-and-play office with 40 workstations, two cabins, a meeting room and a pantry.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 260000,
  "areaSqft": 3200,
  "latitude": 28.45,
  "longitude": 77.099,
  "details": {
    "furnishing": "fully",
    "floor": 9,
    "totalFloors": 14,
    "parkingSpots": 6,
    "securityDeposit": 1560000
  },
  "submittedAt": "2026-10-30T02:42:02.986005Z",
  "updatedAt": "2026-10-30T02:42:02.986073Z"
}
```

### 184. D2: someone else's listing looks like it doesn't exist

`GET /api/v1/dealer/listings/1`: expected **404**, got **404** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "No such listing.",
  "instance": "/api/v1/dealer/listings/1",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 185. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 186. D3 (waiting for review): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (21 ms)

Request:

```json
{
  "identifier": "sunil.shah@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "1_kSFsr8I7Ix…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 6,
    "fullName": "Sunil Shah",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 187. D3: posting before approval is refused

`POST /api/v1/dealer/listings`: expected **403**, got **403** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "plot",
  "title": "Plot near Sohna Road, 200 sq yd",
  "description": "Freehold plot in a developing sector with good road access.",
  "localityId": 157,
  "price": 7500000,
  "areaSqft": 1800,
  "latitude": 28.38,
  "longitude": 77.06,
  "details": {
    "plotLengthFt": 45,
    "plotWidthFt": 40
  }
}
```

Response:

```json
{
  "detail": "Your dealer profile is under review. You can post listings once it's approved.",
  "instance": "/api/v1/dealer/listings",
  "status": 403,
  "title": "Forbidden",
  "code": "dealer_not_approved"
}
```

### 188. D3: slots (no plan yet)

`GET /api/v1/dealer/listings/usage`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "inUse": 0,
  "limit": null
}
```

### 189. D3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 190. C1 (customer): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "identifier": "asha.rao@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "tOe2Xw1bh3f0…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 191. C1: a customer can't post listings

`POST /api/v1/dealer/listings`: expected **403**, got **403** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "You don't have access to this.",
  "status": 403,
  "title": "Forbidden",
  "code": "forbidden"
}
```

### 192. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 14. Listing photos (property module, part 3)

Photos are uploaded straight from the browser to S3 with presigned links from the app; the app never handles the bytes on upload. Locally S3 is mimicked by MinIO, so these uploads really happen (see README). A listing needs 4 to 15 JPEG photos; the worker makes large / medium / thumb versions without location data and keeps the original byte for byte. Calls marked 'straight to S3' go to MinIO, not to the app; their recorded response is a summary (size, image dimensions, whether the demo GPS marker is present). D1's three listings from section 13 were made before photos existed, so they have none.

### 193. Cities

`GET /api/v1/cities`: expected **200**, got **200** ✅ (7 ms)

Response:

```json
[
  {
    "id": 7,
    "code": "DEL",
    "name": "Delhi",
    "stateCode": "DL",
    "stateName": "Delhi"
  },
  {
    "id": 1,
    "code": "FBD",
    "name": "Faridabad",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 4,
    "code": "GZB",
    "name": "Ghaziabad",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 5,
    "code": "GNO",
    "name": "Greater Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 2,
    "code": "GGN",
    "name": "Gurugram",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 3,
    "code": "MRT",
    "name": "Meerut",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 6,
    "code": "NOI",
    "name": "Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  }
]
```

### 194. Gurugram localities matching 'golf course'

`GET /api/v1/localities/suggest?cityId=2&q=golf%20course`: expected **200**, got **200** ✅ (4 ms)

Response:

```json
[
  {
    "id": 155,
    "name": "Golf Course Road"
  },
  {
    "id": 156,
    "name": "Golf Course Extension Road"
  }
]
```

### 195. Gurugram localities matching 'sohna road'

`GET /api/v1/localities/suggest?cityId=2&q=sohna%20road`: expected **200**, got **200** ✅ (3 ms)

Response:

```json
[
  {
    "id": 157,
    "name": "Sohna Road"
  }
]
```

### 196. D1 (approved): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (24 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "Ms9N8JDi7ty4…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 197. D1: upload links refuse PNG for now

`POST /api/v1/dealer/photos/upload-links`: expected **400**, got **400** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/png",
      "sizeBytes": 120000
    }
  ]
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/dealer/photos/upload-links",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "files[0].contentType": "Only JPEG photos are accepted for now."
  }
}
```

### 198. D1: upload links for 5 photos (living-room.jpg, bedroom.jpg, kitchen.jpg, balcony.jpg, view.jpg)

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (5 ms)

_living-room.jpg is 4000 x 3000 and carries a phone-style EXIF block with a demo GPS marker._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 216191
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 207592
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 73351
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 38828
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 20142
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=b338552850176c98fbee110a338764a1725ef88342b6310dbddb0737737072b4",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.872365Z"
    },
    {
      "uploadKey": "uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=b299f10a541dedd878b0a743deb1297c37295f3d2f421882cc243c7269db6dc0",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.872799Z"
    },
    {
      "uploadKey": "uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=5712c885b435bebb8304e76d2250b354a317432d1e295a3424ad73f547355b2a",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.873018Z"
    },
    {
      "uploadKey": "uploads/4/63ce6ec2-a04d-4f32-bfcd-c40ba999302e.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/63ce6ec2-a04d-4f32-bfcd-c40ba999302e.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=52bc111dfa09c554f96608f75975131c106913c59091af8ab2a916273408b77a",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.873230Z"
    },
    {
      "uploadKey": "uploads/4/ad513b52-0c51-4a6a-b718-65c633b2e453.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/ad513b52-0c51-4a6a-b718-65c633b2e453.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=2f75f43a28dd687f023b82effae100db18f2bef472e087d56dc8b80ca67274f8",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.873429Z"
    }
  ]
}
```

### 199. D1's browser: upload living-room.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 216191,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 200. D1's browser: upload bedroom.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 207592,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 201. D1's browser: upload kitchen.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 73351,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 202. D1's browser: upload balcony.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/63ce6ec2-a04d-4f32-bfcd-c40ba999302e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (0 ms)

Request:

```json
{
  "bytes": 38828,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 203. D1's browser: upload view.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/ad513b52-0c51-4a6a-b718-65c633b2e453.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (0 ms)

Request:

```json
{
  "bytes": 20142,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 204. D1: one more upload link, to show a link only takes its exact file

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 41991
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034746Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=67a1e3e7d6d438b8bfe09b25072ee405b6491281d6e474d0dc3eed59966e6128",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:46.883517Z"
    }
  ]
}
```

### 205. D1's browser: send a different file (other size) to that link: S3 refuses

`PUT http://localhost:9000/propzen-local-photos/uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **403**, got **403** ✅ (0 ms)

Request:

```json
{
  "bytes": 8263,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": "application/xml",
  "bytes": 539,
  "error": "<?xml version=\"1.0\" encoding=\"UTF-8\"?> <Error><Code>SignatureDoesNotMatch</Code><Message>The request signature we calculated does not match the signature you provided. Check your key and signing metho"
}
```

### 206. D1's browser: send the right file to that link

`PUT http://localhost:9000/propzen-local-photos/uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 41991,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 207. D1: post with only 3 photos (4 to 15 needed)

`POST /api/v1/dealer/listings`: expected **400**, got **400** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "localityId": 155,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "bathrooms": 4,
    "furnishing": "semi",
    "floor": 21,
    "totalFloors": 35,
    "parkingSpots": 2,
    "facing": "north_east"
  },
  "photos": [
    {
      "uploadKey": "uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg"
    },
    {
      "uploadKey": "uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg"
    },
    {
      "uploadKey": "uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg"
    }
  ]
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/dealer/listings",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "photos": "Add 4 to 15 photos."
  }
}
```

### 208. D1: post the apartment with 5 photos, in order (living room is the cover)

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (29 ms)

_Photos start as 'processing'; the background worker picks them up within about a second._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "localityId": 155,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "bathrooms": 4,
    "furnishing": "semi",
    "floor": 21,
    "totalFloors": 35,
    "parkingSpots": 2,
    "facing": "north_east"
  },
  "photos": [
    {
      "uploadKey": "uploads/4/0cfac44f-4989-457c-a3e9-438fd0da3d0f.jpg"
    },
    {
      "uploadKey": "uploads/4/a7f8f6a3-e9eb-4562-a039-8b1762b4e9ef.jpg"
    },
    {
      "uploadKey": "uploads/4/36ff3cdf-094d-4651-9fa7-a6fab15422e0.jpg"
    },
    {
      "uploadKey": "uploads/4/63ce6ec2-a04d-4f32-bfcd-c40ba999302e.jpg"
    },
    {
      "uploadKey": "uploads/4/ad513b52-0c51-4a6a-b718-65c633b2e453.jpg"
    }
  ]
}
```

Response:

```json
{
  "id": 7,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "bathrooms": 4,
    "furnishing": "semi",
    "floor": 21,
    "totalFloors": 35,
    "parkingSpots": 2,
    "facing": "north_east"
  },
  "coverPhoto": {
    "id": 11,
    "order": 0,
    "status": "processing",
    "width": null,
    "height": null,
    "failureReason": null,
    "urls": null
  },
  "photos": [
    {
      "id": 11,
      "order": 0,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 12,
      "order": 1,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 13,
      "order": 2,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 14,
      "order": 3,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 15,
      "order": 4,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "updatedAt": "2026-10-30T03:47:46.905619Z"
}
```

### 209. D1: the listing after the worker ran

`GET /api/v1/dealer/listings/7`: expected **200**, got **200** ✅ (10 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 7,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 11,
    "order": 0,
    "status": "ready",
    "width": 4000,
    "height": 3000,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
    }
  },
  "photos": [
    {
      "id": 11,
      "order": 0,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
      }
    },
    {
      "id": 12,
      "order": 1,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
      }
    },
    {
      "id": 13,
      "order": 2,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
      }
    },
    {
      "id": 14,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
      }
    },
    {
      "id": 15,
      "order": 4,
      "status": "ready",
      "width": 1200,
      "height": 800,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/02d08c3c-3afa-414f-ace0-4a6ae49ff8d4/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/02d08c3c-3afa-414f-ace0-4a6ae49ff8d4/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/02d08c3c-3afa-414f-ace0-4a6ae49ff8d4/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "updatedAt": "2026-10-30T03:47:46.905619Z"
}
```

### 210. Anyone (no login): the cover's thumb

`GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg`: expected **200**, got **200** ✅ (1 ms)

Response:

```json
{
  "contentType": "image/jpeg",
  "bytes": 4332,
  "jpegSize": "320 x 240",
  "containsDemoGpsMarker": false,
  "cacheControl": "public, max-age=31536000, immutable"
}
```

### 211. Anyone (no login): the cover's medium version

`GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg`: expected **200**, got **200** ✅ (1 ms)

Response:

```json
{
  "contentType": "image/jpeg",
  "bytes": 16016,
  "jpegSize": "800 x 600",
  "containsDemoGpsMarker": false,
  "cacheControl": "public, max-age=31536000, immutable"
}
```

### 212. Anyone (no login): the cover's large version

`GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg`: expected **200**, got **200** ✅ (1 ms)

_Built from pixels only: the demo GPS marker from the upload is gone._

Response:

```json
{
  "contentType": "image/jpeg",
  "bytes": 46843,
  "jpegSize": "1600 x 1200",
  "containsDemoGpsMarker": false,
  "cacheControl": "public, max-age=31536000, immutable"
}
```

### 213. Anyone (no login): the original is private

`GET http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/original.jpg`: expected **403**, got **403** ✅ (1 ms)

_S3 answers 403 for every private path, existing or not, so it never reveals what's stored._

Response:

```json
{
  "contentType": "application/xml",
  "bytes": 463,
  "error": "<?xml version=\"1.0\" encoding=\"UTF-8\"?> <Error><Code>AccessDenied</Code><Message>Access Denied.</Message><Key>dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/original.jpg</Key><BucketName>propzen"
}
```

### 214. D1: edit while waiting for review: kitchen becomes the cover, the view is removed, one new photo added

`PUT /api/v1/dealer/listings/7`: expected **200**, got **200** ✅ (27 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "localityId": 155,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "bathrooms": 4,
    "furnishing": "semi",
    "floor": 21,
    "totalFloors": 35,
    "parkingSpots": 2,
    "facing": "north_east"
  },
  "photos": [
    {
      "id": 13
    },
    {
      "id": 11
    },
    {
      "id": 12
    },
    {
      "id": 14
    },
    {
      "uploadKey": "uploads/4/8d0e3885-e5e1-4fa0-821b-868b749b555e.jpg"
    }
  ]
}
```

Response:

```json
{
  "id": 7,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "bathrooms": 4,
    "furnishing": "semi",
    "floor": 21,
    "totalFloors": 35,
    "parkingSpots": 2,
    "facing": "north_east"
  },
  "coverPhoto": {
    "id": 13,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    }
  },
  "photos": [
    {
      "id": 13,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
      }
    },
    {
      "id": 11,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
      }
    },
    {
      "id": 12,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
      }
    },
    {
      "id": 14,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
      }
    },
    {
      "id": 16,
      "order": 4,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "updatedAt": "2026-10-30T03:47:47.988984Z"
}
```

### 215. D1: the listing after the edit was processed

`GET /api/v1/dealer/listings/7`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 7,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 13,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    }
  },
  "photos": [
    {
      "id": 13,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
      }
    },
    {
      "id": 11,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
      }
    },
    {
      "id": 12,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
      }
    },
    {
      "id": 14,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
      }
    },
    {
      "id": 16,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "updatedAt": "2026-10-30T03:47:47.988984Z"
}
```

### 216. D1: upload links for 4 photos (not-a-photo.jpg, plot-1.jpg, plot-2.jpg, plot-3.jpg)

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (8 ms)

_not-a-photo.jpg is a text file renamed to .jpg, sent as image/jpeg._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 49
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 55902
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 56651
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 57309
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/4/639418a5-5109-42ac-bcfa-f9c3ec7f252d.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/639418a5-5109-42ac-bcfa-f9c3ec7f252d.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034748Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=913433e0c52268479d06fca60af11856082cc0ebb93b257096f993f19ed1d829",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:48.549902Z"
    },
    {
      "uploadKey": "uploads/4/ec9cdde8-b7aa-4bdc-924f-0141422c9abe.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/ec9cdde8-b7aa-4bdc-924f-0141422c9abe.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034748Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=40fe66f608403f01b7ec21bbec9eaeeaadf10ec900e1903dfc79899b84c0cc71",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:48.550482Z"
    },
    {
      "uploadKey": "uploads/4/58329635-cc61-4eb2-8723-3f2018c148fd.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/58329635-cc61-4eb2-8723-3f2018c148fd.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034748Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=b065b2a0a926cfe57afcd538660aeff43be23a8f51d86051d6f78dd4ac8edcdb",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:48.550767Z"
    },
    {
      "uploadKey": "uploads/4/907ea076-26b0-42a3-8f35-d75745577834.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/907ea076-26b0-42a3-8f35-d75745577834.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034748Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=6872bc614feced27fe10758a23ddf8572a57f669474a49840eac04913c1a415d",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:48.551026Z"
    }
  ]
}
```

### 217. D1's browser: upload not-a-photo.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/639418a5-5109-42ac-bcfa-f9c3ec7f252d.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 49,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 218. D1's browser: upload plot-1.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/ec9cdde8-b7aa-4bdc-924f-0141422c9abe.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 55902,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 219. D1's browser: upload plot-2.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/58329635-cc61-4eb2-8723-3f2018c148fd.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 56651,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 220. D1's browser: upload plot-3.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/907ea076-26b0-42a3-8f35-d75745577834.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 57309,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 221. D1: post a plot whose first 'photo' is really a text file

`POST /api/v1/dealer/listings`: expected **200**, got **200** ✅ (23 ms)

_At submit S3 only says 'a JPEG-labelled file of this size exists'; the worker looks inside it._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "localityId": 157,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotLengthFt": 50,
    "plotWidthFt": 45
  },
  "photos": [
    {
      "uploadKey": "uploads/4/639418a5-5109-42ac-bcfa-f9c3ec7f252d.jpg"
    },
    {
      "uploadKey": "uploads/4/ec9cdde8-b7aa-4bdc-924f-0141422c9abe.jpg"
    },
    {
      "uploadKey": "uploads/4/58329635-cc61-4eb2-8723-3f2018c148fd.jpg"
    },
    {
      "uploadKey": "uploads/4/907ea076-26b0-42a3-8f35-d75745577834.jpg"
    }
  ]
}
```

Response:

```json
{
  "id": 8,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "locality": {
    "id": 157,
    "name": "Sohna Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotLengthFt": 50,
    "plotWidthFt": 45
  },
  "coverPhoto": {
    "id": 17,
    "order": 0,
    "status": "processing",
    "width": null,
    "height": null,
    "failureReason": null,
    "urls": null
  },
  "photos": [
    {
      "id": 17,
      "order": 0,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 18,
      "order": 1,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 19,
      "order": 2,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 20,
      "order": 3,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    }
  ],
  "submittedAt": "2026-10-30T03:47:48.570173Z",
  "updatedAt": "2026-10-30T03:47:48.570257Z"
}
```

### 222. D1: the plot after processing: the fake photo failed, with a reason

`GET /api/v1/dealer/listings/8`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 8,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "locality": {
    "id": 157,
    "name": "Sohna Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotWidthFt": 45,
    "plotLengthFt": 50
  },
  "coverPhoto": {
    "id": 17,
    "order": 0,
    "status": "failed",
    "width": null,
    "height": null,
    "failureReason": "This file isn't a JPEG photo.",
    "urls": null
  },
  "photos": [
    {
      "id": 17,
      "order": 0,
      "status": "failed",
      "width": null,
      "height": null,
      "failureReason": "This file isn't a JPEG photo.",
      "urls": null
    },
    {
      "id": 18,
      "order": 1,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2d64a169-c9dc-44de-af7c-ad08b35386bd/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2d64a169-c9dc-44de-af7c-ad08b35386bd/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2d64a169-c9dc-44de-af7c-ad08b35386bd/large.jpg"
      }
    },
    {
      "id": 19,
      "order": 2,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/3e0026fc-554a-42e7-aebb-d637e715f96e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/3e0026fc-554a-42e7-aebb-d637e715f96e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/3e0026fc-554a-42e7-aebb-d637e715f96e/large.jpg"
      }
    },
    {
      "id": 20,
      "order": 3,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/dcaf17f8-8ee8-4396-b71f-98f323114704/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/dcaf17f8-8ee8-4396-b71f-98f323114704/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/dcaf17f8-8ee8-4396-b71f-98f323114704/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:47:48.570173Z",
  "updatedAt": "2026-10-30T03:47:48.570257Z"
}
```

### 223. D1: my listings (cover photo only per item)

`POST /api/v1/dealer/listings/search`: expected **200**, got **200** ✅ (15 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "size": 3
}
```

Response:

```json
{
  "items": [
    {
      "id": 8,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "250 sq yd plot near Sohna Road, gated",
      "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 9800000,
      "areaSqft": 2250,
      "latitude": 28.387,
      "longitude": 77.054,
      "details": {
        "plotWidthFt": 45,
        "plotLengthFt": 50
      },
      "coverPhoto": {
        "id": 17,
        "order": 0,
        "status": "failed",
        "width": null,
        "height": null,
        "failureReason": "This file isn't a JPEG photo.",
        "urls": null
      },
      "submittedAt": "2026-10-30T03:47:48.570173Z",
      "updatedAt": "2026-10-30T03:47:48.570257Z"
    },
    {
      "id": 7,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "apartment",
      "title": "3 BHK with golf course view, DLF The Crest",
      "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 52500000,
      "areaSqft": 2350,
      "latitude": 28.4489,
      "longitude": 77.1012,
      "details": {
        "bhk": 3,
        "floor": 21,
        "facing": "north_east",
        "bathrooms": 4,
        "furnishing": "semi",
        "totalFloors": 35,
        "parkingSpots": 2
      },
      "coverPhoto": {
        "id": 13,
        "order": 0,
        "status": "ready",
        "width": 2400,
        "height": 1600,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
        }
      },
      "submittedAt": "2026-10-30T03:47:46.905546Z",
      "updatedAt": "2026-10-30T03:47:47.988984Z"
    },
    {
      "id": 6,
      "status": "pending_review",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "250 sq yd plot near Sohna Road, gated",
      "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 9800000,
      "areaSqft": 2250,
      "latitude": 28.387,
      "longitude": 77.054,
      "details": {
        "plotWidthFt": 45,
        "plotLengthFt": 50
      },
      "coverPhoto": {
        "id": 7,
        "order": 0,
        "status": "failed",
        "width": null,
        "height": null,
        "failureReason": "This file isn't a JPEG photo.",
        "urls": null
      },
      "submittedAt": "2026-10-30T03:46:59.325803Z",
      "updatedAt": "2026-10-30T03:46:59.325895Z"
    }
  ],
  "page": 0,
  "size": 3,
  "totalItems": 7,
  "totalPages": 3
}
```

### 224. D1: upload links for 1 photos (plot-4.jpg)

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 8263
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/4/7972271a-b017-4673-a3b6-12410a285069.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/7972271a-b017-4673-a3b6-12410a285069.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034749Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=9d9398718cbc50b1c86ce48ba63c6fc5122bd4a16ce2b23885d3adea14bee67e",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:49.128702Z"
    }
  ]
}
```

### 225. D1's browser: upload plot-4.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/7972271a-b017-4673-a3b6-12410a285069.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 8263,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 226. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 227. D2 (approved): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (27 ms)

Request:

```json
{
  "identifier": "meera@iyerhomes-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "wGCkRtGQxqwt…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 228. D2: upload links for 3 photos (plot-1.jpg, plot-2.jpg, plot-3.jpg)

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 55902
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 56651
    },
    {
      "contentType": "image/jpeg",
      "sizeBytes": 57309
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/5/2b9a4ae5-e5e1-4bbf-a015-1faebdeac791.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/5/2b9a4ae5-e5e1-4bbf-a015-1faebdeac791.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034749Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=ee2d5181d57cc2b82f1ca2fee2e787e050f0f59499a152f926b3d26c64344ff5",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:49.168146Z"
    },
    {
      "uploadKey": "uploads/5/71e205d9-07e1-43cf-8ba9-9b2bfa4554e4.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/5/71e205d9-07e1-43cf-8ba9-9b2bfa4554e4.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034749Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=fc1d9eeed7baca4b48391459abb301b847b2044ddb0888cfdd77bc28262c6242",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:49.168509Z"
    },
    {
      "uploadKey": "uploads/5/04f852ff-0359-4276-a721-a5c91e6c9f1e.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/5/04f852ff-0359-4276-a721-a5c91e6c9f1e.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T034749Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=12d48992234a9fd77b78929dff4ee8d30944f31a81cb3005308cc63ce2cd9884",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T03:52:49.168719Z"
    }
  ]
}
```

### 229. D2's browser: upload plot-1.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/5/2b9a4ae5-e5e1-4bbf-a015-1faebdeac791.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 55902,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 230. D2's browser: upload plot-2.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/5/71e205d9-07e1-43cf-8ba9-9b2bfa4554e4.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 56651,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 231. D2's browser: upload plot-3.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/5/04f852ff-0359-4276-a721-a5c91e6c9f1e.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 57309,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 232. D2: try to use one of D1's uploads

`POST /api/v1/dealer/listings`: expected **400**, got **400** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "rent",
  "propertyType": "commercial_shop",
  "title": "Ground floor shop on Golf Course Road",
  "description": "High-street shop with glass frontage and good footfall, suitable for a cafe or showroom.",
  "localityId": 155,
  "price": 180000,
  "areaSqft": 900,
  "latitude": 28.4502,
  "longitude": 77.0985,
  "details": {
    "floor": 0
  },
  "photos": [
    {
      "uploadKey": "uploads/5/2b9a4ae5-e5e1-4bbf-a015-1faebdeac791.jpg"
    },
    {
      "uploadKey": "uploads/5/71e205d9-07e1-43cf-8ba9-9b2bfa4554e4.jpg"
    },
    {
      "uploadKey": "uploads/5/04f852ff-0359-4276-a721-a5c91e6c9f1e.jpg"
    },
    {
      "uploadKey": "uploads/4/7972271a-b017-4673-a3b6-12410a285069.jpg"
    }
  ]
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/dealer/listings",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "photos[3]": "This isn't one of your uploads. Please add the photo again."
  }
}
```

### 233. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 234. D3 (waiting for review): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (22 ms)

Request:

```json
{
  "identifier": "sunil.shah@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "hrrX_UZUpfRy…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 6,
    "fullName": "Sunil Shah",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "pending_review"
  }
}
```

### 235. D3: no upload links before approval

`POST /api/v1/dealer/photos/upload-links`: expected **403**, got **403** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 120000
    }
  ]
}
```

Response:

```json
{
  "detail": "Your dealer profile is under review. You can add photos once it's approved.",
  "instance": "/api/v1/dealer/photos/upload-links",
  "status": 403,
  "title": "Forbidden",
  "code": "dealer_not_approved"
}
```

### 236. D3: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 15. Listing review and lifecycle (property module, part 4)

Every listing waits for an admin. Approving needs at least 4 usable photos; rejecting needs a reason the dealer sees. A rejected listing can be fixed and resubmitted. Once live, the dealer can pause, resume and mark it sold (or rented). The dealer is told about each decision by SMS (the fake sender's lines are listed at the end of this file). Listings 1 to 3 were posted in section 13, before photos existed, so they have none. (A first attempt at this section stopped part-way because of a bug in the walkthrough script; it had already decided listings 1, 7 and 8, so this run uses the next ones.)

### 237. Admin: log in step 1, email and password

`POST /api/v1/admin/auth/login`: expected **200**, got **200** ✅ (29 ms)

Request:

```json
{
  "email": "admin@propzen-demo.in",
  "password": "Admin demo pass 2026"
}
```

Response:

```json
{
  "loginId": "u7RoMNui4iEmOWj5LsimKQ",
  "sentTo": "+91 98*****001",
  "resendAfterSeconds": 30,
  "expiresInSeconds": 600
}
```

### 238. Admin: log in step 2, the SMS code

`POST /api/v1/admin/auth/login/verify`: expected **200**, got **200** ✅ (5 ms)

Request:

```json
{
  "loginId": "u7RoMNui4iEmOWj5LsimKQ",
  "code": "085424"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "X-6JFLSBJFv_…(masked)",
  "sessionEndsIn": 43200,
  "admin": {
    "adminId": 1,
    "name": "Demo Admin",
    "email": "admin@propzen-demo.in"
  }
}
```

### 239. Admin: the review queue (waiting listings, oldest first)

`POST /api/v1/admin/listings/search`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "size": 5
}
```

Response:

```json
{
  "items": [
    {
      "listing": {
        "id": 2,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "builder_floor",
        "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
        "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
        "locality": {
          "id": 127,
          "name": "DLF Phase 4"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 32500000,
        "areaSqft": 2400,
        "latitude": 28.4652,
        "longitude": 77.0866,
        "details": {
          "bhk": 4,
          "floor": 2,
          "bathrooms": 4,
          "furnishing": "fully",
          "totalFloors": 4,
          "parkingSpots": 2
        },
        "coverPhoto": null,
        "submittedAt": "2026-10-30T02:42:02.887112Z",
        "updatedAt": "2026-10-30T02:42:02.887195Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    },
    {
      "listing": {
        "id": 3,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "plot",
        "title": "Corner plot on Sohna Road, 300 sq yd",
        "description": "East facing corner plot in a gated society, close to the main road and schools.",
        "locality": {
          "id": 157,
          "name": "Sohna Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 12500000,
        "areaSqft": 2700,
        "latitude": 28.39,
        "longitude": 77.05,
        "details": {
          "cornerPlot": true,
          "plotWidthFt": 45,
          "plotLengthFt": 60
        },
        "coverPhoto": null,
        "submittedAt": "2026-10-30T02:42:02.896608Z",
        "updatedAt": "2026-10-30T02:42:02.896685Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    },
    {
      "listing": {
        "id": 4,
        "status": "pending_review",
        "purpose": "rent",
        "propertyType": "commercial_office",
        "title": "Furnished office, 40 seats, Golf Course Road",
        "description": "Plug-and-play office with 40 workstations, two cabins, a meeting room and a pantry.",
        "locality": {
          "id": 155,
          "name": "Golf Course Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 260000,
        "areaSqft": 3200,
        "latitude": 28.45,
        "longitude": 77.099,
        "details": {
          "floor": 9,
          "furnishing": "fully",
          "totalFloors": 14,
          "parkingSpots": 6,
          "securityDeposit": 1560000
        },
        "coverPhoto": null,
        "submittedAt": "2026-10-30T02:42:02.986005Z",
        "updatedAt": "2026-10-30T02:42:02.986073Z"
      },
      "dealer": {
        "dealerId": 5,
        "fullName": "Meera Iyer",
        "companyName": "Iyer Homes",
        "reraNumber": "A51900012345",
        "phone": "+919876500202",
        "email": "meera@iyerhomes-demo.in",
        "dealerStatus": "approved"
      }
    },
    {
      "listing": {
        "id": 5,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "apartment",
        "title": "3 BHK with golf course view, DLF The Crest",
        "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
        "locality": {
          "id": 155,
          "name": "Golf Course Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 52500000,
        "areaSqft": 2350,
        "latitude": 28.4489,
        "longitude": 77.1012,
        "details": {
          "bhk": 3,
          "floor": 21,
          "facing": "north_east",
          "bathrooms": 4,
          "furnishing": "semi",
          "totalFloors": 35,
          "parkingSpots": 2
        },
        "coverPhoto": {
          "id": 3,
          "order": 0,
          "status": "ready",
          "width": 2400,
          "height": 1600,
          "failureReason": null,
          "urls": {
            "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
            "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
            "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
          }
        },
        "submittedAt": "2026-10-30T03:46:57.638853Z",
        "updatedAt": "2026-10-30T03:46:58.731557Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    },
    {
      "listing": {
        "id": 6,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "plot",
        "title": "250 sq yd plot near Sohna Road, gated",
        "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
        "locality": {
          "id": 157,
          "name": "Sohna Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 9800000,
        "areaSqft": 2250,
        "latitude": 28.387,
        "longitude": 77.054,
        "details": {
          "plotWidthFt": 45,
          "plotLengthFt": 50
        },
        "coverPhoto": {
          "id": 7,
          "order": 0,
          "status": "failed",
          "width": null,
          "height": null,
          "failureReason": "This file isn't a JPEG photo.",
          "urls": null
        },
        "submittedAt": "2026-10-30T03:46:59.325803Z",
        "updatedAt": "2026-10-30T03:46:59.325895Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    }
  ],
  "page": 0,
  "size": 5,
  "totalItems": 5,
  "totalPages": 1
}
```

### 240. Cities

`GET /api/v1/cities`: expected **200**, got **200** ✅ (2 ms)

Response:

```json
[
  {
    "id": 7,
    "code": "DEL",
    "name": "Delhi",
    "stateCode": "DL",
    "stateName": "Delhi"
  },
  {
    "id": 1,
    "code": "FBD",
    "name": "Faridabad",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 4,
    "code": "GZB",
    "name": "Ghaziabad",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 5,
    "code": "GNO",
    "name": "Greater Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 2,
    "code": "GGN",
    "name": "Gurugram",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 3,
    "code": "MRT",
    "name": "Meerut",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 6,
    "code": "NOI",
    "name": "Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  }
]
```

### 241. Admin: waiting rentals in Gurugram

`POST /api/v1/admin/listings/search`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "cityId": 2,
  "purpose": "rent",
  "size": 5
}
```

Response:

```json
{
  "items": [
    {
      "listing": {
        "id": 4,
        "status": "pending_review",
        "purpose": "rent",
        "propertyType": "commercial_office",
        "title": "Furnished office, 40 seats, Golf Course Road",
        "description": "Plug-and-play office with 40 workstations, two cabins, a meeting room and a pantry.",
        "locality": {
          "id": 155,
          "name": "Golf Course Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 260000,
        "areaSqft": 3200,
        "latitude": 28.45,
        "longitude": 77.099,
        "details": {
          "floor": 9,
          "furnishing": "fully",
          "totalFloors": 14,
          "parkingSpots": 6,
          "securityDeposit": 1560000
        },
        "coverPhoto": null,
        "submittedAt": "2026-10-30T02:42:02.986005Z",
        "updatedAt": "2026-10-30T02:42:02.986073Z"
      },
      "dealer": {
        "dealerId": 5,
        "fullName": "Meera Iyer",
        "companyName": "Iyer Homes",
        "reraNumber": "A51900012345",
        "phone": "+919876500202",
        "email": "meera@iyerhomes-demo.in",
        "dealerStatus": "approved"
      }
    }
  ],
  "page": 0,
  "size": 5,
  "totalItems": 1,
  "totalPages": 1
}
```

### 242. Admin: D1's newest waiting apartment

`POST /api/v1/admin/listings/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerId": 4,
  "propertyType": "apartment",
  "sort": "newest",
  "size": 1
}
```

Response:

```json
{
  "items": [
    {
      "listing": {
        "id": 5,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "apartment",
        "title": "3 BHK with golf course view, DLF The Crest",
        "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
        "locality": {
          "id": 155,
          "name": "Golf Course Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 52500000,
        "areaSqft": 2350,
        "latitude": 28.4489,
        "longitude": 77.1012,
        "details": {
          "bhk": 3,
          "floor": 21,
          "facing": "north_east",
          "bathrooms": 4,
          "furnishing": "semi",
          "totalFloors": 35,
          "parkingSpots": 2
        },
        "coverPhoto": {
          "id": 3,
          "order": 0,
          "status": "ready",
          "width": 2400,
          "height": 1600,
          "failureReason": null,
          "urls": {
            "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
            "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
            "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
          }
        },
        "submittedAt": "2026-10-30T03:46:57.638853Z",
        "updatedAt": "2026-10-30T03:46:58.731557Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    }
  ],
  "page": 0,
  "size": 1,
  "totalItems": 1,
  "totalPages": 1
}
```

### 243. Admin: D1's newest waiting plot

`POST /api/v1/admin/listings/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerId": 4,
  "propertyType": "plot",
  "sort": "newest",
  "size": 1
}
```

Response:

```json
{
  "items": [
    {
      "listing": {
        "id": 6,
        "status": "pending_review",
        "purpose": "sale",
        "propertyType": "plot",
        "title": "250 sq yd plot near Sohna Road, gated",
        "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
        "locality": {
          "id": 157,
          "name": "Sohna Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 9800000,
        "areaSqft": 2250,
        "latitude": 28.387,
        "longitude": 77.054,
        "details": {
          "plotWidthFt": 45,
          "plotLengthFt": 50
        },
        "coverPhoto": {
          "id": 7,
          "order": 0,
          "status": "failed",
          "width": null,
          "height": null,
          "failureReason": "This file isn't a JPEG photo.",
          "urls": null
        },
        "submittedAt": "2026-10-30T03:46:59.325803Z",
        "updatedAt": "2026-10-30T03:46:59.325895Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      }
    }
  ],
  "page": 0,
  "size": 1,
  "totalItems": 2,
  "totalPages": 2
}
```

### 244. Admin: open the apartment (all photos, dealer details, dealer's listings by status)

`GET /api/v1/admin/listings/5`: expected **200**, got **200** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "listing": {
    "id": 5,
    "status": "pending_review",
    "purpose": "sale",
    "propertyType": "apartment",
    "title": "3 BHK with golf course view, DLF The Crest",
    "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
    "locality": {
      "id": 155,
      "name": "Golf Course Road"
    },
    "city": {
      "id": 2,
      "name": "Gurugram"
    },
    "addressLine": null,
    "price": 52500000,
    "areaSqft": 2350,
    "latitude": 28.4489,
    "longitude": 77.1012,
    "details": {
      "bhk": 3,
      "floor": 21,
      "facing": "north_east",
      "bathrooms": 4,
      "furnishing": "semi",
      "totalFloors": 35,
      "parkingSpots": 2
    },
    "coverPhoto": {
      "id": 3,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
      }
    },
    "photos": [
      {
        "id": 3,
        "order": 0,
        "status": "ready",
        "width": 2400,
        "height": 1600,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
        }
      },
      {
        "id": 1,
        "order": 1,
        "status": "ready",
        "width": 4000,
        "height": 3000,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/large.jpg"
        }
      },
      {
        "id": 2,
        "order": 2,
        "status": "ready",
        "width": 3000,
        "height": 4000,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/large.jpg"
        }
      },
      {
        "id": 4,
        "order": 3,
        "status": "ready",
        "width": 1600,
        "height": 1200,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/large.jpg"
        }
      },
      {
        "id": 6,
        "order": 4,
        "status": "ready",
        "width": 1800,
        "height": 1200,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/large.jpg"
        }
      }
    ],
    "submittedAt": "2026-10-30T03:46:57.638853Z",
    "updatedAt": "2026-10-30T03:46:58.731557Z"
  },
  "dealer": {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "phone": "+919876500201",
    "email": "ravi@kumarrealty-demo.in",
    "dealerStatus": "approved",
    "listingsByStatus": {
      "pending_review": 4,
      "active": 1,
      "rejected": 2
    }
  }
}
```

### 245. Admin: approve listing 2, which has no photos

`POST /api/v1/admin/listings/2/approve`: expected **409**, got **409** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "Only 0 usable photos; a listing needs at least 4. Reject it so the dealer can replace the failed ones.",
  "instance": "/api/v1/admin/listings/2/approve",
  "status": 409,
  "title": "Conflict",
  "code": "listing_photos_not_ready"
}
```

### 246. Admin: reject listing 2 with a reason

`POST /api/v1/admin/listings/2/reject`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "reason": "Please add at least 4 clear photos of the flat."
}
```

Response:

```json
{
  "listing": {
    "id": 2,
    "status": "rejected",
    "purpose": "sale",
    "propertyType": "builder_floor",
    "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
    "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
    "locality": {
      "id": 127,
      "name": "DLF Phase 4"
    },
    "city": {
      "id": 2,
      "name": "Gurugram"
    },
    "addressLine": null,
    "price": 32500000,
    "areaSqft": 2400,
    "latitude": 28.4652,
    "longitude": 77.0866,
    "details": {
      "bhk": 4,
      "floor": 2,
      "bathrooms": 4,
      "furnishing": "fully",
      "totalFloors": 4,
      "parkingSpots": 2
    },
    "coverPhoto": null,
    "photos": [],
    "rejectionReason": "Please add at least 4 clear photos of the flat.",
    "submittedAt": "2026-10-30T02:42:02.887112Z",
    "reviewedAt": "2026-10-30T04:05:35.080619Z",
    "updatedAt": "2026-10-30T04:05:35.080724Z"
  },
  "reviewedBy": 1,
  "dealer": {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "phone": "+919876500201",
    "email": "ravi@kumarrealty-demo.in",
    "dealerStatus": "approved",
    "listingsByStatus": {
      "pending_review": 3,
      "active": 1,
      "rejected": 3
    }
  }
}
```

### 247. Admin: a reason that's too short

`POST /api/v1/admin/listings/3/reject`: expected **400**, got **400** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "reason": "No"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/admin/listings/3/reject",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "reason": "The reason must be 10 to 500 characters."
  }
}
```

### 248. Admin: approve the apartment

`POST /api/v1/admin/listings/5/approve`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "listing": {
    "id": 5,
    "status": "active",
    "purpose": "sale",
    "propertyType": "apartment",
    "title": "3 BHK with golf course view, DLF The Crest",
    "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
    "locality": {
      "id": 155,
      "name": "Golf Course Road"
    },
    "city": {
      "id": 2,
      "name": "Gurugram"
    },
    "addressLine": null,
    "price": 52500000,
    "areaSqft": 2350,
    "latitude": 28.4489,
    "longitude": 77.1012,
    "details": {
      "bhk": 3,
      "floor": 21,
      "facing": "north_east",
      "bathrooms": 4,
      "furnishing": "semi",
      "totalFloors": 35,
      "parkingSpots": 2
    },
    "coverPhoto": {
      "id": 3,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
      }
    },
    "photos": [
      {
        "id": 3,
        "order": 0,
        "status": "ready",
        "width": 2400,
        "height": 1600,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
        }
      },
      {
        "id": 1,
        "order": 1,
        "status": "ready",
        "width": 4000,
        "height": 3000,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/large.jpg"
        }
      },
      {
        "id": 2,
        "order": 2,
        "status": "ready",
        "width": 3000,
        "height": 4000,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/large.jpg"
        }
      },
      {
        "id": 4,
        "order": 3,
        "status": "ready",
        "width": 1600,
        "height": 1200,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/large.jpg"
        }
      },
      {
        "id": 6,
        "order": 4,
        "status": "ready",
        "width": 1800,
        "height": 1200,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/large.jpg"
        }
      }
    ],
    "submittedAt": "2026-10-30T03:46:57.638853Z",
    "reviewedAt": "2026-10-30T04:05:35.091064Z",
    "publishedAt": "2026-10-30T04:05:35.091064Z",
    "updatedAt": "2026-10-30T04:05:35.091174Z"
  },
  "reviewedBy": 1,
  "dealer": {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "phone": "+919876500201",
    "email": "ravi@kumarrealty-demo.in",
    "dealerStatus": "approved",
    "listingsByStatus": {
      "pending_review": 2,
      "active": 2,
      "rejected": 3
    }
  }
}
```

### 249. Admin: approve it again (already decided)

`POST /api/v1/admin/listings/5/approve`: expected **409**, got **409** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "This listing isn't waiting for review any more (it's active).",
  "instance": "/api/v1/admin/listings/5/approve",
  "status": "active",
  "title": "Conflict",
  "code": "listing_already_reviewed"
}
```

### 250. Admin: approve the plot whose first photo failed (3 usable)

`POST /api/v1/admin/listings/6/approve`: expected **409**, got **409** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "Only 3 usable photos; a listing needs at least 4. Reject it so the dealer can replace the failed ones.",
  "instance": "/api/v1/admin/listings/6/approve",
  "status": 409,
  "title": "Conflict",
  "code": "listing_photos_not_ready"
}
```

### 251. Admin: reject the plot so the dealer can replace that photo

`POST /api/v1/admin/listings/6/reject`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "reason": "The first photo couldn't be opened. Please replace it with a real photo of the plot."
}
```

Response:

```json
{
  "listing": {
    "id": 6,
    "status": "rejected",
    "purpose": "sale",
    "propertyType": "plot",
    "title": "250 sq yd plot near Sohna Road, gated",
    "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
    "locality": {
      "id": 157,
      "name": "Sohna Road"
    },
    "city": {
      "id": 2,
      "name": "Gurugram"
    },
    "addressLine": null,
    "price": 9800000,
    "areaSqft": 2250,
    "latitude": 28.387,
    "longitude": 77.054,
    "details": {
      "plotWidthFt": 45,
      "plotLengthFt": 50
    },
    "coverPhoto": {
      "id": 7,
      "order": 0,
      "status": "failed",
      "width": null,
      "height": null,
      "failureReason": "This file isn't a JPEG photo.",
      "urls": null
    },
    "photos": [
      {
        "id": 7,
        "order": 0,
        "status": "failed",
        "width": null,
        "height": null,
        "failureReason": "This file isn't a JPEG photo.",
        "urls": null
      },
      {
        "id": 8,
        "order": 1,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/large.jpg"
        }
      },
      {
        "id": 9,
        "order": 2,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/large.jpg"
        }
      },
      {
        "id": 10,
        "order": 3,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/large.jpg"
        }
      }
    ],
    "rejectionReason": "The first photo couldn't be opened. Please replace it with a real photo of the plot.",
    "submittedAt": "2026-10-30T03:46:59.325803Z",
    "reviewedAt": "2026-10-30T04:05:35.105002Z",
    "updatedAt": "2026-10-30T04:05:35.105103Z"
  },
  "reviewedBy": 1,
  "dealer": {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "phone": "+919876500201",
    "email": "ravi@kumarrealty-demo.in",
    "dealerStatus": "approved",
    "listingsByStatus": {
      "pending_review": 1,
      "active": 2,
      "rejected": 4
    }
  }
}
```

### 252. D1: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (19 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "9Z30rMwv9RV8…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 253. D1: my rejected listings (with reasons)

`POST /api/v1/dealer/listings/search`: expected **200**, got **200** ✅ (9 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "status": [
    "rejected"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "id": 8,
      "status": "rejected",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "250 sq yd plot near Sohna Road, gated",
      "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 9800000,
      "areaSqft": 2250,
      "latitude": 28.387,
      "longitude": 77.054,
      "details": {
        "plotWidthFt": 45,
        "plotLengthFt": 50
      },
      "coverPhoto": {
        "id": 17,
        "order": 0,
        "status": "failed",
        "width": null,
        "height": null,
        "failureReason": "This file isn't a JPEG photo.",
        "urls": null
      },
      "rejectionReason": "The first photo couldn't be opened. Please replace it with a real photo of the plot.",
      "submittedAt": "2026-10-30T03:47:48.570173Z",
      "reviewedAt": "2026-10-30T04:04:07.751443Z",
      "updatedAt": "2026-10-30T04:04:07.751557Z"
    },
    {
      "id": 6,
      "status": "rejected",
      "purpose": "sale",
      "propertyType": "plot",
      "title": "250 sq yd plot near Sohna Road, gated",
      "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 9800000,
      "areaSqft": 2250,
      "latitude": 28.387,
      "longitude": 77.054,
      "details": {
        "plotWidthFt": 45,
        "plotLengthFt": 50
      },
      "coverPhoto": {
        "id": 7,
        "order": 0,
        "status": "failed",
        "width": null,
        "height": null,
        "failureReason": "This file isn't a JPEG photo.",
        "urls": null
      },
      "rejectionReason": "The first photo couldn't be opened. Please replace it with a real photo of the plot.",
      "submittedAt": "2026-10-30T03:46:59.325803Z",
      "reviewedAt": "2026-10-30T04:05:35.105002Z",
      "updatedAt": "2026-10-30T04:05:35.105103Z"
    },
    {
      "id": 2,
      "status": "rejected",
      "purpose": "sale",
      "propertyType": "builder_floor",
      "title": "Independent 2nd floor, 4 BHK in DLF Phase 4",
      "description": "Fully renovated builder floor with a private terrace, lift and two covered parkings.",
      "locality": {
        "id": 127,
        "name": "DLF Phase 4"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": null,
      "price": 32500000,
      "areaSqft": 2400,
      "latitude": 28.4652,
      "longitude": 77.0866,
      "details": {
        "bhk": 4,
        "floor": 2,
        "bathrooms": 4,
        "furnishing": "fully",
        "totalFloors": 4,
        "parkingSpots": 2
      },
      "coverPhoto": null,
      "rejectionReason": "Please add at least 4 clear photos of the flat.",
      "submittedAt": "2026-10-30T02:42:02.887112Z",
      "reviewedAt": "2026-10-30T04:05:35.080619Z",
      "updatedAt": "2026-10-30T04:05:35.080724Z"
    },
    {
      "id": 1,
      "status": "rejected",
      "purpose": "rent",
      "propertyType": "apartment",
      "title": "Semi-furnished 3 BHK near Golf Course Road",
      "description": "Bright corner flat with two balconies, power backup and a clubhouse.",
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "addressLine": "Tower B, DLF Park Place",
      "price": 72000,
      "areaSqft": 1850,
      "latitude": 28.4421,
      "longitude": 77.1003,
      "details": {
        "bhk": 3,
        "floor": 7,
        "facing": "east",
        "ageYears": 4,
        "bathrooms": 3,
        "furnishing": "semi",
        "totalFloors": 18,
        "parkingSpots": 1,
        "availableFrom": "2026-12-01",
        "securityDeposit": 144000,
        "maintenancePerMonth": 6000
      },
      "coverPhoto": null,
      "rejectionReason": "Please add at least 4 clear photos of the flat.",
      "submittedAt": "2026-10-30T02:42:02.873162Z",
      "reviewedAt": "2026-10-30T04:04:07.713432Z",
      "updatedAt": "2026-10-30T04:04:07.714099Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 4,
  "totalPages": 1
}
```

### 254. D1: slots (rejected listings don't use one)

`GET /api/v1/dealer/listings/usage`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "inUse": 3,
  "limit": 10
}
```

### 255. D1: open the rejected plot

`GET /api/v1/dealer/listings/6`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 6,
  "status": "rejected",
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "locality": {
    "id": 157,
    "name": "Sohna Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotWidthFt": 45,
    "plotLengthFt": 50
  },
  "coverPhoto": {
    "id": 7,
    "order": 0,
    "status": "failed",
    "width": null,
    "height": null,
    "failureReason": "This file isn't a JPEG photo.",
    "urls": null
  },
  "photos": [
    {
      "id": 7,
      "order": 0,
      "status": "failed",
      "width": null,
      "height": null,
      "failureReason": "This file isn't a JPEG photo.",
      "urls": null
    },
    {
      "id": 8,
      "order": 1,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/large.jpg"
      }
    },
    {
      "id": 9,
      "order": 2,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/large.jpg"
      }
    },
    {
      "id": 10,
      "order": 3,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/large.jpg"
      }
    }
  ],
  "rejectionReason": "The first photo couldn't be opened. Please replace it with a real photo of the plot.",
  "submittedAt": "2026-10-30T03:46:59.325803Z",
  "reviewedAt": "2026-10-30T04:05:35.105002Z",
  "updatedAt": "2026-10-30T04:05:35.105103Z"
}
```

### 256. D1: upload links for 1 photos (plot-4.jpg)

`POST /api/v1/dealer/photos/upload-links`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "files": [
    {
      "contentType": "image/jpeg",
      "sizeBytes": 8263
    }
  ]
}
```

Response:

```json
{
  "uploads": [
    {
      "uploadKey": "uploads/4/64dae150-ccaa-4ae2-900c-80eadaa14156.jpg",
      "uploadUrl": "http://localhost:9000/propzen-local-photos/uploads/4/64dae150-ccaa-4ae2-900c-80eadaa14156.jpg?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Date=20261030T040535Z&X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost&X-Amz-Credential=propzen-local%2F20261030%2Fap-south-1%2Fs3%2Faws4_request&X-Amz-Expires=300&X-Amz-Signature=2c5b06bde23622cfa4e23da083d4b005f79c93235c750b16ffdc4bc4c7306591",
      "method": "PUT",
      "headers": {
        "Content-Type": "image/jpeg"
      },
      "expiresAt": "2026-10-30T04:10:35.149877Z"
    }
  ]
}
```

### 257. D1's browser: upload plot-4.jpg straight to S3 (MinIO)

`PUT http://localhost:9000/propzen-local-photos/uploads/4/64dae150-ccaa-4ae2-900c-80eadaa14156.jpg?X-Amz-Algorithm=…&X-Amz-Signature=…(signed link, shortened)`: expected **200**, got **200** ✅ (1 ms)

Request:

```json
{
  "bytes": 8263,
  "headers": {
    "Content-Type": "image/jpeg"
  }
}
```

Response:

```json
{
  "contentType": null,
  "bytes": 0
}
```

### 258. D1: fix and resubmit the plot (failed photo replaced by a new one, as the cover)

`PUT /api/v1/dealer/listings/6`: expected **200**, got **200** ✅ (41 ms)

_Back to pending_review: the old reason is cleared and it rejoins the queue. It needs a free slot again._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "localityId": 157,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotWidthFt": 45,
    "plotLengthFt": 50
  },
  "photos": [
    {
      "uploadKey": "uploads/4/64dae150-ccaa-4ae2-900c-80eadaa14156.jpg"
    },
    {
      "id": 8
    },
    {
      "id": 9
    },
    {
      "id": 10
    }
  ]
}
```

Response:

```json
{
  "id": 6,
  "status": "pending_review",
  "purpose": "sale",
  "propertyType": "plot",
  "title": "250 sq yd plot near Sohna Road, gated",
  "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
  "locality": {
    "id": 157,
    "name": "Sohna Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 9800000,
  "areaSqft": 2250,
  "latitude": 28.387,
  "longitude": 77.054,
  "details": {
    "plotWidthFt": 45,
    "plotLengthFt": 50
  },
  "coverPhoto": {
    "id": 21,
    "order": 0,
    "status": "processing",
    "width": null,
    "height": null,
    "failureReason": null,
    "urls": null
  },
  "photos": [
    {
      "id": 21,
      "order": 0,
      "status": "processing",
      "width": null,
      "height": null,
      "failureReason": null,
      "urls": null
    },
    {
      "id": 8,
      "order": 1,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/large.jpg"
      }
    },
    {
      "id": 9,
      "order": 2,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/large.jpg"
      }
    },
    {
      "id": 10,
      "order": 3,
      "status": "ready",
      "width": 2000,
      "height": 1500,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T04:05:35.180900Z",
  "updatedAt": "2026-10-30T04:05:35.181060Z"
}
```

### 259. Admin: approve the resubmitted plot

`POST /api/v1/admin/listings/6/approve`: expected **200**, got **200** ✅ (15 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "listing": {
    "id": 6,
    "status": "active",
    "purpose": "sale",
    "propertyType": "plot",
    "title": "250 sq yd plot near Sohna Road, gated",
    "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
    "locality": {
      "id": 157,
      "name": "Sohna Road"
    },
    "city": {
      "id": 2,
      "name": "Gurugram"
    },
    "addressLine": null,
    "price": 9800000,
    "areaSqft": 2250,
    "latitude": 28.387,
    "longitude": 77.054,
    "details": {
      "plotWidthFt": 45,
      "plotLengthFt": 50
    },
    "coverPhoto": {
      "id": 21,
      "order": 0,
      "status": "ready",
      "width": 640,
      "height": 480,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/large.jpg"
      }
    },
    "photos": [
      {
        "id": 21,
        "order": 0,
        "status": "ready",
        "width": 640,
        "height": 480,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/large.jpg"
        }
      },
      {
        "id": 8,
        "order": 1,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/62f5f396-00f5-4144-a880-03f7eb708ca4/large.jpg"
        }
      },
      {
        "id": 9,
        "order": 2,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/343a6a1a-7afc-4c2d-acf9-bc1144598150/large.jpg"
        }
      },
      {
        "id": 10,
        "order": 3,
        "status": "ready",
        "width": 2000,
        "height": 1500,
        "failureReason": null,
        "urls": {
          "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/thumb.jpg",
          "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/medium.jpg",
          "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/5e033e76-4048-490b-ae0f-b76dc2ee8cff/large.jpg"
        }
      }
    ],
    "submittedAt": "2026-10-30T04:05:35.180900Z",
    "reviewedAt": "2026-10-30T04:05:35.730126Z",
    "publishedAt": "2026-10-30T04:05:35.730126Z",
    "updatedAt": "2026-10-30T04:05:35.730428Z"
  },
  "reviewedBy": 1,
  "dealer": {
    "dealerId": 4,
    "fullName": "Ravi Kumar",
    "companyName": "Kumar Realty",
    "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
    "phone": "+919876500201",
    "email": "ravi@kumarrealty-demo.in",
    "dealerStatus": "approved",
    "listingsByStatus": {
      "pending_review": 1,
      "active": 3,
      "rejected": 3
    }
  }
}
```

### 260. D1: pause the live apartment

`POST /api/v1/dealer/listings/5/pause`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "id": 5,
  "status": "paused",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 3,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
    }
  },
  "photos": [
    {
      "id": 3,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
      }
    },
    {
      "id": 1,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/large.jpg"
      }
    },
    {
      "id": 2,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/large.jpg"
      }
    },
    {
      "id": 4,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/large.jpg"
      }
    },
    {
      "id": 6,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:46:57.638853Z",
  "reviewedAt": "2026-10-30T04:05:35.091064Z",
  "publishedAt": "2026-10-30T04:05:35.091064Z",
  "pausedAt": "2026-10-30T04:05:35.744811Z",
  "updatedAt": "2026-10-30T04:05:35.745395Z"
}
```

### 261. D1: pause it again

`POST /api/v1/dealer/listings/5/pause`: expected **409**, got **409** ✅ (4 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "A listing that is paused can't be paused.",
  "instance": "/api/v1/dealer/listings/5/pause",
  "status": "paused",
  "title": "Conflict",
  "code": "listing_status_change_not_allowed"
}
```

### 262. D1: resume it

`POST /api/v1/dealer/listings/5/resume`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "id": 5,
  "status": "active",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 3,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
    }
  },
  "photos": [
    {
      "id": 3,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
      }
    },
    {
      "id": 1,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/large.jpg"
      }
    },
    {
      "id": 2,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/large.jpg"
      }
    },
    {
      "id": 4,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/large.jpg"
      }
    },
    {
      "id": 6,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:46:57.638853Z",
  "reviewedAt": "2026-10-30T04:05:35.091064Z",
  "publishedAt": "2026-10-30T04:05:35.091064Z",
  "updatedAt": "2026-10-30T04:05:35.756612Z"
}
```

### 263. D1: editing a live listing isn't possible yet

`PUT /api/v1/dealer/listings/5`: expected **409**, got **409** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "purpose": "sale",
  "propertyType": "plot",
  "title": "Anything at all here",
  "description": "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx",
  "localityId": 1,
  "price": 1,
  "areaSqft": 1,
  "latitude": 28.4,
  "longitude": 77.1,
  "details": {},
  "photos": []
}
```

Response:

```json
{
  "detail": "Only listings waiting for review, or not approved, can be edited for now.",
  "instance": "/api/v1/dealer/listings/5",
  "status": 409,
  "title": "Conflict",
  "code": "listing_not_editable"
}
```

### 264. D1: mark the apartment sold

`POST /api/v1/dealer/listings/5/sold`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "id": 5,
  "status": "sold",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 3,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
    }
  },
  "photos": [
    {
      "id": 3,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/db3bc0ce-5a2c-4c73-bb53-b07f89a8ae1e/large.jpg"
      }
    },
    {
      "id": 1,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/51828fc9-a1b2-47d4-ad7b-3a3162c72bdb/large.jpg"
      }
    },
    {
      "id": 2,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/6e9d81c4-0709-4997-83cc-144f1a7b290e/large.jpg"
      }
    },
    {
      "id": 4,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/a04778c3-06ed-4b7d-8647-8479d94976b9/large.jpg"
      }
    },
    {
      "id": 6,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/014c77a4-e5ba-495a-a14b-7f7bb8f8be47/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:46:57.638853Z",
  "reviewedAt": "2026-10-30T04:05:35.091064Z",
  "publishedAt": "2026-10-30T04:05:35.091064Z",
  "soldAt": "2026-10-30T04:05:35.766886Z",
  "updatedAt": "2026-10-30T04:05:35.767010Z"
}
```

### 265. D1: resume a sold listing

`POST /api/v1/dealer/listings/5/resume`: expected **409**, got **409** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "A listing that is sold can't be resumed.",
  "instance": "/api/v1/dealer/listings/5/resume",
  "status": "sold",
  "title": "Conflict",
  "code": "listing_status_change_not_allowed"
}
```

### 266. D1: slots after selling

`GET /api/v1/dealer/listings/usage`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "inUse": 3,
  "limit": 10
}
```

### 267. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 268. D2: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (22 ms)

Request:

```json
{
  "identifier": "meera@iyerhomes-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "LGnD-34Gk1-8…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 269. D2: try to pause D1's plot

`POST /api/v1/dealer/listings/6/pause`: expected **404**, got **404** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "No such listing.",
  "instance": "/api/v1/dealer/listings/6/pause",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 270. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 271. Admin: D1's listings that are live

`POST /api/v1/admin/listings/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "dealerId": 4,
  "status": [
    "active"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "listing": {
        "id": 7,
        "status": "active",
        "purpose": "sale",
        "propertyType": "apartment",
        "title": "3 BHK with golf course view, DLF The Crest",
        "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
        "locality": {
          "id": 155,
          "name": "Golf Course Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 52500000,
        "areaSqft": 2350,
        "latitude": 28.4489,
        "longitude": 77.1012,
        "details": {
          "bhk": 3,
          "floor": 21,
          "facing": "north_east",
          "bathrooms": 4,
          "furnishing": "semi",
          "totalFloors": 35,
          "parkingSpots": 2
        },
        "coverPhoto": {
          "id": 13,
          "order": 0,
          "status": "ready",
          "width": 2400,
          "height": 1600,
          "failureReason": null,
          "urls": {
            "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
            "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
            "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
          }
        },
        "submittedAt": "2026-10-30T03:47:46.905546Z",
        "reviewedAt": "2026-10-30T04:04:07.733356Z",
        "publishedAt": "2026-10-30T04:04:07.733356Z",
        "updatedAt": "2026-10-30T04:04:07.733516Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      },
      "reviewedBy": 1
    },
    {
      "listing": {
        "id": 6,
        "status": "active",
        "purpose": "sale",
        "propertyType": "plot",
        "title": "250 sq yd plot near Sohna Road, gated",
        "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
        "locality": {
          "id": 157,
          "name": "Sohna Road"
        },
        "city": {
          "id": 2,
          "name": "Gurugram"
        },
        "addressLine": null,
        "price": 9800000,
        "areaSqft": 2250,
        "latitude": 28.387,
        "longitude": 77.054,
        "details": {
          "plotWidthFt": 45,
          "plotLengthFt": 50
        },
        "coverPhoto": {
          "id": 21,
          "order": 0,
          "status": "ready",
          "width": 640,
          "height": 480,
          "failureReason": null,
          "urls": {
            "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
            "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg",
            "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/large.jpg"
          }
        },
        "submittedAt": "2026-10-30T04:05:35.180900Z",
        "reviewedAt": "2026-10-30T04:05:35.730126Z",
        "publishedAt": "2026-10-30T04:05:35.730126Z",
        "updatedAt": "2026-10-30T04:05:35.730428Z"
      },
      "dealer": {
        "dealerId": 4,
        "fullName": "Ravi Kumar",
        "companyName": "Kumar Realty",
        "reraNumber": "PRM/KA/RERA/1251/309/AG/180503/001234",
        "phone": "+919876500201",
        "email": "ravi@kumarrealty-demo.in",
        "dealerStatus": "approved"
      },
      "reviewedBy": 1
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 272. Admin: a dealer's token can't open admin endpoints

`POST /api/v1/admin/listings/search`: expected **401**, got **401** ✅ (1 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 273. Admin: log out

`POST /api/v1/admin/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 16. Customer search (public, no login)

Anyone can search live listings and open their pages without logging in. Only active listings and ready photos are shown, and dealers appear by name and company only. Local data is small: D1's apartment (listing 7) and plot (listing 6) in Gurugram are live from section 15; everything else is waiting, rejected or sold.

### 274. Cities

`GET /api/v1/cities`: expected **200**, got **200** ✅ (72 ms)

Response:

```json
[
  {
    "id": 7,
    "code": "DEL",
    "name": "Delhi",
    "stateCode": "DL",
    "stateName": "Delhi"
  },
  {
    "id": 1,
    "code": "FBD",
    "name": "Faridabad",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 4,
    "code": "GZB",
    "name": "Ghaziabad",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 5,
    "code": "GNO",
    "name": "Greater Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 2,
    "code": "GGN",
    "name": "Gurugram",
    "stateCode": "HR",
    "stateName": "Haryana"
  },
  {
    "id": 3,
    "code": "MRT",
    "name": "Meerut",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  },
  {
    "id": 6,
    "code": "NOI",
    "name": "Noida",
    "stateCode": "UP",
    "stateName": "Uttar Pradesh"
  }
]
```

### 275. Gurugram localities matching 'sohna road'

`GET /api/v1/localities/suggest?cityId=2&q=sohna%20road`: expected **200**, got **200** ✅ (24 ms)

Response:

```json
[
  {
    "id": 157,
    "name": "Sohna Road"
  }
]
```

### 276. Buy in Gurugram (newest first)

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (85 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale"
}
```

Response:

```json
{
  "items": [
    {
      "id": 6,
      "title": "250 sq yd plot near Sohna Road, gated",
      "purpose": "sale",
      "propertyType": "plot",
      "price": 9800000,
      "areaSqft": 2250,
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg"
      },
      "photoCount": 4,
      "latitude": 28.387,
      "longitude": 77.054,
      "publishedAt": "2026-10-30T04:05:35.730126Z",
      "dealerCompany": "Kumar Realty"
    },
    {
      "id": 7,
      "title": "3 BHK with golf course view, DLF The Crest",
      "purpose": "sale",
      "propertyType": "apartment",
      "price": 52500000,
      "areaSqft": 2350,
      "bhk": 3,
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg"
      },
      "photoCount": 5,
      "latitude": 28.4489,
      "longitude": 77.1012,
      "publishedAt": "2026-10-30T04:04:07.733356Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 2,
  "next": null,
  "limitReached": false
}
```

### 277. Buy in Gurugram: plots on Sohna Road

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (11 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "localityIds": [
    157
  ],
  "propertyTypes": [
    "plot"
  ]
}
```

Response:

```json
{
  "items": [
    {
      "id": 6,
      "title": "250 sq yd plot near Sohna Road, gated",
      "purpose": "sale",
      "propertyType": "plot",
      "price": 9800000,
      "areaSqft": 2250,
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg"
      },
      "photoCount": 4,
      "latitude": 28.387,
      "longitude": 77.054,
      "publishedAt": "2026-10-30T04:05:35.730126Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 1,
  "next": null,
  "limitReached": false
}
```

### 278. Buy in Gurugram: 3 BHK under 6 crore, cheapest first

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (9 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "bhk": [
    3
  ],
  "priceMax": 60000000,
  "sort": "priceLow"
}
```

Response:

```json
{
  "items": [
    {
      "id": 7,
      "title": "3 BHK with golf course view, DLF The Crest",
      "purpose": "sale",
      "propertyType": "apartment",
      "price": 52500000,
      "areaSqft": 2350,
      "bhk": 3,
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg"
      },
      "photoCount": 5,
      "latitude": 28.4489,
      "longitude": 77.1012,
      "publishedAt": "2026-10-30T04:04:07.733356Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 1,
  "next": null,
  "limitReached": false
}
```

### 279. Buy in Gurugram, one result per page

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (9 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "size": 1
}
```

Response:

```json
{
  "items": [
    {
      "id": 6,
      "title": "250 sq yd plot near Sohna Road, gated",
      "purpose": "sale",
      "propertyType": "plot",
      "price": 9800000,
      "areaSqft": 2250,
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg"
      },
      "photoCount": 4,
      "latitude": 28.387,
      "longitude": 77.054,
      "publishedAt": "2026-10-30T04:05:35.730126Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 2,
  "next": "eyJzZWFyY2giOiJiOTYyYjVkNDU2ODQwMzJlIiwidmFsdWUiOiIyMDI2LTEwLTMwVDA0OjA1OjM1LjczMDEyNloiLCJpZCI6Niwic2VlbiI6MX0",
  "limitReached": false
}
```

### 280. Load more (the next cursor from the previous answer)

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (8 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "size": 1,
  "cursor": "eyJzZWFyY2giOiJiOTYyYjVkNDU2ODQwMzJlIiwidmFsdWUiOiIyMDI2LTEwLTMwVDA0OjA1OjM1LjczMDEyNloiLCJpZCI6Niwic2VlbiI6MX0"
}
```

Response:

```json
{
  "items": [
    {
      "id": 7,
      "title": "3 BHK with golf course view, DLF The Crest",
      "purpose": "sale",
      "propertyType": "apartment",
      "price": 52500000,
      "areaSqft": 2350,
      "bhk": 3,
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg"
      },
      "photoCount": 5,
      "latitude": 28.4489,
      "longitude": 77.1012,
      "publishedAt": "2026-10-30T04:04:07.733356Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 2,
  "next": null,
  "limitReached": false
}
```

### 281. The same cursor with different filters is refused

`POST /api/v1/listings/search`: expected **400**, got **400** ✅ (6 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "size": 1,
  "sort": "priceHigh",
  "cursor": "eyJzZWFyY2giOiJiOTYyYjVkNDU2ODQwMzJlIiwidmFsdWUiOiIyMDI2LTEwLTMwVDA0OjA1OjM1LjczMDEyNloiLCJpZCI6Niwic2VlbiI6MX0"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/listings/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "cursor": "This \"load more\" link no longer matches the search. Please search again."
  }
}
```

### 282. Search this map area (around Golf Course Road)

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (35 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "bounds": {
    "north": 28.47,
    "south": 28.43,
    "east": 77.12,
    "west": 77.08
  }
}
```

Response:

```json
{
  "items": [
    {
      "id": 7,
      "title": "3 BHK with golf course view, DLF The Crest",
      "purpose": "sale",
      "propertyType": "apartment",
      "price": 52500000,
      "areaSqft": 2350,
      "bhk": 3,
      "locality": {
        "id": 155,
        "name": "Golf Course Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg"
      },
      "photoCount": 5,
      "latitude": 28.4489,
      "longitude": 77.1012,
      "publishedAt": "2026-10-30T04:04:07.733356Z",
      "dealerCompany": "Kumar Realty"
    }
  ],
  "total": 1,
  "next": null,
  "limitReached": false
}
```

### 283. Near me: within 5 km of a point on Sohna Road, nearest first

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (29 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "near": {
    "latitude": 28.4,
    "longitude": 77.05,
    "radiusKm": 5
  },
  "sort": "nearest"
}
```

Response:

```json
{
  "items": [
    {
      "id": 6,
      "title": "250 sq yd plot near Sohna Road, gated",
      "purpose": "sale",
      "propertyType": "plot",
      "price": 9800000,
      "areaSqft": 2250,
      "locality": {
        "id": 157,
        "name": "Sohna Road"
      },
      "city": {
        "id": 2,
        "name": "Gurugram"
      },
      "coverPhoto": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/medium.jpg"
      },
      "photoCount": 4,
      "latitude": 28.387,
      "longitude": 77.054,
      "publishedAt": "2026-10-30T04:05:35.730126Z",
      "dealerCompany": "Kumar Realty",
      "distanceKm": 1.5
    }
  ],
  "total": 1,
  "next": null,
  "limitReached": false
}
```

### 284. Rent in Noida (nothing live there yet)

`POST /api/v1/listings/search`: expected **200**, got **200** ✅ (4 ms)

Request:

```json
{
  "cityId": 6,
  "purpose": "rent"
}
```

Response:

```json
{
  "items": [],
  "total": 0,
  "next": null,
  "limitReached": false
}
```

### 285. A search with mistakes

`POST /api/v1/listings/search`: expected **400**, got **400** ✅ (3 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "lease",
  "priceMin": 50000,
  "priceMax": 1000,
  "bhk": [
    9
  ]
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/listings/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "purpose": "Purpose must be sale or rent.",
    "bhk[0]": "BHK must be 1 to 5."
  }
}
```

### 286. Sorting by nearest without a location

`POST /api/v1/listings/search`: expected **400**, got **400** ✅ (3 ms)

Request:

```json
{
  "cityId": 2,
  "purpose": "sale",
  "sort": "nearest"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/listings/search",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "sort": "Sorting by nearest needs a \"near\" location."
  }
}
```

### 287. Open live listing 7 (ready photos, dealer name and company only)

`GET /api/v1/listings/7`: expected **200**, got **200** ✅ (9 ms)

Response:

```json
{
  "id": 7,
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "purpose": "sale",
  "propertyType": "apartment",
  "price": 52500000,
  "areaSqft": 2350,
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "photos": [
    {
      "order": 0,
      "width": 2400,
      "height": 1600,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    },
    {
      "order": 1,
      "width": 4000,
      "height": 3000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
    },
    {
      "order": 2,
      "width": 3000,
      "height": 4000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
    },
    {
      "order": 3,
      "width": 1600,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
    },
    {
      "order": 4,
      "width": 1800,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
    }
  ],
  "dealer": {
    "name": "Ravi Kumar",
    "companyName": "Kumar Realty"
  },
  "publishedAt": "2026-10-30T04:04:07.733356Z"
}
```

### 288. Open it again (served from the cache)

`GET /api/v1/listings/7`: expected **200**, got **200** ✅ (1 ms)

Response:

```json
{
  "id": 7,
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "purpose": "sale",
  "propertyType": "apartment",
  "price": 52500000,
  "areaSqft": 2350,
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "photos": [
    {
      "order": 0,
      "width": 2400,
      "height": 1600,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    },
    {
      "order": 1,
      "width": 4000,
      "height": 3000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
    },
    {
      "order": 2,
      "width": 3000,
      "height": 4000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
    },
    {
      "order": 3,
      "width": 1600,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
    },
    {
      "order": 4,
      "width": 1800,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
    }
  ],
  "dealer": {
    "name": "Ravi Kumar",
    "companyName": "Kumar Realty"
  },
  "publishedAt": "2026-10-30T04:04:07.733356Z"
}
```

### 289. Open listing 5 (sold): not found

`GET /api/v1/listings/5`: expected **404**, got **404** ✅ (2 ms)

Response:

```json
{
  "detail": "This listing isn't available.",
  "instance": "/api/v1/listings/5",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 290. Open listing 3 (waiting for review): not found

`GET /api/v1/listings/3`: expected **404**, got **404** ✅ (2 ms)

Response:

```json
{
  "detail": "This listing isn't available.",
  "instance": "/api/v1/listings/3",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 291. D1: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (65 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "2-fu8fgW7oHc…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 292. D1: pause listing 7

`POST /api/v1/dealer/listings/7/pause`: expected **200**, got **200** ✅ (21 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "id": 7,
  "status": "paused",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 13,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    }
  },
  "photos": [
    {
      "id": 13,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
      }
    },
    {
      "id": 11,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
      }
    },
    {
      "id": 12,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
      }
    },
    {
      "id": 14,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
      }
    },
    {
      "id": 16,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "reviewedAt": "2026-10-30T04:04:07.733356Z",
  "publishedAt": "2026-10-30T04:04:07.733356Z",
  "pausedAt": "2026-10-30T04:30:10.219434Z",
  "updatedAt": "2026-10-30T04:30:10.220630Z"
}
```

### 293. Customer: listing 7 is gone at once (its cached page was cleared)

`GET /api/v1/listings/7`: expected **404**, got **404** ✅ (2 ms)

Response:

```json
{
  "detail": "This listing isn't available.",
  "instance": "/api/v1/listings/7",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 294. D1: resume listing 7

`POST /api/v1/dealer/listings/7/resume`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "id": 7,
  "status": "active",
  "purpose": "sale",
  "propertyType": "apartment",
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "addressLine": null,
  "price": 52500000,
  "areaSqft": 2350,
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "coverPhoto": {
    "id": 13,
    "order": 0,
    "status": "ready",
    "width": 2400,
    "height": 1600,
    "failureReason": null,
    "urls": {
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    }
  },
  "photos": [
    {
      "id": 13,
      "order": 0,
      "status": "ready",
      "width": 2400,
      "height": 1600,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
      }
    },
    {
      "id": 11,
      "order": 1,
      "status": "ready",
      "width": 4000,
      "height": 3000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
      }
    },
    {
      "id": 12,
      "order": 2,
      "status": "ready",
      "width": 3000,
      "height": 4000,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
      }
    },
    {
      "id": 14,
      "order": 3,
      "status": "ready",
      "width": 1600,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
      }
    },
    {
      "id": 16,
      "order": 4,
      "status": "ready",
      "width": 1800,
      "height": 1200,
      "failureReason": null,
      "urls": {
        "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
        "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
        "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
      }
    }
  ],
  "submittedAt": "2026-10-30T03:47:46.905546Z",
  "reviewedAt": "2026-10-30T04:04:07.733356Z",
  "publishedAt": "2026-10-30T04:04:07.733356Z",
  "updatedAt": "2026-10-30T04:30:10.234249Z"
}
```

### 295. Customer: listing 7 is back

`GET /api/v1/listings/7`: expected **200**, got **200** ✅ (5 ms)

Response:

```json
{
  "id": 7,
  "title": "3 BHK with golf course view, DLF The Crest",
  "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
  "purpose": "sale",
  "propertyType": "apartment",
  "price": 52500000,
  "areaSqft": 2350,
  "locality": {
    "id": 155,
    "name": "Golf Course Road"
  },
  "city": {
    "id": 2,
    "name": "Gurugram"
  },
  "latitude": 28.4489,
  "longitude": 77.1012,
  "details": {
    "bhk": 3,
    "floor": 21,
    "facing": "north_east",
    "bathrooms": 4,
    "furnishing": "semi",
    "totalFloors": 35,
    "parkingSpots": 2
  },
  "photos": [
    {
      "order": 0,
      "width": 2400,
      "height": 1600,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/large.jpg"
    },
    {
      "order": 1,
      "width": 4000,
      "height": 3000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/4f9bec2c-91e0-4d2c-be0e-452002b1a244/large.jpg"
    },
    {
      "order": 2,
      "width": 3000,
      "height": 4000,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/cbfe294b-a55a-40b5-95ae-9e78470fe157/large.jpg"
    },
    {
      "order": 3,
      "width": 1600,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/756d4cdf-493a-4aee-96a3-7340db1e899c/large.jpg"
    },
    {
      "order": 4,
      "width": 1800,
      "height": 1200,
      "thumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/thumb.jpg",
      "medium": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/medium.jpg",
      "large": "http://localhost:9000/propzen-local-photos/dealers/4/photos/2fac01dc-7b8a-4d58-8817-1addfd8fe992/large.jpg"
    }
  ],
  "dealer": {
    "name": "Ravi Kumar",
    "companyName": "Kumar Realty"
  },
  "publishedAt": "2026-10-30T04:04:07.733356Z"
}
```

### 296. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## 17. Leads: customers contact dealers

A logged-in customer contacts the dealer of a live listing. The customer must agree to share their name, phone and email with that dealer; they never see the dealer's contacts. The dealer is told by SMS (the fake sender's line is listed at the end of this file) and sees the lead in their inbox. Listings 6 and 7 (D1's) are live.

### 297. C1 (customer): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (37 ms)

Request:

```json
{
  "identifier": "asha.rao@propzen-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "JBm8ez3Ea3qd…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 1,
    "fullName": "Asha Rao",
    "roles": [
      "customer"
    ]
  }
}
```

### 298. C1: contact the dealer without agreeing to share contact details

`POST /api/v1/listings/7/leads`: expected **400**, got **400** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "81e18717-61d1-4069-8e3a-b7ccc2dadebb",
  "message": "Is this still available?"
}
```

Response:

```json
{
  "detail": "Some details need fixing.",
  "instance": "/api/v1/listings/7/leads",
  "status": 400,
  "title": "Bad Request",
  "code": "validation_failed",
  "errors": {
    "shareContact": "Please agree to share your contact details with the dealer."
  }
}
```

### 299. C1: contact the dealer of listing 7

`POST /api/v1/listings/7/leads`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "81e18717-61d1-4069-8e3a-b7ccc2dadebb",
  "message": "Is this still available? I can visit on Saturday morning.",
  "shareContact": true
}
```

Response:

```json
{
  "leadId": 3,
  "listingId": 7,
  "alreadyContacted": false,
  "sentAt": "2026-10-30T04:45:02.309749Z",
  "message": "Your enquiry was sent. The dealer will contact you soon."
}
```

### 300. C1: the same tap arrives again (network retry): same enquiry

`POST /api/v1/listings/7/leads`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "81e18717-61d1-4069-8e3a-b7ccc2dadebb",
  "message": "Is this still available? I can visit on Saturday morning.",
  "shareContact": true
}
```

Response:

```json
{
  "leadId": 3,
  "listingId": 7,
  "alreadyContacted": false,
  "sentAt": "2026-10-30T04:45:02.309749Z",
  "message": "Your enquiry was sent. The dealer will contact you soon."
}
```

### 301. C1: a new enquiry about the same listing within 7 days

`POST /api/v1/listings/7/leads`: expected **200**, got **200** ✅ (3 ms)

_Returns the earlier enquiry; the dealer isn't messaged again._

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "dbe4339b-4279-406c-ad36-eaddaa262f0f",
  "message": "Any update?",
  "shareContact": true
}
```

Response:

```json
{
  "leadId": 3,
  "listingId": 7,
  "alreadyContacted": true,
  "sentAt": "2026-10-30T04:45:02.309749Z",
  "message": "You already contacted this dealer about this listing recently. They'll get back to you."
}
```

### 302. C1: contact the dealer of listing 6, no message

`POST /api/v1/listings/6/leads`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "bade5771-4e0b-4e8a-832b-2c0311808414",
  "shareContact": true
}
```

Response:

```json
{
  "leadId": 4,
  "listingId": 6,
  "alreadyContacted": false,
  "sentAt": "2026-10-30T04:45:02.325669Z",
  "message": "Your enquiry was sent. The dealer will contact you soon."
}
```

### 303. C1: listing 5 is sold

`POST /api/v1/listings/5/leads`: expected **404**, got **404** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "97001994-a61f-437a-84aa-71ae41bad22b",
  "shareContact": true
}
```

Response:

```json
{
  "detail": "No such listing.",
  "instance": "/api/v1/listings/5/leads",
  "status": 404,
  "title": "Not Found",
  "code": "listing_not_found"
}
```

### 304. C1: my enquiries (dealer's name and company, no contacts)

`POST /api/v1/customer/leads/search`: expected **200**, got **200** ✅ (13 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [
    {
      "id": 4,
      "listing": {
        "id": 6,
        "title": "250 sq yd plot near Sohna Road, gated",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg"
      },
      "dealer": {
        "name": "Ravi Kumar",
        "companyName": "Kumar Realty"
      },
      "sentAt": "2026-10-30T04:45:02.325669Z",
      "delivered": true
    },
    {
      "id": 3,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "dealer": {
        "name": "Ravi Kumar",
        "companyName": "Kumar Realty"
      },
      "message": "Is this still available? I can visit on Saturday morning.",
      "sentAt": "2026-10-30T04:45:02.309749Z",
      "delivered": true
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 305. C1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (6 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 306. C2 (customer): log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (36 ms)

Request:

```json
{
  "identifier": "rahul.verma@propzen-demo.in",
  "password": "Rahul new pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "TAid2gbU-3wr…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 2,
    "fullName": "Rahul Verma",
    "roles": [
      "customer"
    ]
  }
}
```

### 307. C2: contact the dealer of listing 7

`POST /api/v1/listings/7/leads`: expected **200**, got **200** ✅ (8 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "bbb2e731-8e86-47c1-a02a-f6f7bdfc3c73",
  "message": "What is the maintenance charge?",
  "shareContact": true
}
```

Response:

```json
{
  "leadId": 5,
  "listingId": 7,
  "alreadyContacted": false,
  "sentAt": "2026-10-30T04:45:02.924875Z",
  "message": "Your enquiry was sent. The dealer will contact you soon."
}
```

### 308. C2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 309. Anyone (not logged in): contact a dealer

`POST /api/v1/listings/7/leads`: expected **401**, got **401** ✅ (2 ms)

Request:

```json
{
  "requestId": "ca6e14ad-218f-4828-8534-9bb075ad20e5",
  "shareContact": true
}
```

Response:

```json
{
  "detail": "Please log in to continue.",
  "status": 401,
  "title": "Unauthorized",
  "code": "unauthenticated"
}
```

### 310. D1: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (26 ms)

Request:

```json
{
  "identifier": "ravi@kumarrealty-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "xn-P2VY2O91i…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 4,
    "fullName": "Ravi Kumar",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 311. D1: dealers can't send enquiries

`POST /api/v1/listings/6/leads`: expected **403**, got **403** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "requestId": "6b6ced61-4347-4e26-bc34-1864863a909f",
  "shareContact": true
}
```

Response:

```json
{
  "detail": "You don't have access to this.",
  "status": 403,
  "title": "Forbidden",
  "code": "forbidden"
}
```

### 312. D1: inbox badge

`GET /api/v1/dealer/leads/summary`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "total": 3,
  "unseen": 3
}
```

### 313. D1: inbox, newest first (customers' names, phones and emails)

`POST /api/v1/dealer/leads/search`: expected **200**, got **200** ✅ (9 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [
    {
      "id": 5,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "customer": {
        "name": "Rahul Verma",
        "phone": "+919876500102",
        "email": "rahul.verma@propzen-demo.in"
      },
      "message": "What is the maintenance charge?",
      "receivedAt": "2026-10-30T04:45:02.924875Z"
    },
    {
      "id": 4,
      "listing": {
        "id": 6,
        "title": "250 sq yd plot near Sohna Road, gated",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg"
      },
      "customer": {
        "name": "Asha Rao",
        "phone": "+919876500101",
        "email": "asha.rao@propzen-demo.in"
      },
      "receivedAt": "2026-10-30T04:45:02.325669Z"
    },
    {
      "id": 3,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "customer": {
        "name": "Asha Rao",
        "phone": "+919876500101",
        "email": "asha.rao@propzen-demo.in"
      },
      "message": "Is this still available? I can visit on Saturday morning.",
      "receivedAt": "2026-10-30T04:45:02.309749Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 3,
  "totalPages": 1
}
```

### 314. D1: only leads for listing 7

`POST /api/v1/dealer/leads/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "listingId": 7
}
```

Response:

```json
{
  "items": [
    {
      "id": 5,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "customer": {
        "name": "Rahul Verma",
        "phone": "+919876500102",
        "email": "rahul.verma@propzen-demo.in"
      },
      "message": "What is the maintenance charge?",
      "receivedAt": "2026-10-30T04:45:02.924875Z"
    },
    {
      "id": 3,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "customer": {
        "name": "Asha Rao",
        "phone": "+919876500101",
        "email": "asha.rao@propzen-demo.in"
      },
      "message": "Is this still available? I can visit on Saturday morning.",
      "receivedAt": "2026-10-30T04:45:02.309749Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 315. D1: open the oldest lead (marks it seen)

`GET /api/v1/dealer/leads/3`: expected **200**, got **200** ✅ (7 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "id": 3,
  "listing": {
    "id": 7,
    "title": "3 BHK with golf course view, DLF The Crest",
    "live": true,
    "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
  },
  "customer": {
    "name": "Asha Rao",
    "phone": "+919876500101",
    "email": "asha.rao@propzen-demo.in"
  },
  "message": "Is this still available? I can visit on Saturday morning.",
  "receivedAt": "2026-10-30T04:45:02.309749Z",
  "seenAt": "2026-10-30T04:45:02.988390Z"
}
```

### 316. D1: unseen leads only

`POST /api/v1/dealer/leads/search`: expected **200**, got **200** ✅ (5 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{
  "unseenOnly": true
}
```

Response:

```json
{
  "items": [
    {
      "id": 5,
      "listing": {
        "id": 7,
        "title": "3 BHK with golf course view, DLF The Crest",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/d1411557-0d95-4316-9dc5-fbe50bf1e01b/thumb.jpg"
      },
      "customer": {
        "name": "Rahul Verma",
        "phone": "+919876500102",
        "email": "rahul.verma@propzen-demo.in"
      },
      "message": "What is the maintenance charge?",
      "receivedAt": "2026-10-30T04:45:02.924875Z"
    },
    {
      "id": 4,
      "listing": {
        "id": 6,
        "title": "250 sq yd plot near Sohna Road, gated",
        "live": true,
        "coverThumb": "http://localhost:9000/propzen-local-photos/dealers/4/photos/1ab661d9-7a40-4226-a179-4dab57cb8773/thumb.jpg"
      },
      "customer": {
        "name": "Asha Rao",
        "phone": "+919876500101",
        "email": "asha.rao@propzen-demo.in"
      },
      "receivedAt": "2026-10-30T04:45:02.325669Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 2,
  "totalPages": 1
}
```

### 317. D1: inbox badge after opening one

`GET /api/v1/dealer/leads/summary`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "total": 3,
  "unseen": 2
}
```

### 318. D1: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_

### 319. D2: log in

`POST /api/v1/auth/login/password`: expected **200**, got **200** ✅ (20 ms)

Request:

```json
{
  "identifier": "meera@iyerhomes-demo.in",
  "password": "Demo pass 2026"
}
```

Response:

```json
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJI…(masked)",
  "accessTokenExpiresIn": 3600,
  "refreshToken": "-I6bmzZg1n4V…(masked)",
  "refreshTokenExpiresIn": 2592000,
  "account": {
    "accountId": 5,
    "fullName": "Meera Iyer",
    "roles": [
      "dealer"
    ],
    "dealerStatus": "approved"
  }
}
```

### 320. D2: open one of D1's leads

`GET /api/v1/dealer/leads/5`: expected **404**, got **404** ✅ (3 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response:

```json
{
  "detail": "No such lead.",
  "instance": "/api/v1/dealer/leads/5",
  "status": 404,
  "title": "Not Found",
  "code": "lead_not_found"
}
```

### 321. D2: own inbox (empty)

`POST /api/v1/dealer/leads/search`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Request:

```json
{}
```

Response:

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalItems": 0,
  "totalPages": 0
}
```

### 322. D2: log out

`POST /api/v1/auth/logout`: expected **200**, got **200** ✅ (2 ms)

Header: `Authorization: Bearer eyJhbGciOiJI…(masked)`

Response: _(empty body)_


## Dealer decision alerts sent

Logged by the fake SMS sender after the admin's decisions (delivered through the queue):

```
c.p.n.internal.sms.LoggingSmsSender      : [FAKE SMS, not sent] to +919876500203: Your Propzen dealer profile wasn't approved: RERA number BAD-RERA-00001 not found on the state RERA website. Log in to update your details and resubmit.
c.p.n.internal.sms.LoggingSmsSender      : [FAKE SMS, not sent] to +919876500201: Your Propzen dealer profile has been approved. You can now post listings.
c.p.n.internal.sms.LoggingSmsSender      : [FAKE SMS, not sent] to +919876500202: Your Propzen dealer profile has been approved. You can now post listings.
```


## Listing decision alerts sent

Logged by the fake SMS sender after the admin's listing decisions in section 15, including its first, interrupted attempt. These were recorded before a wording fix: a reason ending in a full stop no longer produces ".." in the SMS.

```
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "Semi-furnished 3 BHK near Golf Course Road" wasn't approved: Please add at least 4 clear photos of the flat.. Log in to fix it and resubmit.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "3 BHK with golf course view, DLF The Crest" is approved and now live.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "250 sq yd plot near Sohna Road, gated" wasn't approved: The first photo couldn't be opened. Please replace it with a real photo of the plot.. Log in to fix it and resubmit.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "Independent 2nd floor, 4 BHK in DLF Phase 4" wasn't approved: Please add at least 4 clear photos of the flat.. Log in to fix it and resubmit.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "3 BHK with golf course view, DLF The Crest" is approved and now live.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "250 sq yd plot near Sohna Road, gated" wasn't approved: The first photo couldn't be opened. Please replace it with a real photo of the plot.. Log in to fix it and resubmit.
[FAKE SMS, not sent] to +919876500201: Your Propzen listing "250 sq yd plot near Sohna Road, gated" is approved and now live.
```


## New enquiry alerts sent

Logged by the fake SMS sender when leads were delivered to the dealer (section 17):

```
[FAKE SMS, not sent] to +919876500201: New enquiry for "3 BHK with golf course view, DLF The Crest" from Asha Rao, +919876500101. Log in to Propzen for details.
[FAKE SMS, not sent] to +919876500201: New enquiry for "250 sq yd plot near Sohna Road, gated" from Asha Rao, +919876500101. Log in to Propzen for details.
[FAKE SMS, not sent] to +919876500201: New enquiry for "3 BHK with golf course view, DLF The Crest" from Rahul Verma, +919876500102. Log in to Propzen for details.
```
