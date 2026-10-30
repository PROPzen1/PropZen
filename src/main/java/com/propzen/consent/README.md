# consent

Published policy texts (Terms of Use, Privacy Policy) and the record of who agreed to which version, when, and from where. Under India's DPDP Act this record is the proof that a person consented to their data being processed.

**Owns tables:** policy_versions, consents

**Inside `internal/`:** web (current policies endpoint), domain (entities, rules), persistence (database access)

Both tables are permanent: published texts are never edited (a change is a new version) and consents are never deleted (withdrawing sets `withdrawn_at`). The database enforces this.

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
