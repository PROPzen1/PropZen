-- Identity module: people who log in (customers and dealers), their roles and customer details.

create table accounts (
    id                  bigint generated always as identity primary key,
    -- International format with country code, e.g. +919876543210.
    phone               text        not null unique check (phone ~ '^\+[1-9][0-9]{6,14}$'),
    full_name           text        not null check (length(btrim(full_name)) between 1 and 100),
    email               text        not null check (length(email) <= 254 and email like '%_@_%'),
    password_hash       text        not null,
    status              text        not null default 'active'
                                    check (status in ('active', 'suspended', 'deleted')),
    phone_verified_at   timestamptz,
    email_verified_at   timestamptz,
    password_changed_at timestamptz not null default now(),
    created_at          timestamptz not null default now(),
    updated_at          timestamptz not null default now(),
    last_login_at       timestamptz,
    -- Sign-up always proves the phone (+91) or the email (other countries) before the account exists.
    constraint accounts_contact_verified check (phone_verified_at is not null or email_verified_at is not null)
);

-- One account per email, ignoring upper/lower case.
create unique index accounts_email_key on accounts (lower(email));

create table account_roles (
    account_id bigint      not null references accounts (id),
    role       text        not null check (role in ('customer', 'dealer')),
    granted_at timestamptz not null default now(),
    primary key (account_id, role)
);

-- preferred_city_id is added together with the cities table.
create table customer_profiles (
    account_id           bigint      primary key references accounts (id),
    -- India means Indian resident, any other country means NRI. Empty until the customer tells us.
    residence_country_id bigint      references countries (id),
    budget_min           bigint      check (budget_min >= 0),
    budget_max           bigint      check (budget_max >= 0),
    created_at           timestamptz not null default now(),
    updated_at           timestamptz not null default now(),
    constraint customer_profiles_budget_range check (budget_min is null or budget_max is null or budget_min <= budget_max)
);

create index customer_profiles_residence_country_id_idx on customer_profiles (residence_country_id);
