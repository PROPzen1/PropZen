"""Records one clean, current run of every Propzen API for the frontend guide.

Runs against an app started on a fresh database (propzen_docs). Writes frontend-flow.json: every call with its request,
the actor whose token it used, the status and the response. Tokens are masked in the output.
"""
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.request
import uuid

BASE = "http://localhost:8080"
LOG = pathlib.Path(sys.argv[1])
PHOTOS = pathlib.Path(sys.argv[2])
OUT = pathlib.Path(sys.argv[3])

sections, current, counter = [], None, 0
tokens, refresh = {}, {}


def section(key, title, intro):
    global current
    current = {"key": key, "title": title, "intro": intro, "calls": []}
    sections.append(current)


def mask(value):
    if isinstance(value, dict):
        return {k: (v[:12] + "…" if k in ("accessToken", "refreshToken") and isinstance(v, str) else mask(v)) for k, v in value.items()}
    if isinstance(value, list):
        return [mask(v) for v in value]
    return value


def record(entry):
    global counter
    counter += 1
    entry["n"] = counter
    current["calls"].append(entry)
    ok = entry["status"] == entry["expected"]
    print(f"{counter:3} {'PASS' if ok else 'FAIL'} {entry['method']:4} {entry['path'][:90]} -> {entry['status']} (expected {entry['expected']})", flush=True)
    if not ok:
        raise SystemExit(f"Unexpected status: {json.dumps(entry.get('response'))[:400]}")


def call(title, method, path, body=None, actor=None, expect=200, note="", body_vars=None):
    headers = {"Content-Type": "application/json", "User-Agent": "propzen-frontend-guide/1.0"}
    if actor:
        headers["Authorization"] = "Bearer " + tokens[actor]
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            status, raw, resp_headers = response.status, response.read(), dict(response.headers)
    except urllib.error.HTTPError as e:
        status, raw, resp_headers = e.code, e.read(), dict(e.headers)
    parsed = json.loads(raw) if raw else None
    shown_body = mask(body)
    if body_vars:  # e.g. refresh tokens shown as shell variables in the curl
        shown_body = {**shown_body, **body_vars}
    record({"kind": "api", "title": title, "method": method, "path": path, "actor": actor, "body": shown_body,
            "expected": expect, "status": status, "retryAfter": resp_headers.get("Retry-After"), "response": mask(parsed), "note": note})
    return parsed


def s3(title, method, url, data=None, headers=None, expect=200, note="", file_name=None):
    request = urllib.request.Request(url, data=data, method=method, headers=headers or {})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            status, body, resp_headers = response.status, response.read(), dict(response.headers)
    except urllib.error.HTTPError as e:
        status, body, resp_headers = e.code, e.read(), dict(e.headers)
    shown = url.split("?")[0]
    summary = {"contentType": resp_headers.get("Content-Type"), "bytes": len(body)}
    if status == 200 and body[:3] == b"\xff\xd8\xff":
        summary["imageSize"] = jpeg_size(body)
        summary["cacheControl"] = resp_headers.get("Cache-Control")
    elif body and status != 200:
        summary["error"] = re.sub(r"\s+", " ", body.decode(errors="replace"))[:160]
    record({"kind": "s3", "title": title, "method": method, "path": shown, "signed": "?" in url, "file": file_name,
            "headers": headers or {}, "expected": expect, "status": status, "response": summary, "note": note})


def jpeg_size(data):
    i = 2
    while i < len(data):
        marker, length = data[i + 1], int.from_bytes(data[i + 2:i + 4], "big")
        if marker in (0xC0, 0xC1, 0xC2):
            return f"{int.from_bytes(data[i + 7:i + 9], 'big')} x {int.from_bytes(data[i + 5:i + 7], 'big')}"
        i += 2 + length
    return None


def code_for(destination, word, since, channel="sms"):
    deadline = time.time() + 25
    while time.time() < deadline:
        text = LOG.read_bytes()[since:].decode(errors="replace")
        if channel == "sms":
            match = re.search(re.escape(f"[FAKE SMS, not sent] to {destination}: ") + r"(\d{6}) is your Propzen " + re.escape(word) + " code", text)
        else:
            start = text.find(f"[FAKE EMAIL, not sent] to {destination} | Your Propzen {word} code")
            match = re.search(r"Your Propzen " + re.escape(word) + r" code is (\d{6})", text[start:]) if start >= 0 else None
        if match:
            return match.group(1)
        time.sleep(0.3)
    raise SystemExit(f"No {word} code for {destination}")


def pos():
    return LOG.stat().st_size


def keep(actor, auth):
    tokens[actor] = auth["accessToken"]
    refresh[actor] = auth["refreshToken"]


def upload(actor, names):
    files = [(PHOTOS / name).read_bytes() for name in names]
    links = call(f"{actor}: get upload links for {len(names)} photos", "POST", "/api/v1/dealer/photos/upload-links",
                 {"files": [{"contentType": "image/jpeg", "sizeBytes": len(f)} for f in files]}, actor=actor)
    for name, data, link in zip(names, files, links["uploads"]):
        s3(f"{actor}'s browser: upload {name} straight to storage", "PUT", link["uploadUrl"], data, link["headers"], file_name=name)
    return [link["uploadKey"] for link in links["uploads"]]


def wait_photos(listing_id, actor):
    deadline = time.time() + 40
    while time.time() < deadline:
        req = urllib.request.Request(f"{BASE}/api/v1/dealer/listings/{listing_id}", headers={"Authorization": "Bearer " + tokens[actor]})
        with urllib.request.urlopen(req, timeout=30) as response:
            if all(p["status"] != "processing" for p in json.loads(response.read())["photos"]):
                return
        time.sleep(0.5)
    raise SystemExit("photos still processing")


PASSWORD = "Demo pass 2026"

# ---------------------------------------------------------------------------------------------------------------------
section("reference", "Reference data for forms",
        "Public, no login. Load these when a form opens: the current Terms and Privacy versions (their ids are sent with "
        "sign-up), countries with dialling codes for the phone field, launch cities, and locality suggestions as the user types.")
policies = call("Current Terms and Privacy versions", "GET", "/api/v1/policies/current")
policy_ids = [p["id"] for p in policies]
call("Countries with dialling codes", "GET", "/api/v1/countries")
cities = call("Cities", "GET", "/api/v1/cities")
ggn = [c for c in cities if c["code"] == "GGN"][0]["id"]
noida = [c for c in cities if c["code"] == "NOI"][0]["id"]
call("Locality suggestions while typing 'golf' in Gurugram", "GET", f"/api/v1/localities/suggest?cityId={ggn}&q=golf")
golf = call("Locality suggestions for 'golf course road'", "GET", f"/api/v1/localities/suggest?cityId={ggn}&q=golf%20course%20road")[0]["id"]
sohna = call("Locality suggestions for 'sohna road'", "GET", f"/api/v1/localities/suggest?cityId={ggn}&q=sohna%20road")[0]["id"]
call("Typos are tolerated: 'sohan rd'", "GET", f"/api/v1/localities/suggest?cityId={ggn}&q=sohan%20rd")

# ---------------------------------------------------------------------------------------------------------------------
section("customer-signup", "Customer sign-up, login and tokens",
        "Sign-up is two steps: submit the form (a 6-digit code is sent by SMS to Indian numbers, by email otherwise), then "
        "verify the code. Verifying creates the account and logs the user in. Keep both tokens: send the access token as "
        "`Authorization: Bearer …` (it lasts 1 hour); when a call returns 401, use the refresh token once to get a new pair "
        "(refresh tokens rotate: always keep the newest one).")
call("Sign-up form with mistakes (every problem is reported at once)", "POST", "/api/v1/auth/signup/customer",
     {"fullName": "", "email": "not-an-email", "mobile": "12345", "mobileCountryCode": "IN", "password": "short", "acceptedPolicyIds": []}, expect=400)
since = pos()
started = call("C1 (Asha Rao) submits the customer sign-up form", "POST", "/api/v1/auth/signup/customer",
               {"fullName": "Asha Rao", "email": "asha.rao@propzen-demo.in", "mobile": "98765 00101", "mobileCountryCode": "IN",
                "password": PASSWORD, "acceptedPolicyIds": policy_ids})
code = code_for("+919876500101", "sign-up", since)
call("Asking for a new code too soon", "POST", "/api/v1/auth/signup/resend", {"signupId": started["signupId"]}, expect=429,
     note="Wait retryAfterSeconds (also in the Retry-After header) before offering 'Resend code'.")
call("A wrong code", "POST", "/api/v1/auth/signup/verify", {"signupId": started["signupId"], "code": "000000"}, expect=400)
auth = call("The right code: account created and logged in", "POST", "/api/v1/auth/signup/verify", {"signupId": started["signupId"], "code": code})
keep("C1", auth)
call("Who am I", "GET", "/api/v1/me", actor="C1")
new_pair = call("Refresh the tokens (send the refresh token)", "POST", "/api/v1/auth/refresh", {"refreshToken": refresh["C1"]},
                body_vars={"refreshToken": "$C1_REFRESH"}, note="Returns a new access token and a NEW refresh token; the old refresh token stops working.")
keep("C1", new_pair)
call("Log out (ends this session)", "POST", "/api/v1/auth/logout", actor="C1")
call("Log in with a wrong password", "POST", "/api/v1/auth/login/password",
     {"identifier": "98765 00101", "mobileCountryCode": "IN", "password": "not my password"}, expect=401)
keep("C1", call("Log in with phone number and password", "POST", "/api/v1/auth/login/password",
                {"identifier": "98765 00101", "mobileCountryCode": "IN", "password": PASSWORD}))
since = pos()
c3 = call("C3 (Fatima Khan, UAE number) signs up: the code goes by email", "POST", "/api/v1/auth/signup/customer",
          {"fullName": "Fatima Khan", "email": "fatima.khan@propzen-demo.in", "mobile": "050 123 4567", "mobileCountryCode": "AE",
           "password": PASSWORD, "acceptedPolicyIds": policy_ids})
keep("C3", call("C3 enters the code from her email", "POST", "/api/v1/auth/signup/verify",
                {"signupId": c3["signupId"], "code": code_for("fatima.khan@propzen-demo.in", "sign-up", since, "email")}))
since = pos()
c2 = call("C2 (Rahul Verma) signs up", "POST", "/api/v1/auth/signup/customer",
          {"fullName": "Rahul Verma", "email": "rahul.verma@propzen-demo.in", "mobile": "9876500102", "mobileCountryCode": "IN",
           "password": PASSWORD, "acceptedPolicyIds": policy_ids})
keep("C2", call("C2 enters the code", "POST", "/api/v1/auth/signup/verify",
                {"signupId": c2["signupId"], "code": code_for("+919876500102", "sign-up", since)}))
call("An email that already has an account can't sign up again", "POST", "/api/v1/auth/signup/customer",
     {"fullName": "Asha R", "email": "asha.rao@propzen-demo.in", "mobile": "9876500999", "mobileCountryCode": "IN",
      "password": PASSWORD, "acceptedPolicyIds": policy_ids}, expect=409)

# ---------------------------------------------------------------------------------------------------------------------
section("password-reset", "Forgot password",
        "Never reveals whether an account exists: unknown emails get the same answer and no code. Completing the reset logs "
        "the user in and ends every other session.")
since = pos()
reset = call("C2 starts a reset with his email", "POST", "/api/v1/auth/password-reset/start", {"identifier": "rahul.verma@propzen-demo.in"})
call("An unknown email gets the same answer (no code is sent)", "POST", "/api/v1/auth/password-reset/start", {"identifier": "nobody@propzen-demo.in"})
call("Asking for a new code too soon", "POST", "/api/v1/auth/password-reset/resend", {"resetId": reset["resetId"]}, expect=429)
keep("C2", call("Code and new password (logged in)", "POST", "/api/v1/auth/password-reset/complete",
                {"resetId": reset["resetId"], "code": code_for("+919876500102", "password reset", since), "newPassword": "Rahul new pass 2026"}))
call("The old password no longer works", "POST", "/api/v1/auth/login/password",
     {"identifier": "rahul.verma@propzen-demo.in", "password": PASSWORD}, expect=401)

# ---------------------------------------------------------------------------------------------------------------------
section("customer-profile", "Customer profile",
        "Customers can change their name, residence country, preferred city and budget. Email and phone can never be "
        "changed. PUT always sends the whole form.")
call("C3: my profile", "GET", "/api/v1/customer/profile", actor="C3")
call("C3: save residence (UAE), preferred city and budget", "PUT", "/api/v1/customer/profile",
     {"fullName": "Fatima Khan", "residenceCountry": "AE", "preferredCityId": ggn, "budgetMin": 7500000, "budgetMax": 12000000}, actor="C3")
call("C1: a name is required", "PUT", "/api/v1/customer/profile", {"fullName": ""}, actor="C1", expect=400)
call("C1: save a preferred city and budget", "PUT", "/api/v1/customer/profile",
     {"fullName": "Asha Rao", "preferredCityId": ggn, "budgetMin": 20000, "budgetMax": 60000}, actor="C1")

# ---------------------------------------------------------------------------------------------------------------------
section("dealer-signup", "Dealer sign-up and waiting for approval",
        "Dealers sign up on their own form (company name optional, RERA number required) and can log in at once, but can't "
        "act as dealers (no listings, no photos, no plan) until an admin approves them. `GET /me` shows `dealerStatus`.")
for key, name, email, mobile, company, rera in [
        ("D1", "Ravi Kumar", "ravi@kumarrealty-demo.in", "9876500201", "Kumar Realty", "PRM/KA/RERA/1251/309/AG/180503/001234"),
        ("D2", "Meera Iyer", "meera@iyerhomes-demo.in", "9876500202", "Iyer Homes", "A51900012345"),
        ("D3", "Sunil Shah", "sunil.shah@propzen-demo.in", "9876500203", None, "BAD-RERA-00001")]:
    since = pos()
    body = {"fullName": name, "email": email, "mobile": mobile, "mobileCountryCode": "IN", "password": PASSWORD,
            "acceptedPolicyIds": policy_ids, "reraNumber": rera}
    if company:
        body["companyName"] = company
    started = call(f"{key} ({name}) submits the dealer sign-up form", "POST", "/api/v1/auth/signup/dealer", body)
    keep(key, call(f"{key} enters the code", "POST", "/api/v1/auth/signup/verify",
                   {"signupId": started["signupId"], "code": code_for("+91" + mobile, "sign-up", since)}))
call("D1: who am I (dealer, waiting for review)", "GET", "/api/v1/me", actor="D1")
call("D1: my dealer profile", "GET", "/api/v1/dealer/profile", actor="D1")
call("D1: no plan until approved", "GET", "/api/v1/dealer/plan", actor="D1", expect=404)
call("D1: no upload links until approved", "POST", "/api/v1/dealer/photos/upload-links",
     {"files": [{"contentType": "image/jpeg", "sizeBytes": 100000}]}, actor="D1", expect=403)
call("C1: customers can't use dealer endpoints", "GET", "/api/v1/dealer/profile", actor="C1", expect=403)

# ---------------------------------------------------------------------------------------------------------------------
section("admin", "Admin: login and dealer review",
        "Admins are separate from customers and dealers: own endpoints under /api/v1/admin, own tokens. Login is email and "
        "password, then a code by SMS. Sessions end 12 hours after login. The first admin is created by a server command "
        "and sets a password with an SMS code.")
since = pos()
started = call("Admin: start setting a password", "POST", "/api/v1/admin/auth/password/start", {"email": "admin@propzen-demo.in"})
call("Admin: asking for a new code too soon", "POST", "/api/v1/admin/auth/password/resend", {"resetId": started["resetId"]}, expect=429)
call("Admin: SMS code and the new password", "POST", "/api/v1/admin/auth/password/complete",
     {"resetId": started["resetId"], "code": code_for("+919876500001", "password reset", since), "newPassword": "Admin demo pass 2026"})
call("Admin: wrong password", "POST", "/api/v1/admin/auth/login", {"email": "admin@propzen-demo.in", "password": "wrong"}, expect=401)
since = pos()
login = call("Admin: log in step 1, email and password", "POST", "/api/v1/admin/auth/login",
             {"email": "admin@propzen-demo.in", "password": "Admin demo pass 2026"})
call("Admin: asking for a new login code too soon", "POST", "/api/v1/admin/auth/login/resend", {"loginId": login["loginId"]}, expect=429)
keep("Admin", call("Admin: log in step 2, the SMS code", "POST", "/api/v1/admin/auth/login/verify",
                   {"loginId": login["loginId"], "code": code_for("+919876500001", "login", since)}))
keep("Admin", call("Admin: refresh the tokens", "POST", "/api/v1/admin/auth/refresh", {"refreshToken": refresh["Admin"]},
                   body_vars={"refreshToken": "$ADMIN_REFRESH"}))
call("Admin: who am I", "GET", "/api/v1/admin/me", actor="Admin")
pending = call("Admin: dealers waiting for review (oldest first)", "GET", "/api/v1/admin/dealers/pending", actor="Admin")
ids = {d["email"]: d["dealerId"] for d in pending}
d1_id, d2_id, d3_id = ids["ravi@kumarrealty-demo.in"], ids["meera@iyerhomes-demo.in"], ids["sunil.shah@propzen-demo.in"]
call("Admin: one dealer's application", "GET", f"/api/v1/admin/dealers/{d1_id}", actor="Admin")
call("Admin: approve D1 (the Free plan starts)", "POST", f"/api/v1/admin/dealers/{d1_id}/approve", {}, actor="Admin")
call("Admin: approve D2", "POST", f"/api/v1/admin/dealers/{d2_id}/approve", {}, actor="Admin")
call("Admin: rejecting needs a reason", "POST", f"/api/v1/admin/dealers/{d3_id}/reject", {"reason": ""}, actor="Admin", expect=400)
call("Admin: reject D3 with a reason", "POST", f"/api/v1/admin/dealers/{d3_id}/reject",
     {"reason": "The RERA number doesn't match any registration. Please check and resubmit."}, actor="Admin")
call("Admin: a decision is made once", "POST", f"/api/v1/admin/dealers/{d1_id}/approve", {}, actor="Admin", expect=409)
call("D3: sees the rejection and its reason", "GET", "/api/v1/dealer/profile", actor="D3")
call("D3: fixes the details (back to waiting for review)", "PUT", "/api/v1/dealer/profile",
     {"fullName": "Sunil Shah", "companyName": "Shah Properties", "reraNumber": "P52100045678"}, actor="D3")
call("D1: approved details are locked", "PUT", "/api/v1/dealer/profile",
     {"fullName": "Ravi Kumar", "companyName": "Kumar Realty Pvt Ltd", "reraNumber": "A51900099999"}, actor="D1", expect=409)
call("D1: my plan", "GET", "/api/v1/dealer/plan", actor="D1")

section("admin-lists", "Admin: customer and dealer lists",
        "Dashboard lists take filters in the body (all optional) and return pages with totals. Suspended and deleted "
        "accounts are hidden unless the status filter asks for them.")
customers = call("Customers: no filters", "POST", "/api/v1/admin/customers/search", {}, actor="Admin")
c3_id = [c["customerId"] for c in customers["items"] if c["email"] == "fatima.khan@propzen-demo.in"][0]
call("Customers: search by name, newest first, page size 2", "POST", "/api/v1/admin/customers/search",
     {"search": "rao", "sort": "newest", "size": 2}, actor="Admin")
call("Customers: NRIs only", "POST", "/api/v1/admin/customers/search", {"residency": "nri"}, actor="Admin")
call("One customer", "GET", f"/api/v1/admin/customers/{c3_id}", actor="Admin")
call("Dealers: waiting for review", "POST", "/api/v1/admin/dealers/search", {"dealerStatus": ["pending_review"]}, actor="Admin")
call("Dealers: search by company", "POST", "/api/v1/admin/dealers/search", {"search": "kumar"}, actor="Admin")
call("Dealers: a bad filter", "POST", "/api/v1/admin/dealers/search", {"dealerStatus": ["maybe"]}, actor="Admin", expect=400)

# ---------------------------------------------------------------------------------------------------------------------
section("photos-and-listings", "Dealer: photos and posting listings",
        "Photos go straight from the browser to storage (S3; locally MinIO, a stand-in). 1) Ask for upload links with each "
        "file's type and exact size. 2) PUT each file to its `uploadUrl` with exactly the given headers. 3) Submit the "
        "listing with the `uploadKey`s in order (the first is the cover); 4 to 15 JPEGs up to 10 MB. There are no drafts: "
        "a listing is created waiting for review. Type-specific fields go in `details`.")
call("D1: slots used on the Free plan", "GET", "/api/v1/dealer/listings/usage", actor="D1")
call("D1: upload links refuse PNG for now", "POST", "/api/v1/dealer/photos/upload-links",
     {"files": [{"contentType": "image/png", "sizeBytes": 120000}]}, actor="D1", expect=400)
apartment_keys = upload("D1", ["living-room.jpg", "bedroom.jpg", "kitchen.jpg", "balcony.jpg", "view.jpg"])
apartment = {
    "purpose": "sale", "propertyType": "apartment", "title": "3 BHK with golf course view, DLF The Crest",
    "description": "Corner 3 BHK on a high floor with a wraparound balcony, modular kitchen and two covered parkings.",
    "localityId": golf, "addressLine": "Tower C, DLF The Crest", "price": 52500000, "areaSqft": 2350, "latitude": 28.4489, "longitude": 77.1012,
    "details": {"bhk": 3, "bathrooms": 4, "furnishing": "semi", "floor": 21, "totalFloors": 35, "parkingSpots": 2, "facing": "north_east"}}
call("D1: a form with several mistakes (all reported together)", "POST", "/api/v1/dealer/listings", {
    "purpose": "sale", "propertyType": "apartment", "title": "3 BHK flat", "description": "Nice flat.",
    "localityId": golf, "price": 8500000, "areaSqft": 1650, "latitude": 77.1, "longitude": 28.4,
    "details": {"bathrooms": 2, "furnishing": "luxury", "floor": 20, "totalFloors": 12}, "photos": [{"uploadKey": apartment_keys[0]}]},
    actor="D1", expect=400)
posted_apartment = call("D1: post the apartment with 5 photos", "POST", "/api/v1/dealer/listings",
                        {**apartment, "photos": [{"uploadKey": k} for k in apartment_keys]}, actor="D1",
                        note="Photos start as 'processing'; a background worker makes thumb/medium/large versions within seconds.")
rental_keys = upload("D1", ["rental-living.jpg", "rental-bedroom.jpg", "rental-kitchen.jpg", "rental-balcony.jpg"])
rental = {
    "purpose": "rent", "propertyType": "apartment", "title": "Semi-furnished 2 BHK near Golf Course Road",
    "description": "Bright 2 BHK with power backup, a clubhouse and metro station within walking distance.",
    "localityId": golf, "price": 48000, "areaSqft": 1250, "latitude": 28.4421, "longitude": 77.1003,
    "details": {"bhk": 2, "bathrooms": 2, "furnishing": "semi", "floor": 7, "totalFloors": 18, "securityDeposit": 96000,
                "maintenancePerMonth": 4000, "availableFrom": "2026-12-01"}}
posted_rental = call("D1: post a rental (rent per month; deposit and maintenance in details)", "POST", "/api/v1/dealer/listings",
                     {**rental, "photos": [{"uploadKey": k} for k in rental_keys]}, actor="D1")
plot_keys = upload("D1", ["plot-1.jpg", "plot-2.jpg", "plot-3.jpg", "plot-4.jpg"])
plot = {"purpose": "sale", "propertyType": "plot", "title": "250 sq yd plot near Sohna Road, gated",
        "description": "Freehold plot in a gated township with wide roads, a park and 24x7 security.",
        "localityId": sohna, "price": 9800000, "areaSqft": 2250, "latitude": 28.3870, "longitude": 77.0540,
        "details": {"plotLengthFt": 50, "plotWidthFt": 45, "cornerPlot": True}}
posted_plot = call("D1: post a plot (no BHK; plot size in details)", "POST", "/api/v1/dealer/listings",
                   {**plot, "photos": [{"uploadKey": k} for k in plot_keys]}, actor="D1")
office_files = ["not-a-photo.jpg", "office-desks.jpg", "office-cabin.jpg", "office-meeting.jpg"]
office_keys = upload("D2", office_files)
office = {"purpose": "rent", "propertyType": "commercial_office", "title": "Furnished office, 40 seats, Golf Course Road",
          "description": "Plug-and-play office with 40 workstations, two cabins, a meeting room and a pantry.",
          "localityId": golf, "price": 260000, "areaSqft": 3200, "latitude": 28.4500, "longitude": 77.0990,
          "details": {"furnishing": "fully", "floor": 9, "totalFloors": 14, "parkingSpots": 6, "securityDeposit": 1560000}}
posted_office = call("D2: post an office whose first 'photo' is really a text file", "POST", "/api/v1/dealer/listings",
                     {**office, "photos": [{"uploadKey": k} for k in office_keys]}, actor="D2",
                     note="Storage only knows a JPEG-labelled file of that size arrived; the worker looks inside and marks it failed.")
call("D2: using one of D1's uploads is refused", "POST", "/api/v1/dealer/listings",
     {**office, "photos": [{"uploadKey": k} for k in office_keys[1:]] + [{"uploadKey": apartment_keys[0]}]}, actor="D2", expect=400)
for listing_id, actor in [(posted_apartment["id"], "D1"), (posted_rental["id"], "D1"), (posted_plot["id"], "D1"), (posted_office["id"], "D2")]:
    wait_photos(listing_id, actor)
listing = call("D1: the apartment after photo processing", "GET", f"/api/v1/dealer/listings/{posted_apartment['id']}", actor="D1")
cover = listing["photos"][0]
s3("Anyone: the cover's thumb (public)", "GET", cover["urls"]["thumb"])
s3("Anyone: the cover's large version (public)", "GET", cover["urls"]["large"])
call("D1: edit while waiting for review (whole form; photos reordered, one removed)", "PUT", f"/api/v1/dealer/listings/{posted_apartment['id']}",
     {**apartment, "price": 51500000, "photos": [{"id": p["id"]} for p in [listing["photos"][2], listing["photos"][0], listing["photos"][1], listing["photos"][3]]]},
     actor="D1")
call("D1: my listings, newest first", "POST", "/api/v1/dealer/listings/search", {}, actor="D1")
call("D1: my listings for sale, most expensive first", "POST", "/api/v1/dealer/listings/search", {"purpose": "sale", "sort": "priceHigh"}, actor="D1")
call("D1: slots used", "GET", "/api/v1/dealer/listings/usage", actor="D1")
call("D2: someone else's listing looks like it doesn't exist", "GET", f"/api/v1/dealer/listings/{posted_apartment['id']}", actor="D2", expect=404)

# ---------------------------------------------------------------------------------------------------------------------
section("listing-review", "Admin: listing review",
        "Every listing waits for an admin. Approving needs at least 4 usable photos (failed ones are hidden). Rejecting needs a "
        "reason; the dealer is told by SMS and can fix and resubmit with PUT.")
call("Admin: the review queue (oldest first)", "POST", "/api/v1/admin/listings/search", {}, actor="Admin")
call("Admin: open the apartment (all photos, dealer details)", "GET", f"/api/v1/admin/listings/{posted_apartment['id']}", actor="Admin")
for lid in (posted_apartment["id"], posted_rental["id"], posted_plot["id"]):
    call("Admin: approve a D1 listing", "POST", f"/api/v1/admin/listings/{lid}/approve", {}, actor="Admin")
call("Admin: approve the office with only 3 usable photos", "POST", f"/api/v1/admin/listings/{posted_office['id']}/approve", {},
     actor="Admin", expect=409)
call("Admin: reject the office so D2 can replace the photo", "POST", f"/api/v1/admin/listings/{posted_office['id']}/reject",
     {"reason": "The first photo couldn't be opened. Please replace it with a real photo of the office."}, actor="Admin")
call("Admin: already decided", "POST", f"/api/v1/admin/listings/{posted_office['id']}/approve", {}, actor="Admin", expect=409)
rejected = call("D2: sees the rejection reason", "GET", f"/api/v1/dealer/listings/{posted_office['id']}", actor="D2")
replacement = upload("D2", ["office-reception.jpg"])
call("D2: fixes and resubmits (new cover photo; ready photos kept by id)", "PUT", f"/api/v1/dealer/listings/{posted_office['id']}",
     {**office, "photos": [{"uploadKey": replacement[0]}] + [{"id": p["id"]} for p in rejected["photos"] if p["status"] == "ready"]}, actor="D2")
wait_photos(posted_office["id"], "D2")
call("Admin: approve the resubmitted office", "POST", f"/api/v1/admin/listings/{posted_office['id']}/approve", {}, actor="Admin")

section("lifecycle", "Dealer: pause, resume, sold",
        "A live listing can be paused (hidden, keeps its slot), resumed, or marked sold (or rented), which is final and frees "
        "the slot. Live listings can't be edited yet.")
call("D1: pause the rental", "POST", f"/api/v1/dealer/listings/{posted_rental['id']}/pause", {}, actor="D1")
call("D1: pause it again", "POST", f"/api/v1/dealer/listings/{posted_rental['id']}/pause", {}, actor="D1", expect=409)
call("D1: resume it", "POST", f"/api/v1/dealer/listings/{posted_rental['id']}/resume", {}, actor="D1")
call("D1: editing a live listing isn't possible yet", "PUT", f"/api/v1/dealer/listings/{posted_rental['id']}",
     {**rental, "photos": []}, actor="D1", expect=409)
sold = call("D1: post another rental, then mark it rented", "POST", "/api/v1/dealer/listings",
            {**rental, "title": "1 BHK studio near the metro, Golf Course Road", "price": 26000, "details": {"bhk": 1, "bathrooms": 1},
             "photos": [{"uploadKey": k} for k in upload("D1", ["studio-room.jpg", "studio-kitchen.jpg", "studio-bath.jpg", "studio-view.jpg"])]}, actor="D1")
wait_photos(sold["id"], "D1")
call("Admin: approve it", "POST", f"/api/v1/admin/listings/{sold['id']}/approve", {}, actor="Admin")
call("D1: mark it sold (rented)", "POST", f"/api/v1/dealer/listings/{sold['id']}/sold", {}, actor="D1")
call("D1: slots used after selling one", "GET", "/api/v1/dealer/listings/usage", actor="D1")

# ---------------------------------------------------------------------------------------------------------------------
section("search", "Public search and listing pages",
        "No login. City and purpose are required; everything else is optional. Results are light cards with the cover "
        "photo; for more, send `next` back as `cursor` (\"load more\"). Listing pages show ready photos and the dealer's "
        "name and company only. Anything not live (waiting, rejected, paused, sold) is 404.")
call("Buy in Gurugram (newest first)", "POST", "/api/v1/listings/search", {"cityId": ggn, "purpose": "sale"})
call("Rent in Gurugram: apartments, 2 BHK, up to ₹50,000", "POST", "/api/v1/listings/search",
     {"cityId": ggn, "purpose": "rent", "propertyTypes": ["apartment"], "bhk": [2], "priceMax": 50000})
first = call("Buy in Gurugram, one per page", "POST", "/api/v1/listings/search", {"cityId": ggn, "purpose": "sale", "size": 1})
call("Load more (cursor from the previous answer)", "POST", "/api/v1/listings/search",
     {"cityId": ggn, "purpose": "sale", "size": 1, "cursor": first["next"]})
call("Cheapest first", "POST", "/api/v1/listings/search", {"cityId": ggn, "purpose": "sale", "sort": "priceLow"})
call("This map area", "POST", "/api/v1/listings/search",
     {"cityId": ggn, "purpose": "sale", "bounds": {"north": 28.47, "south": 28.43, "east": 77.12, "west": 77.08}})
call("Near me: 5 km around a point, nearest first", "POST", "/api/v1/listings/search",
     {"cityId": ggn, "purpose": "sale", "near": {"latitude": 28.40, "longitude": 77.05, "radiusKm": 5}, "sort": "nearest"})
call("Plots on Sohna Road", "POST", "/api/v1/listings/search", {"cityId": ggn, "purpose": "sale", "localityIds": [sohna], "propertyTypes": ["plot"]})
call("Rent in Noida (nothing yet)", "POST", "/api/v1/listings/search", {"cityId": noida, "purpose": "rent"})
call("A search with mistakes", "POST", "/api/v1/listings/search", {"cityId": ggn, "purpose": "lease", "bhk": [9]}, expect=400)
call("A listing page", "GET", f"/api/v1/listings/{posted_apartment['id']}")
call("A rented listing is not found", "GET", f"/api/v1/listings/{sold['id']}", expect=404)

# ---------------------------------------------------------------------------------------------------------------------
section("leads", "Enquiries (leads)",
        "A logged-in customer contacts the dealer of a live listing. They must agree to share their name, phone and email with "
        "that dealer (`shareContact: true`). The app makes a `requestId` once per tap (for example a UUID): sending it again "
        "returns the same enquiry. A second enquiry about the same listing within 7 days returns the first. The customer never "
        "sees the dealer's phone; the dealer gets an SMS and sees the customer's details in their inbox.")
tap = str(uuid.uuid4())
call("C1: without agreeing to share contact details", "POST", f"/api/v1/listings/{posted_apartment['id']}/leads",
     {"requestId": tap, "message": "Is this still available?"}, actor="C1", expect=400)
call("C1: contact the dealer", "POST", f"/api/v1/listings/{posted_apartment['id']}/leads",
     {"requestId": tap, "message": "Is this still available? I can visit on Saturday morning.", "shareContact": True}, actor="C1")
call("C1: the same tap again (network retry): same enquiry", "POST", f"/api/v1/listings/{posted_apartment['id']}/leads",
     {"requestId": tap, "message": "Is this still available? I can visit on Saturday morning.", "shareContact": True}, actor="C1")
call("C1: asking again within 7 days returns the first enquiry", "POST", f"/api/v1/listings/{posted_apartment['id']}/leads",
     {"requestId": str(uuid.uuid4()), "message": "Any update?", "shareContact": True}, actor="C1")
call("C2: contact the dealer of the rental", "POST", f"/api/v1/listings/{posted_rental['id']}/leads",
     {"requestId": str(uuid.uuid4()), "message": "What is the maintenance charge?", "shareContact": True}, actor="C2")
call("C2: a rented listing can't be contacted", "POST", f"/api/v1/listings/{sold['id']}/leads",
     {"requestId": str(uuid.uuid4()), "shareContact": True}, actor="C2", expect=404)
call("D1: dealers can't send enquiries", "POST", f"/api/v1/listings/{posted_office['id']}/leads",
     {"requestId": str(uuid.uuid4()), "shareContact": True}, actor="D1", expect=403)
time.sleep(2)
call("C1: my enquiries", "POST", "/api/v1/customer/leads/search", {}, actor="C1")
call("D1: inbox badge", "GET", "/api/v1/dealer/leads/summary", actor="D1")
inbox = call("D1: inbox, newest first", "POST", "/api/v1/dealer/leads/search", {}, actor="D1")
call("D1: leads for one listing", "POST", "/api/v1/dealer/leads/search", {"listingId": posted_apartment["id"]}, actor="D1")
call("D1: open a lead (marks it seen)", "GET", f"/api/v1/dealer/leads/{inbox['items'][-1]['id']}", actor="D1")
call("D1: unseen only", "POST", "/api/v1/dealer/leads/search", {"unseenOnly": True}, actor="D1")
call("D2: another dealer's lead is not found", "GET", f"/api/v1/dealer/leads/{inbox['items'][0]['id']}", actor="D2", expect=404)

section("logout", "Logging out",
        "Logging out ends the session on the server; the tokens stop working at once.")
for actor in ("C1", "C2", "C3", "D1", "D2", "D3"):
    call(f"{actor}: log out", "POST", "/api/v1/auth/logout", actor=actor)
call("Admin: log out", "POST", "/api/v1/admin/auth/logout", actor="Admin")
call("A logged-out token is refused", "GET", "/api/v1/me", actor="C1", expect=401)

time.sleep(1)
code_line = re.compile(r"is your Propzen .* code|Your Propzen .* code")
alerts = [line[line.index("[FAKE"):] for line in LOG.read_text(errors="replace").splitlines()
          if ("[FAKE SMS, not sent]" in line or "[FAKE EMAIL, not sent]" in line) and not code_line.search(line)]
OUT.write_text(json.dumps({"recordedAt": time.strftime("%Y-%m-%d %H:%M IST"), "baseUrl": BASE, "sections": sections, "alerts": alerts},
                          indent=1, ensure_ascii=False))
print(f"\n{counter} calls, all as expected.")
