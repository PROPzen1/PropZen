-- Consent module: published policy texts, and who agreed to which version when.
-- Both tables are permanent records: the triggers below stop published texts from being edited and
-- consent rows from being deleted. Withdrawing consent sets withdrawn_at instead.

create table policy_versions (
    id             bigint generated always as identity primary key,
    policy_type    text        not null check (policy_type in ('terms', 'privacy')),
    version        text        not null,
    content        text        not null,
    -- Fingerprint of content, proving the text hasn't changed since people agreed to it.
    content_sha256 text        not null check (content_sha256 ~ '^[0-9a-f]{64}$'),
    -- The newest version whose effective_from has passed is the current one for its type.
    effective_from timestamptz not null,
    created_at     timestamptz not null default now(),
    constraint policy_versions_type_version_key unique (policy_type, version),
    constraint policy_versions_hash_matches check (content_sha256 = encode(sha256(convert_to(content, 'UTF8')), 'hex'))
);

create table consents (
    id                bigint generated always as identity primary key,
    account_id        bigint      not null references accounts (id),
    policy_version_id bigint      not null references policy_versions (id),
    given_at          timestamptz not null,
    ip_address        text,
    withdrawn_at      timestamptz,
    created_at        timestamptz not null default now(),
    constraint consents_withdrawn_after_given check (withdrawn_at is null or withdrawn_at >= given_at)
);

create index consents_account_id_idx on consents (account_id);
create index consents_policy_version_id_idx on consents (policy_version_id);
-- A person holds at most one active (not withdrawn) consent per policy version.
create unique index consents_active_key on consents (account_id, policy_version_id) where withdrawn_at is null;

create function policy_versions_are_permanent() returns trigger language plpgsql as $$
begin
    raise exception 'policy_versions rows can''t be changed or deleted; publish a new version instead';
end;
$$;

create trigger policy_versions_no_update_or_delete
    before update or delete on policy_versions
    for each row execute function policy_versions_are_permanent();

create function consents_only_withdraw() returns trigger language plpgsql as $$
begin
    if tg_op = 'DELETE' then
        raise exception 'consents rows can''t be deleted; set withdrawn_at instead';
    end if;
    if old.withdrawn_at is not null
       or new.withdrawn_at is null
       or (new.account_id, new.policy_version_id, new.given_at, new.ip_address, new.created_at)
          is distinct from (old.account_id, old.policy_version_id, old.given_at, old.ip_address, old.created_at) then
        raise exception 'the only change allowed to a consent is withdrawing it, once';
    end if;
    return new;
end;
$$;

create trigger consents_withdraw_only
    before update or delete on consents
    for each row execute function consents_only_withdraw();

-- Placeholder texts for development. Real texts, reviewed by a lawyer, are published as new versions before launch.
insert into policy_versions (policy_type, version, content, content_sha256, effective_from)
select policy_type, version, content, encode(sha256(convert_to(content, 'UTF8')), 'hex'), timestamptz '2026-10-01 00:00:00+05:30'
from (values
    ('terms', 'draft-1',
     'DRAFT - NOT FOR LAUNCH. Propzen Terms of Use placeholder. The final terms will be written and reviewed by a lawyer before Propzen launches.'),
    ('privacy', 'draft-1',
     'DRAFT - NOT FOR LAUNCH. Propzen Privacy Policy placeholder. The final policy, covering the Digital Personal Data Protection Act 2023, will be written and reviewed by a lawyer before Propzen launches.')
) as drafts (policy_type, version, content);
