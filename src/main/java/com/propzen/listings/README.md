# listings

Creating and editing listings (no drafts), checking the form per property type, slots (with Plans' `canDealer`), admin review, and the status lifecycle (only allowed transitions): approve / reject / resubmit, pause / resume / sold. Expiry and renewal later.

**Owns tables:** properties

**Public API:** `ListingReviews` (for the Admin module), `ListingView`, `ListingEnums`; events `ListingApproved`, `ListingRejected`, `ListingPublished`, `ListingUnpublished`.

**Inside `internal/`:** web (dealer endpoints), domain, persistence, jobs (later: expiry, reminders)

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
