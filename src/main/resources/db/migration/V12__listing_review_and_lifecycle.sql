-- Admin review of listings, and the dealer's pause / resume / sold.
--   pending_review --approve--> active <--resume-- paused
--        |                        |  \--pause-->    |
--     reject                      \----sold---> sold <--sold
--        v
--     rejected --dealer fixes and resubmits--> pending_review

alter table properties
    add column reviewed_by      bigint references admins (id),
    add column reviewed_at      timestamptz,
    add column rejection_reason text,
    -- When it first went live; kept while paused and after it's sold.
    add column published_at     timestamptz,
    add column paused_at        timestamptz,
    add column sold_at          timestamptz;

-- Listings whose status was changed directly in the database before these columns existed (local test data).
update properties set published_at = submitted_at where status in ('active', 'paused', 'sold');
update properties set paused_at = updated_at where status = 'paused';
update properties set sold_at = updated_at where status = 'sold';
update properties set reviewed_at = updated_at, rejection_reason = 'Rejected before reasons were recorded.'
    where status = 'rejected';

alter table properties
    -- Waiting for review: no decision recorded (a resubmitted listing starts clean).
    add constraint properties_pending_has_no_review
        check (status <> 'pending_review' or (reviewed_at is null and reviewed_by is null and rejection_reason is null)),
    add constraint properties_rejected_has_reason
        check (status <> 'rejected' or (reviewed_at is not null and rejection_reason is not null
                                        and length(btrim(rejection_reason)) between 10 and 500)),
    add constraint properties_published_has_date
        check (status not in ('active', 'paused', 'sold') or published_at is not null),
    add constraint properties_paused_has_date check (status <> 'paused' or paused_at is not null),
    add constraint properties_sold_has_date check (status <> 'sold' or sold_at is not null);

-- The admin review queue: waiting listings, oldest first.
create index properties_status_submitted_idx on properties (status, submitted_at);
-- Foreign key.
create index properties_reviewed_by_idx on properties (reviewed_by);
