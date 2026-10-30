-- Identity module: one row per logged-in browser. Powers token refresh, logout and (later) the active-sessions screen.
-- Only hashes of refresh tokens are stored, never the tokens.

create table sessions (
    id                  bigint      generated always as identity primary key,
    account_id          bigint      not null references accounts (id),
    -- SHA-256 hash of the current refresh token.
    token_hash          text        not null unique,
    -- Hash of the refresh token it replaced. If that old token is ever used again, someone kept a copy,
    -- so the whole session is revoked.
    previous_token_hash text,
    login_method        text        not null check (login_method in ('password', 'sms_otp', 'email_otp')),
    -- The browser's User-Agent for now; turned into a friendly "Chrome on macOS" later.
    device_name         text,
    platform            text,
    ip_address          text,
    -- Needs an IP-to-city lookup service; empty until one is added.
    approx_city         text,
    created_at          timestamptz not null default now(),
    last_active_at      timestamptz not null,
    -- Moves forward on every refresh: a session ends after this long without use.
    expires_at          timestamptz not null,
    revoked_at          timestamptz,
    constraint sessions_expiry_after_creation check (expires_at > created_at)
);

create index sessions_account_id_idx on sessions (account_id);
create index sessions_previous_token_hash_idx on sessions (previous_token_hash);
