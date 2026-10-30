package com.propzen.identity.internal.domain;

import com.propzen.identity.AccountDirectory;
import com.propzen.identity.CustomerSearch;
import com.propzen.identity.CustomerSummary;
import com.propzen.identity.DealerSearch;
import com.propzen.identity.DealerSummary;
import com.propzen.identity.Residency;
import com.propzen.identity.internal.persistence.AccountRepository;
import com.propzen.identity.internal.persistence.CustomerProfileRepository;
import com.propzen.identity.internal.persistence.DealerProfileRepository;
import com.propzen.location.Countries;
import com.propzen.location.Country;
import com.propzen.shared.paging.PageResult;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Filtered, sorted, paged lists of customers and dealers for the admin dashboard. Each filter adds a condition only
 * when it's given; the database does the filtering, sorting and counting.
 */
@Service
class AccountDirectoryService implements AccountDirectory {

    private static final char LIKE_ESCAPE = '\\';
    // Text that looks like (part of) a phone number, e.g. "98765", "+91 98765 43210", "(050) 123".
    private static final Pattern PHONE_LIKE = Pattern.compile("^[\\d\\s+()-]+$");
    // ...with at least this many digits is matched against phone numbers.
    private static final int MIN_PHONE_DIGITS = 3;

    private final AccountRepository accounts;
    private final CustomerProfileRepository customerProfiles;
    private final DealerProfileRepository dealerProfiles;
    private final Countries countries;

    AccountDirectoryService(AccountRepository accounts, CustomerProfileRepository customerProfiles,
                            DealerProfileRepository dealerProfiles, Countries countries) {
        this.accounts = accounts;
        this.customerProfiles = customerProfiles;
        this.dealerProfiles = dealerProfiles;
        this.countries = countries;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<CustomerSummary> searchCustomers(CustomerSearch search) {
        Specification<Account> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(root.join("roles").get("role"), Role.CUSTOMER));
            conditions.add(root.get("status").in(search.statuses()));
            if (search.text() != null) {
                conditions.add(matchesText(cb, search.text(), root.get("fullName"), root.get("email"), root.get("phone")));
            }
            addSignedUpRange(cb, conditions, root.get("createdAt"), search.signedUpFrom(), search.signedUpBefore());
            if (search.residency() != null) {
                conditions.add(residencyIs(search.residency(), root, query, cb));
            }
            if (search.residenceCountryId() != null) {
                conditions.add(cb.exists(profileWhere(root, query, cb,
                        profile -> cb.equal(profile.get("residenceCountryId"), search.residenceCountryId()))));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Page<Account> page = accounts.findAll(spec, PageRequest.of(search.page(), search.size(), customerSort(search.sort())));

        Map<Long, CustomerProfile> profiles = customerProfiles.findAllById(page.map(Account::id).getContent()).stream()
                .collect(Collectors.toMap(CustomerProfile::accountId, Function.identity()));
        return toPageResult(page, account -> toCustomerSummary(account, profiles.get(account.id())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerSummary> customer(long accountId) {
        return accounts.findById(accountId)
                .filter(account -> account.hasRole(Role.CUSTOMER))
                .map(account -> toCustomerSummary(account, customerProfiles.findById(accountId).orElse(null)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<DealerSummary> searchDealers(DealerSearch search) {
        Specification<DealerProfile> spec = (root, query, cb) -> {
            var account = root.join("account");
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(account.get("status").in(search.statuses()));
            conditions.add(root.get("status").in(search.dealerStatuses()));
            if (search.text() != null) {
                conditions.add(matchesText(cb, search.text(), account.get("fullName"), account.get("email"), account.get("phone"),
                        root.get("companyName"), root.get("reraNumber")));
            }
            addSignedUpRange(cb, conditions, account.get("createdAt"), search.signedUpFrom(), search.signedUpBefore());
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        Page<DealerProfile> page = dealerProfiles.findAll(spec, PageRequest.of(search.page(), search.size(), dealerSort(search.sort())));
        return toPageResult(page, this::toDealerSummary);
    }

    // Name, email (and company, RERA) contain the text, any case; if the text looks like a phone number, phones
    // containing its digits match too.
    private static Predicate matchesText(CriteriaBuilder cb, String text, Path<String> name, Path<String> email,
                                         Path<String> phone, Path<?>... more) {
        String pattern = "%" + escapeLike(text.strip().toLowerCase(Locale.ROOT)) + "%";
        List<Predicate> any = new ArrayList<>();
        any.add(cb.like(cb.lower(name), pattern, LIKE_ESCAPE));
        any.add(cb.like(cb.lower(email), pattern, LIKE_ESCAPE));
        for (Path<?> field : more) {
            @SuppressWarnings("unchecked")
            Expression<String> value = (Expression<String>) field;
            any.add(cb.like(cb.lower(value), pattern, LIKE_ESCAPE));
        }
        String digits = text.replaceAll("\\D", "");
        if (PHONE_LIKE.matcher(text.strip()).matches() && digits.length() >= MIN_PHONE_DIGITS) {
            any.add(cb.like(phone, "%" + digits + "%"));
        }
        return cb.or(any.toArray(Predicate[]::new));
    }

    private static void addSignedUpRange(CriteriaBuilder cb, List<Predicate> conditions, Path<Instant> createdAt,
                                         Instant from, Instant before) {
        if (from != null) {
            conditions.add(cb.greaterThanOrEqualTo(createdAt, from));
        }
        if (before != null) {
            conditions.add(cb.lessThan(createdAt, before));
        }
    }

    // Residence lives on the customer profile: India means resident, any other country means NRI.
    private Predicate residencyIs(Residency residency, Root<Account> root, CriteriaQuery<?> query,
                                 CriteriaBuilder cb) {
        long india = countries.findByIsoCode("IN").map(Country::id).orElseThrow();
        return switch (residency) {
            case RESIDENT -> cb.exists(profileWhere(root, query, cb, profile -> cb.equal(profile.get("residenceCountryId"), india)));
            case NRI -> cb.exists(profileWhere(root, query, cb, profile -> cb.and(
                    cb.isNotNull(profile.get("residenceCountryId")), cb.notEqual(profile.get("residenceCountryId"), india))));
            case UNKNOWN -> cb.not(cb.exists(profileWhere(root, query, cb, profile -> cb.isNotNull(profile.get("residenceCountryId")))));
        };
    }

    private static Subquery<Long> profileWhere(Root<Account> root, CriteriaQuery<?> query,
                                               CriteriaBuilder cb, Function<Root<CustomerProfile>, Predicate> condition) {
        Subquery<Long> subquery = query.subquery(Long.class);
        Root<CustomerProfile> profile = subquery.from(CustomerProfile.class);
        return subquery.select(profile.get("accountId"))
                .where(cb.equal(profile.get("accountId"), root.get("id")), condition.apply(profile));
    }

    // Every sort ends with the id, so pages never shuffle when two rows share a value.
    private static Sort customerSort(CustomerSearch.Sort sort) {
        return switch (sort) {
            case NEWEST -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case OLDEST -> Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
            case NAME -> Sort.by(Sort.Order.asc("fullName").ignoreCase(), Sort.Order.asc("id"));
            case LAST_LOGIN -> Sort.by(Sort.Order.desc("lastLoginAt").nullsLast(), Sort.Order.desc("id"));
        };
    }

    private static Sort dealerSort(DealerSearch.Sort sort) {
        return switch (sort) {
            case NEWEST -> Sort.by(Sort.Order.desc("account.createdAt"), Sort.Order.desc("accountId"));
            case OLDEST -> Sort.by(Sort.Order.asc("account.createdAt"), Sort.Order.asc("accountId"));
            case NAME -> Sort.by(Sort.Order.asc("account.fullName").ignoreCase(), Sort.Order.asc("accountId"));
            case SUBMITTED -> Sort.by(Sort.Order.asc("submittedAt"), Sort.Order.asc("accountId"));
        };
    }

    private static CustomerSummary toCustomerSummary(Account account, CustomerProfile profile) {
        return new CustomerSummary(account.id(), account.fullName(), account.email(), account.phone(), account.status(),
                account.phoneVerifiedAt().isPresent(), account.emailVerifiedAt().isPresent(),
                profile == null ? null : profile.residenceCountryId().orElse(null), account.createdAt(),
                account.lastLoginAt().orElse(null));
    }

    private DealerSummary toDealerSummary(DealerProfile profile) {
        Account account = profile.account();
        return new DealerSummary(account.id(), account.fullName(), account.email(), account.phone(), account.status(),
                profile.companyName().orElse(null), profile.reraNumber(), profile.status(), profile.submittedAt(),
                profile.reviewedAt().orElse(null), profile.reviewedBy().orElse(null), profile.rejectionReason().orElse(null),
                account.createdAt(), account.lastLoginAt().orElse(null));
    }

    private static <E, T> PageResult<T> toPageResult(Page<E> page, Function<E, T> mapper) {
        return new PageResult<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
