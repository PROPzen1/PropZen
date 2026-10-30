-- Leads module: a customer's enquiry to the dealer of a live listing.
-- A lead is saved before any message is sent; a worker then tells the dealer (status new -> delivering ->
-- delivered, or failed after several attempts). A sweeper re-queues leads left behind, so none is lost.

create table leads (
    id                bigint      generated always as identity primary key,
    property_id       bigint      not null references properties (id),
    customer_id       bigint      not null references accounts (id),
    -- Copied from the listing when the lead is made, so the dealer's inbox is one indexed query.
    dealer_id         bigint      not null references accounts (id),
    -- Made by the customer's app once per "Contact dealer" tap: the same tap sent twice gives the same lead.
    request_id        text        not null check (request_id ~ '^[A-Za-z0-9-]{8,64}$'),
    message           text        check (message is null or length(btrim(message)) between 1 and 1000),
    status            text        not null check (status in ('new', 'delivering', 'delivered', 'failed')),
    delivery_attempts int         not null default 0 check (delivery_attempts >= 0),
    -- When a worker started delivering it; a claim older than a few minutes means that worker stopped part-way.
    claimed_at        timestamptz,
    -- When the customer agreed to share their name, phone and email with this dealer (DPDP notice).
    contact_shared_at timestamptz not null,
    created_at        timestamptz not null default now(),
    delivered_at      timestamptz,
    -- When the dealer first opened it.
    seen_at           timestamptz,
    constraint leads_request_unique unique (customer_id, request_id),
    constraint leads_not_own_listing check (customer_id <> dealer_id),
    constraint leads_delivered_has_date check (status <> 'delivered' or delivered_at is not null),
    constraint leads_delivering_has_claim check (status <> 'delivering' or claimed_at is not null)
);

-- Dealer inbox, newest first.
create index leads_dealer_created_idx on leads (dealer_id, created_at desc);
-- "Already enquired in the last 7 days?" and the customer's own list.
create index leads_customer_property_created_idx on leads (customer_id, property_id, created_at desc);
create index leads_customer_created_idx on leads (customer_id, created_at desc);
-- Foreign key.
create index leads_property_id_idx on leads (property_id);
-- The sweeper looks only at leads not yet delivered.
create index leads_undelivered_idx on leads (created_at) where status in ('new', 'delivering');
