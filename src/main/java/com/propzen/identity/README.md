# identity

Customer and dealer accounts: sign-up, password and OTP login (SMS for +91 numbers, email otherwise), password reset, roles, profiles (including NRI residence country), sessions (active sessions screen, log out other sessions).

**Owns tables:** accounts, account_roles, customer_profiles, dealer_profiles, sessions

**Inside `internal/`:** web (endpoints), domain (business rules), persistence (database access)

Other modules may only use what this folder exposes at its top level, never anything inside `internal/`.
