"""Builds the frontend API guide (one HTML page) from frontend-flow.json."""
import html
import json
import re
import sys
from collections import OrderedDict

data = json.load(open(sys.argv[1]))
OUT = sys.argv[2]
calls = [c for s in data["sections"] for c in s["calls"]]

ACTOR_VAR = {"C1": "C1_TOKEN", "C2": "C2_TOKEN", "C3": "C3_TOKEN", "D1": "D1_TOKEN", "D2": "D2_TOKEN", "D3": "D3_TOKEN", "Admin": "ADMIN_TOKEN"}
STATUS_TEXT = {200: "OK", 400: "Bad Request", 401: "Unauthorized", 403: "Forbidden", 404: "Not Found", 409: "Conflict", 429: "Too Many Requests"}

# What each endpoint is for, and who may call it.
ENDPOINTS = OrderedDict([
    ("Reference data", [
        ("GET", "/api/v1/policies/current", "Public", "Current Terms and Privacy versions; send their ids as acceptedPolicyIds at sign-up"),
        ("GET", "/api/v1/countries", "Public", "Countries with dialling codes, for the phone field"),
        ("GET", "/api/v1/cities", "Public", "Launch cities (Delhi NCR)"),
        ("GET", "/api/v1/localities/suggest", "Public", "Locality suggestions as the user types (?cityId=&q=), typo-tolerant"),
    ]),
    ("Sign-up, login and tokens", [
        ("POST", "/api/v1/auth/signup/customer", "Public", "Customer sign-up form; sends a 6-digit code"),
        ("POST", "/api/v1/auth/signup/dealer", "Public", "Dealer sign-up form (company optional, RERA required); sends a code"),
        ("POST", "/api/v1/auth/signup/resend", "Public", "Send the sign-up code again (after resendAfterSeconds)"),
        ("POST", "/api/v1/auth/signup/verify", "Public", "Enter the code: creates the account and logs in (returns tokens)"),
        ("POST", "/api/v1/auth/login/password", "Public", "Log in with phone (plus mobileCountryCode) or email, and password"),
        ("POST", "/api/v1/auth/refresh", "Public", "New token pair from the refresh token (rotates: keep the newest)"),
        ("POST", "/api/v1/auth/logout", "Logged in", "End this session"),
        ("GET", "/api/v1/me", "Logged in", "Who am I: id, name, roles, dealer review status"),
        ("POST", "/api/v1/auth/password-reset/start", "Public", "Forgot password: send a code (same answer for unknown accounts)"),
        ("POST", "/api/v1/auth/password-reset/resend", "Public", "Send the reset code again"),
        ("POST", "/api/v1/auth/password-reset/complete", "Public", "Code and new password: logs in, ends other sessions"),
    ]),
    ("Profiles and plan", [
        ("GET", "/api/v1/customer/profile", "Customer", "My customer profile"),
        ("PUT", "/api/v1/customer/profile", "Customer", "Save name, residence country, preferred city, budget (whole form)"),
        ("GET", "/api/v1/dealer/profile", "Dealer", "My dealer profile and its review status / rejection reason"),
        ("PUT", "/api/v1/dealer/profile", "Dealer", "Save name, company, RERA (whole form); locked once approved"),
        ("GET", "/api/v1/dealer/plan", "Dealer", "My plan (404 until approved)"),
    ]),
    ("Dealer: photos and listings", [
        ("POST", "/api/v1/dealer/photos/upload-links", "Approved dealer", "Upload links for photos (JPEG, exact size, 5 minutes)"),
        ("PUT", "S3 upload URL", "Browser, no token", "Upload one photo straight to storage with the link's URL and headers"),
        ("POST", "/api/v1/dealer/listings", "Approved dealer", "Submit a listing with 4 to 15 photo upload keys; waits for review"),
        ("POST", "/api/v1/dealer/listings/search", "Dealer", "My listings: status, purpose, type, sort, page"),
        ("GET", "/api/v1/dealer/listings/usage", "Dealer", "Slots in use and the plan's limit"),
        ("GET", "/api/v1/dealer/listings/{id}", "Dealer", "One of my listings with all photos"),
        ("PUT", "/api/v1/dealer/listings/{id}", "Dealer", "Edit (whole form) while waiting for review; after a rejection this resubmits"),
        ("POST", "/api/v1/dealer/listings/{id}/pause", "Dealer", "Hide a live listing (keeps its slot)"),
        ("POST", "/api/v1/dealer/listings/{id}/resume", "Dealer", "Put a paused listing back live"),
        ("POST", "/api/v1/dealer/listings/{id}/sold", "Dealer", "Mark sold or rented (final; frees the slot)"),
    ]),
    ("Public search", [
        ("POST", "/api/v1/listings/search", "Public", "Search live listings: filters, map area, near me, sort, load more"),
        ("GET", "/api/v1/listings/{id}", "Public", "A live listing's page (404 for anything not live)"),
        ("GET", "S3 photo URL", "Public", "Photo versions (thumb, medium, large) load straight from storage"),
    ]),
    ("Enquiries (leads)", [
        ("POST", "/api/v1/listings/{id}/leads", "Customer", "Contact the dealer of a live listing (requestId, message, shareContact)"),
        ("POST", "/api/v1/customer/leads/search", "Customer", "My enquiries"),
        ("POST", "/api/v1/dealer/leads/search", "Dealer", "Lead inbox: listing, unseen only, dates, page"),
        ("GET", "/api/v1/dealer/leads/summary", "Dealer", "Total and unseen counts, for a badge"),
        ("GET", "/api/v1/dealer/leads/{id}", "Dealer", "One lead; the first open marks it seen"),
    ]),
    ("Admin", [
        ("POST", "/api/v1/admin/auth/password/start", "Public", "Admin: set or reset the password, step 1 (SMS code)"),
        ("POST", "/api/v1/admin/auth/password/resend", "Public", "Admin: send that code again"),
        ("POST", "/api/v1/admin/auth/password/complete", "Public", "Admin: code and new password"),
        ("POST", "/api/v1/admin/auth/login", "Public", "Admin login step 1: email and password (sends an SMS code)"),
        ("POST", "/api/v1/admin/auth/login/resend", "Public", "Admin: send the login code again"),
        ("POST", "/api/v1/admin/auth/login/verify", "Public", "Admin login step 2: the code (returns admin tokens)"),
        ("POST", "/api/v1/admin/auth/refresh", "Public", "Admin: new token pair from the refresh token"),
        ("POST", "/api/v1/admin/auth/logout", "Admin", "Admin: end this session"),
        ("GET", "/api/v1/admin/me", "Admin", "Who am I (admin)"),
        ("GET", "/api/v1/admin/dealers/pending", "Admin", "Dealers waiting for review, oldest first"),
        ("GET", "/api/v1/admin/dealers/{id}", "Admin", "One dealer's application"),
        ("POST", "/api/v1/admin/dealers/{id}/approve", "Admin", "Approve a dealer (their Free plan starts)"),
        ("POST", "/api/v1/admin/dealers/{id}/reject", "Admin", "Reject a dealer with a reason"),
        ("POST", "/api/v1/admin/dealers/search", "Admin", "Dealer list with filters and pages"),
        ("POST", "/api/v1/admin/customers/search", "Admin", "Customer list with filters and pages"),
        ("GET", "/api/v1/admin/customers/{id}", "Admin", "One customer"),
        ("POST", "/api/v1/admin/listings/search", "Admin", "Listing review queue and listing list with filters"),
        ("GET", "/api/v1/admin/listings/{id}", "Admin", "One listing with all photos and its dealer"),
        ("POST", "/api/v1/admin/listings/{id}/approve", "Admin", "Approve a listing (needs 4 ready photos)"),
        ("POST", "/api/v1/admin/listings/{id}/reject", "Admin", "Reject a listing with a reason"),
    ]),
])


def endpoint_key(call):
    if call["kind"] == "s3":
        return (call["method"], "S3 upload URL" if call["method"] == "PUT" else "S3 photo URL")
    return (call["method"], re.sub(r"/\d+(?=/|$)", "/{id}", call["path"].split("?")[0]))


examples = {}
for c in calls:
    examples.setdefault(endpoint_key(c), []).append(c["n"])
listed = {(m, p) for group in ENDPOINTS.values() for m, p, _, _ in group}
missing = set(examples) - listed
assert not missing, missing


def esc(text):
    return html.escape(str(text), quote=True)


def shell_single(text):
    return "'" + text.replace("'", "'\\''") + "'"


def curl(c):
    if c["kind"] == "s3":
        if c["method"] == "PUT":
            lines = [f'curl -X PUT "$UPLOAD_URL"', *[f'  -H "{k}: {v}"' for k, v in c["headers"].items()], f"  --data-binary @{c['file']}"]
            return " \\\n".join(lines) + "\n# $UPLOAD_URL is uploadUrl from the upload-links response (valid 5 minutes, this file only)"
        return f'curl "{c["path"]}"'
    lines = [f'curl -X {c["method"]} "$BASE{c["path"]}"']
    if c["body"] is not None:
        lines.append('  -H "Content-Type: application/json"')
    if c.get("actor"):
        lines.append(f'  -H "Authorization: Bearer ${ACTOR_VAR[c["actor"]]}"')
    if c["body"] is not None:
        body = json.dumps(c["body"], indent=2, ensure_ascii=False)
        if "$" in body:  # shell variables inside the body: double quotes so they expand
            lines.append('  -d "' + body.replace("\\", "\\\\").replace('"', '\\"') + '"')
        else:
            lines.append("  -d " + shell_single(body))
    return " \\\n".join(lines)


def status_class(code):
    return "ok" if 200 <= code < 300 else ("warn" if code < 500 else "bad")


def method_class(m):
    return m.lower()


def actor_label(c):
    if c["kind"] == "s3":
        return "browser" if c["method"] == "PUT" else "anyone"
    return c["actor"] or "no login"


def render_call(c):
    resp = c["response"]
    if c["kind"] == "s3":
        resp_text = json.dumps(resp, indent=2, ensure_ascii=False)
        resp_note = "Summary of the storage response (the real body is the image, or empty for uploads)."
    else:
        resp_text = "(empty body)" if resp is None else json.dumps(resp, indent=2, ensure_ascii=False)
        resp_note = ""
    path = c["path"] if c["kind"] == "api" else c["path"]
    retry = f'<span class="hdr">Retry-After: {esc(c["retryAfter"])}</span>' if c.get("retryAfter") else ""
    note = f'<p class="note">{esc(c["note"])}</p>' if c.get("note") else ""
    key = endpoint_key(c)
    search_text = esc(f'{c["title"]} {c["method"]} {path} {key[1]} {actor_label(c)} {c["status"]}'.lower())
    return f"""
<article class="call" id="call-{c['n']}" data-search="{search_text}">
  <header class="call-head">
    <a class="num" href="#call-{c['n']}">{c['n']}</a>
    <h4>{esc(c['title'])}</h4>
    <span class="who">{esc(actor_label(c))}</span>
  </header>
  <div class="line"><span class="m {method_class(c['method'])}">{c['method']}</span><code class="path">{esc(path)}</code></div>
  {note}
  <div class="block">
    <div class="block-head"><span>Request</span><button type="button" class="copy" data-copy="curl-{c['n']}">Copy</button></div>
    <pre class="code" id="curl-{c['n']}">{esc(curl(c))}</pre>
  </div>
  <div class="block">
    <div class="block-head"><span>Response <b class="st {status_class(c['status'])}">{c['status']} {STATUS_TEXT.get(c['status'], '')}</b></span>{retry}</div>
    <pre class="code resp">{esc(resp_text)}</pre>
    {f'<p class="fine">{esc(resp_note)}</p>' if resp_note else ''}
  </div>
</article>"""


def inline_code(text):
    return re.sub(r"`([^`]+)`", lambda m: f"<code>{esc(m.group(1))}</code>", esc(text).replace("&#x60;", "`"))


index_rows = []
for group, items in ENDPOINTS.items():
    index_rows.append(f'<tr class="grp"><th colspan="4">{esc(group)}</th></tr>')
    for m, p, who, what in items:
        ex = examples.get((m, p), [])
        links = " ".join(f'<a href="#call-{n}">{n}</a>' for n in ex[:6]) + (f' <span class="more">+{len(ex) - 6}</span>' if len(ex) > 6 else "")
        index_rows.append(f'<tr><td><span class="m {method_class(m)}">{m}</span></td><td><code>{esc(p)}</code></td>'
                          f'<td class="whocol">{esc(who)}</td><td>{esc(what)}<div class="ex">{links or "<span class=more>no example</span>"}</div></td></tr>')

nav = "\n".join(f'<li><a href="#{s["key"]}">{esc(s["title"])}</a><span>{len(s["calls"])}</span></li>' for s in data["sections"])
flow = []
for s in data["sections"]:
    flow.append(f'<section class="flow" id="{s["key"]}"><h3>{esc(s["title"])}</h3><p class="intro">{inline_code(s["intro"])}</p>')
    flow.extend(render_call(c) for c in s["calls"])
    flow.append("</section>")
alerts = "\n".join(esc(a.replace("[FAKE SMS, not sent] ", "SMS ").replace("[FAKE EMAIL, not sent] ", "Email ")) for a in data["alerts"])

page = f"""<title>Propzen API Guide</title>
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=IBM+Plex+Mono:wght@400;500&family=IBM+Plex+Sans:wght@400;500;600;700&display=swap">
<style>
/* Layout: a reference manual. Sticky contents rail on wide screens; one reading column of request/response cards. */
:root {{
  --paper: #f6f7f5; --surface: #ffffff; --ink: #18211f; --muted: #5b6763; --rule: #dde3df; --code-bg: #f0f3f1;
  --accent: #0d6b5c; --accent-soft: #e2f0ec;
  --get: #1f5fa8; --post: #0d6b5c; --put: #9a5b00; --ok: #1d7a3e; --warn: #9a5b00; --bad: #b42318;
  --font-body: "IBM Plex Sans", "Segoe UI", system-ui, sans-serif;
  --font-mono: "IBM Plex Mono", ui-monospace, "SFMono-Regular", Menlo, monospace;
  color-scheme: light;
}}
@media (prefers-color-scheme: dark) {{
  :root:not([data-theme="light"]) {{
    --paper: #121816; --surface: #19211f; --ink: #e4ebe8; --muted: #9aa8a3; --rule: #2a3532; --code-bg: #0f1513;
    --accent: #5cc4ae; --accent-soft: #1d332e; --get: #7fb2ef; --post: #5cc4ae; --put: #e3a956; --ok: #6fd391; --warn: #e3a956; --bad: #f2877c;
    color-scheme: dark;
  }}
}}
:root[data-theme="dark"] {{
  --paper: #121816; --surface: #19211f; --ink: #e4ebe8; --muted: #9aa8a3; --rule: #2a3532; --code-bg: #0f1513;
  --accent: #5cc4ae; --accent-soft: #1d332e; --get: #7fb2ef; --post: #5cc4ae; --put: #e3a956; --ok: #6fd391; --warn: #e3a956; --bad: #f2877c;
  color-scheme: dark;
}}
* {{ box-sizing: border-box; }}
body {{ background: var(--paper); color: var(--ink); font: 15px/1.6 var(--font-body); margin: 0; padding-inline: 16px; }}
a {{ color: var(--accent); }}
a:focus-visible, button:focus-visible, input:focus-visible {{ outline: 2px solid var(--accent); outline-offset: 2px; }}
.wrap {{ max-width: 1240px; margin: 0 auto; display: grid; grid-template-columns: 250px minmax(0, 1fr); gap: 40px; padding-block: 40px 80px; }}
aside {{ position: sticky; top: calc(env(safe-area-inset-top, 0px) + 20px); align-self: start; max-height: calc(100vh - 40px); overflow: auto; }}
aside h2 {{ font-size: 12px; letter-spacing: .08em; text-transform: uppercase; color: var(--muted); margin: 0 0 8px; }}
aside ul {{ list-style: none; margin: 0 0 24px; padding: 0; display: grid; gap: 2px; }}
aside li {{ display: flex; justify-content: space-between; gap: 8px; font-size: 14px; }}
aside li a {{ color: var(--ink); text-decoration: none; padding: 3px 0; }}
aside li a:hover {{ color: var(--accent); }}
aside li span {{ color: var(--muted); font-variant-numeric: tabular-nums; font-size: 12px; padding-top: 5px; }}
main {{ min-width: 0; }}
h1 {{ font-size: 34px; line-height: 1.15; margin: 0 0 8px; letter-spacing: -.01em; text-wrap: balance; }}
.lede {{ color: var(--muted); max-width: 68ch; margin: 0 0 8px; }}
.meta {{ font: 13px var(--font-mono); color: var(--muted); margin: 0 0 32px; }}
h2.part {{ font-size: 22px; margin: 48px 0 12px; padding-top: 16px; border-top: 1px solid var(--rule); text-wrap: balance; }}
h3 {{ font-size: 19px; margin: 40px 0 6px; text-wrap: balance; }}
p, li {{ max-width: 72ch; }}
code {{ font-family: var(--font-mono); font-size: .9em; background: var(--code-bg); padding: 1px 5px; border-radius: 4px; }}
.rules {{ display: grid; gap: 14px; margin: 0; padding: 0; list-style: none; }}
.rules li {{ display: grid; grid-template-columns: 170px minmax(0, 1fr); gap: 16px; padding-bottom: 14px; border-bottom: 1px solid var(--rule); max-width: none; }}
.rules li b {{ font-weight: 600; }}
.tbl {{ overflow-x: auto; border: 1px solid var(--rule); border-radius: 8px; background: var(--surface); }}
table {{ border-collapse: collapse; width: 100%; font-size: 14px; }}
th, td {{ text-align: left; padding: 8px 12px; border-bottom: 1px solid var(--rule); vertical-align: top; }}
tr.grp th {{ background: var(--accent-soft); color: var(--ink); font-size: 12px; letter-spacing: .06em; text-transform: uppercase; }}
td code {{ white-space: nowrap; background: none; padding: 0; }}
.whocol {{ white-space: nowrap; color: var(--muted); }}
.ex {{ margin-top: 2px; font: 12px var(--font-mono); display: flex; flex-wrap: wrap; gap: 6px; }}
.more {{ color: var(--muted); }}
.m {{ display: inline-block; min-width: 44px; text-align: center; font: 600 11px/1 var(--font-mono); padding: 4px 6px; border-radius: 4px; color: var(--surface); }}
.m.get {{ background: var(--get); }} .m.post {{ background: var(--post); }} .m.put {{ background: var(--put); }}
.filter {{ position: sticky; top: env(safe-area-inset-top, 0px); z-index: 2; background: var(--paper); padding-block: 12px; display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }}
.filter input {{ flex: 1 1 280px; font: 15px var(--font-body); padding: 9px 12px; border: 1px solid var(--rule); border-radius: 8px; background: var(--surface); color: var(--ink); }}
.filter span {{ color: var(--muted); font-size: 13px; font-variant-numeric: tabular-nums; }}
.intro {{ color: var(--muted); margin: 0 0 16px; }}
.call {{ background: var(--surface); border: 1px solid var(--rule); border-radius: 10px; padding: 16px; margin: 0 0 14px; display: grid; gap: 10px; scroll-margin-top: 70px; }}
.call-head {{ display: flex; align-items: baseline; gap: 10px; }}
.call-head h4 {{ margin: 0; font-size: 15px; font-weight: 600; flex: 1; }}
.num {{ font: 12px var(--font-mono); color: var(--muted); text-decoration: none; font-variant-numeric: tabular-nums; min-width: 28px; }}
.who {{ font: 12px var(--font-mono); color: var(--accent); background: var(--accent-soft); padding: 2px 8px; border-radius: 999px; white-space: nowrap; }}
.line {{ display: flex; gap: 10px; align-items: center; min-width: 0; }}
.path {{ background: none; padding: 0; overflow-wrap: anywhere; }}
.note {{ margin: 0; font-size: 14px; color: var(--muted); border-left: 3px solid var(--rule); padding-left: 10px; }}
.block {{ border: 1px solid var(--rule); border-radius: 8px; overflow: hidden; }}
.block-head {{ display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 6px 10px; background: var(--code-bg); border-bottom: 1px solid var(--rule); font-size: 12px; color: var(--muted); }}
.st {{ font: 600 12px var(--font-mono); margin-left: 6px; }}
.st.ok {{ color: var(--ok); }} .st.warn {{ color: var(--warn); }} .st.bad {{ color: var(--bad); }}
.hdr {{ font: 12px var(--font-mono); }}
pre.code {{ margin: 0; padding: 12px; font: 12.5px/1.5 var(--font-mono); overflow: auto; background: var(--surface); color: var(--ink); white-space: pre; }}
pre.resp {{ max-height: 420px; }}
.copy {{ font: 12px var(--font-body); border: 1px solid var(--rule); background: var(--surface); color: var(--ink); border-radius: 6px; padding: 2px 10px; cursor: pointer; }}
.copy:hover {{ border-color: var(--accent); color: var(--accent); }}
.fine {{ margin: 0; padding: 6px 12px 10px; font-size: 12px; color: var(--muted); }}
pre.alerts {{ border: 1px solid var(--rule); border-radius: 8px; white-space: pre-wrap; }}
@media (max-width: 900px) {{
  .wrap {{ grid-template-columns: minmax(0, 1fr); gap: 16px; padding-block: 24px 60px; }}
  aside {{ position: static; max-height: none; }}
  .rules li {{ grid-template-columns: minmax(0, 1fr); gap: 4px; }}
  h1 {{ font-size: 28px; }}
}}
@media (prefers-reduced-motion: no-preference) {{ html {{ scroll-behavior: smooth; }} }}
</style>

<div class="wrap">
<aside>
  <h2>Guide</h2>
  <ul>
    <li><a href="#basics">Basics</a></li>
    <li><a href="#people">Demo people</a></li>
    <li><a href="#index">All endpoints</a><span>{len(listed)}</span></li>
    <li><a href="#alerts">Messages users get</a></li>
  </ul>
  <h2>Flow, in order</h2>
  <ul>{nav}</ul>
</aside>

<main>
<h1>Propzen API Guide</h1>
<p class="lede">Every Propzen API in the order a real user meets it: a customer signs up, dealers join and get approved, listings go live
with photos, customers search and send enquiries. Each step shows a ready-to-run <code>curl</code> and the exact response the app gave.</p>
<p class="meta">Recorded {esc(data['recordedAt'])} against a fresh local database · {len(calls)} calls · all returned the expected status</p>

<h2 class="part" id="basics">Basics</h2>
<ul class="rules">
  <li><b>Base URL</b><span>Locally <code>BASE=http://localhost:8080</code>. Every path starts with <code>/api/v1</code>. Send and receive JSON (<code>Content-Type: application/json</code>).</span></li>
  <li><b>Logging in</b><span>Sign-up verify, login and password reset return <code>accessToken</code> (1 hour) and <code>refreshToken</code> (30 days).
    Send <code>Authorization: Bearer &lt;accessToken&gt;</code>. On a <code>401</code>, call <code>/auth/refresh</code> once with the refresh token and retry;
    each refresh returns a <b>new</b> refresh token and the old one stops working (reusing it ends the session). If refresh fails, send the user to login.
    In the curls, <code>$C1_TOKEN</code>, <code>$D1_TOKEN</code>, <code>$ADMIN_TOKEN</code> stand for the access token from that person's login.</span></li>
  <li><b>Roles</b><span>Customers and dealers share one login. Dealer endpoints (<code>/dealer/…</code>) need the dealer role, and most also need the dealer to be
    approved by an admin. Admins have separate endpoints (<code>/admin/…</code>) and separate tokens; a customer or dealer token doesn't work there.</span></li>
  <li><b>Errors</b><span>Every error has the same shape: <code>status</code>, <code>title</code>, <code>detail</code> (a sentence you can show), and a stable
    <code>code</code> to branch on (e.g. <code>validation_failed</code>, <code>invalid_credentials</code>, <code>listing_limit_reached</code>). Form errors add
    <code>errors</code>: field name → message, all problems at once (e.g. <code>details.bhk</code>, <code>photos[2]</code>).</span></li>
  <li><b>Too many requests</b><span><code>429</code> with <code>retryAfterSeconds</code> and a <code>Retry-After</code> header. Use it for "Resend code in 29 s".</span></li>
  <li><b>Values</b><span>Money is whole rupees (rent is per month). Times are ISO 8601 in UTC (<code>2026-10-30T04:52:56Z</code>); show them in India time.
    Date filters take <code>YYYY-MM-DD</code> India dates. Statuses and choices are lowercase (<code>pending_review</code>, <code>builder_floor</code>).
    Phones go in as <code>mobile</code> + <code>mobileCountryCode</code> (<code>IN</code>, <code>AE</code>) and come back as <code>+919876500101</code>.</span></li>
  <li><b>Lists</b><span>Dashboard lists take <code>page</code> (from 0) and <code>size</code> and return <code>items</code>, <code>totalItems</code>, <code>totalPages</code>.
    Public search instead returns <code>next</code>: send it back as <code>cursor</code> to load more; <code>limitReached</code> means "ask the user to narrow the search".</span></li>
  <li><b>Photos</b><span>Upload links first, then the browser PUTs each file straight to storage, then the listing is submitted with the upload keys in order.
    Photos show <code>status</code> <code>processing</code> → <code>ready</code> (with <code>urls</code>) or <code>failed</code> (with <code>failureReason</code>). Locally storage
    is MinIO at <code>localhost:9000</code>, a stand-in for Amazon S3.</span></li>
  <li><b>In this guide</b><span>Tokens in responses are cut short (<code>eyJhbGciOiJI…</code>). Ids, codes and URLs come from the recording; yours will differ.
    One-time codes arrive by SMS (email for foreign numbers); locally they're written to the app log instead of being sent.</span></li>
</ul>

<h2 class="part" id="people">Demo people</h2>
<div class="tbl"><table>
<tr><th>Key</th><th>Who</th><th>Role</th><th>Login</th></tr>
<tr><td>C1</td><td>Asha Rao</td><td>Customer, Indian number</td><td><code>98765 00101</code> + <code>IN</code></td></tr>
<tr><td>C2</td><td>Rahul Verma</td><td>Customer (resets his password)</td><td><code>rahul.verma@propzen-demo.in</code></td></tr>
<tr><td>C3</td><td>Fatima Khan</td><td>Customer living in the UAE (codes by email)</td><td><code>fatima.khan@propzen-demo.in</code></td></tr>
<tr><td>D1</td><td>Ravi Kumar, Kumar Realty</td><td>Dealer, approved</td><td><code>ravi@kumarrealty-demo.in</code></td></tr>
<tr><td>D2</td><td>Meera Iyer, Iyer Homes</td><td>Dealer, approved</td><td><code>meera@iyerhomes-demo.in</code></td></tr>
<tr><td>D3</td><td>Sunil Shah</td><td>Dealer, rejected then resubmitted</td><td><code>sunil.shah@propzen-demo.in</code></td></tr>
<tr><td>Admin</td><td>Demo Admin</td><td>Admin</td><td><code>admin@propzen-demo.in</code> + SMS code</td></tr>
</table></div>

<h2 class="part" id="index">All endpoints</h2>
<p>Numbers link to recorded examples below.</p>
<div class="tbl"><table>
<tr><th>Method</th><th>Path</th><th>Who</th><th>What it does</th></tr>
{''.join(index_rows)}
</table></div>

<h2 class="part" id="flow">The flow, step by step</h2>
<div class="filter"><input id="q" type="search" placeholder="Filter steps: path, person, status… e.g. leads, D1, 409" aria-label="Filter steps"><span id="count">{len(calls)} steps</span></div>
{''.join(flow)}

<h2 class="part" id="alerts">Messages users get</h2>
<p>Texts the app sent during this recording (besides one-time codes), as the user will see them.</p>
<pre class="code alerts">{alerts}</pre>
</main>
</div>

<script>
(function () {{
  var input = document.getElementById('q');
  var count = document.getElementById('count');
  var calls = Array.prototype.slice.call(document.querySelectorAll('.call'));
  var sections = Array.prototype.slice.call(document.querySelectorAll('section.flow'));
  input.addEventListener('input', function () {{
    var terms = input.value.toLowerCase().split(/\\s+/).filter(Boolean);
    var shown = 0;
    calls.forEach(function (el) {{
      var text = el.getAttribute('data-search');
      var match = terms.every(function (t) {{ return text.indexOf(t) !== -1; }});
      el.hidden = !match;
      if (match) shown++;
    }});
    sections.forEach(function (s) {{ s.hidden = !s.querySelector('.call:not([hidden])'); }});
    count.textContent = shown + (shown === 1 ? ' step' : ' steps');
  }});
  document.addEventListener('click', function (e) {{
    var btn = e.target.closest('.copy');
    if (!btn) return;
    var pre = document.getElementById(btn.getAttribute('data-copy'));
    var done = function () {{ btn.textContent = 'Copied'; setTimeout(function () {{ btn.textContent = 'Copy'; }}, 1500); }};
    try {{
      navigator.clipboard.writeText(pre.textContent).then(done, function () {{ selectText(pre); btn.textContent = 'Press Ctrl/⌘+C'; }});
    }} catch (err) {{ selectText(pre); btn.textContent = 'Press Ctrl/⌘+C'; }}
  }});
  function selectText(el) {{
    var range = document.createRange(); range.selectNodeContents(el);
    var sel = window.getSelection(); sel.removeAllRanges(); sel.addRange(range);
  }}
}})();
</script>
"""
open(OUT, "w").write(page)
print(f"written {len(page)//1024} KB, {len(calls)} calls, {len(examples)} endpoints with examples")
