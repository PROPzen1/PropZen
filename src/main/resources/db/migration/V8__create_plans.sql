-- Plans module: plan definitions, and which dealer is on which plan.
-- For now there is only the Free plan, started automatically when an admin approves a dealer.
-- What the listing limit counts, paid plans, expiry and payments come later.

create table plans (
    id            bigint      generated always as identity primary key,
    -- Stable name the code refers to, e.g. 'free'.
    code          text        not null unique check (code ~ '^[a-z0-9-]{1,40}$'),
    name          text        not null check (length(btrim(name)) between 1 and 60),
    -- Whole rupees.
    price         bigint      not null check (price >= 0),
    -- Empty means the plan never expires.
    duration_days int         check (duration_days > 0),
    listing_limit int         not null check (listing_limit >= 0),
    on_sale       boolean     not null default true,
    created_at    timestamptz not null default now(),
    updated_at    timestamptz not null default now()
);

create table dealer_subscriptions (
    id          bigint      generated always as identity primary key,
    dealer_id   bigint      not null references accounts (id),
    plan_id     bigint      not null references plans (id),
    starts_at   timestamptz not null,
    -- Empty for plans that never expire.
    ends_at     timestamptz,
    status      text        not null check (status in ('active', 'expired', 'cancelled')),
    -- Set when a paid plan is bought; empty for Free.
    payment_ref text,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now(),
    constraint dealer_subscriptions_ends_after_start check (ends_at is null or ends_at > starts_at)
);

-- Current-plan lookup; also covers the dealer_id foreign key.
create index dealer_subscriptions_dealer_id_status_ends_at_idx on dealer_subscriptions (dealer_id, status, ends_at);
create index dealer_subscriptions_plan_id_idx on dealer_subscriptions (plan_id);
-- A dealer has at most one active plan at a time.
create unique index dealer_subscriptions_one_active_key on dealer_subscriptions (dealer_id) where status = 'active';

insert into plans (code, name, price, duration_days, listing_limit, on_sale)
values ('free', 'Free', 0, null, 10, true);

-- Catch-up: dealers approved before this module existed get the Free plan too, from when they were approved.
insert into dealer_subscriptions (dealer_id, plan_id, starts_at, ends_at, status)
select dp.account_id, (select id from plans where code = 'free'), coalesce(dp.reviewed_at, now()), null, 'active'
from dealer_profiles dp
where dp.status = 'approved'
  and not exists (select 1 from dealer_subscriptions s where s.dealer_id = dp.account_id and s.status = 'active');
