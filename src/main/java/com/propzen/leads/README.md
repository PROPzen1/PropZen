# leads

Customer enquiries to dealers: consent to share contact details, request id (double taps), 7-day repeat check, hourly limit, delivery to the dealer (claimed, so one message per lead) with a sweeper for leads left behind, the dealer's inbox (seen/unseen) and the customer's "My enquiries".

**Owns tables:** leads

**Uses:** Listings' `ListingLookups`, Identity's `CustomerContacts`, `PublicDealers` and `ContactRoutes`, `Notifications`, the queue.

**Inside `internal/`:** web, domain, persistence (including the delivery claim queries), jobs (delivery, sweeper)

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
