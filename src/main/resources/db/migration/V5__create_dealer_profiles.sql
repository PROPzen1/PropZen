-- Identity module: details only dealers have, and the admin review that decides whether they may act as dealers.
-- The account itself stays active (the dealer can log in); this status only controls the dealer side.

create table dealer_profiles (
    account_id       bigint      primary key references accounts (id),
    company_name     text        check (company_name is null or length(btrim(company_name)) between 1 and 150),
    -- Formats differ by state: the app tidies and checks it before saving, and an admin checks the number itself.
    -- Not unique: several agents of one agency may work under the firm's registration.
    rera_number      varchar(60) not null,
    status           text        not null default 'pending_review'
                                 check (status in ('pending_review', 'approved', 'rejected')),
    submitted_at     timestamptz not null,
    reviewed_at      timestamptz,
    -- Links to admins(id) once the admins table exists; the foreign key and its index are added then.
    reviewed_by      bigint,
    rejection_reason text,
    created_at       timestamptz not null default now(),
    updated_at       timestamptz not null default now(),
    constraint dealer_profiles_review_matches_status check (
        (status = 'pending_review' and reviewed_at is null and reviewed_by is null and rejection_reason is null)
        or (status = 'approved' and reviewed_at is not null and rejection_reason is null)
        -- "is not null" matters: on its own, length(null) > 0 is "unknown", which a CHECK lets through.
        or (status = 'rejected' and reviewed_at is not null and rejection_reason is not null and length(btrim(rejection_reason)) > 0)
    )
);

-- The admin's review queue: pending dealers, oldest first.
create index dealer_profiles_status_submitted_at_idx on dealer_profiles (status, submitted_at);
