-- Admin module: internal staff, kept completely separate from customer and dealer accounts.
-- Admins log in with email + password, then a one-time code sent by SMS. There is no admin sign-up:
-- the first admin is created with the --create-admin command and sets their own password by SMS code.

create table admins (
    id            bigint      generated always as identity primary key,
    email         text        not null check (length(email) <= 254 and email like '%_@_%'),
    name          text        not null check (length(btrim(name)) between 1 and 100),
    -- Indian mobile numbers only for now (SMS needs DLT), in international format.
    phone         text        not null unique check (phone ~ '^\+91[6-9][0-9]{9}$'),
    -- Empty until the admin sets a password with an SMS code.
    password_hash text,
    status        text        not null default 'active' check (status in ('active', 'suspended')),
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now(),
    last_login_at timestamptz
);

create unique index admins_email_key on admins (lower(email));

-- One row per logged-in admin browser. Ends 12 hours after login however active it is.
create table admin_sessions (
    id                  bigint      generated always as identity primary key,
    admin_id            bigint      not null references admins (id),
    token_hash          text        not null unique,
    previous_token_hash text,
    device_name         text,
    ip_address          text,
    created_at          timestamptz not null default now(),
    last_active_at      timestamptz not null,
    expires_at          timestamptz not null,
    revoked_at          timestamptz,
    constraint admin_sessions_expiry_after_creation check (expires_at > created_at)
);

create index admin_sessions_admin_id_idx on admin_sessions (admin_id);
create index admin_sessions_previous_token_hash_idx on admin_sessions (previous_token_hash);

-- Now that admins exist, a dealer review records which admin made the decision.
alter table dealer_profiles
    add constraint dealer_profiles_reviewed_by_fkey foreign key (reviewed_by) references admins (id);
create index dealer_profiles_reviewed_by_idx on dealer_profiles (reviewed_by);
