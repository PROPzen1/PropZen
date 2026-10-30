package com.propzen.admin.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.propzen.identity.AccountDirectory;
import com.propzen.identity.AccountStatus;
import com.propzen.identity.CustomerSearch;
import com.propzen.identity.CustomerSummary;
import com.propzen.identity.Residency;
import com.propzen.location.Countries;
import com.propzen.location.Country;
import com.propzen.shared.paging.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.propzen.shared.web.ApiExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The admin dashboard's customer list. Filters go in the request body; every filter is optional.
 */
@RestController
@RequestMapping("/api/v1/admin/customers")
class AdminCustomerController {

    private final AccountDirectory directory;
    private final Countries countries;

    AdminCustomerController(AccountDirectory directory, Countries countries) {
        this.directory = directory;
        this.countries = countries;
    }

    @PostMapping("/search")
    PageResult<CustomerRow> search(@Valid @RequestBody CustomerSearchRequest request) {
        ListFilters.checkRange(request.signedUpFrom(), request.signedUpTo());
        Long countryId = request.residenceCountry() == null ? null : countries.findByIsoCode(request.residenceCountry())
                .map(Country::id)
                .orElseThrow(() -> new InvalidFilterException("residenceCountry", "Unknown country code."));
        var search = new CustomerSearch(
                ListFilters.text(request.search()),
                ListFilters.statuses(request.status(), AccountStatus.class, Set.of(AccountStatus.ACTIVE)),
                request.residency() == null ? null : Residency.valueOf(request.residency().toUpperCase(Locale.ROOT)),
                countryId,
                ListFilters.startOf(request.signedUpFrom()),
                ListFilters.startOfDayAfter(request.signedUpTo()),
                ListFilters.sort(request.sort(), CustomerSearch.Sort.class, CustomerSearch.Sort.NEWEST),
                ListFilters.page(request.page()),
                ListFilters.size(request.size()));
        Map<Long, Country> countriesById = countriesById();
        return directory.searchCustomers(search).map(customer -> CustomerRow.from(customer, countriesById));
    }

    @GetMapping("/{customerId}")
    ResponseEntity<?> get(@PathVariable long customerId) {
        return directory.customer(customerId)
                .<ResponseEntity<?>>map(customer -> ResponseEntity.ok(CustomerRow.from(customer, countriesById())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiExceptionHandler.problem(HttpStatus.NOT_FOUND, "customer_not_found", "No customer with this id.")));
    }

    private Map<Long, Country> countriesById() {
        return countries.all().stream().collect(Collectors.toMap(Country::id, Function.identity()));
    }

    /**
     * @param search           part of the name, email or phone
     * @param status           account statuses; default {@code ["active"]}, so suspended and deleted are hidden
     * @param residency        {@code resident}, {@code nri} or {@code unknown}
     * @param residenceCountry ISO country code, e.g. {@code AE}
     * @param signedUpFrom     first day, India time
     * @param signedUpTo       last day, India time (inclusive)
     * @param sort             {@code newest} (default), {@code oldest}, {@code name}, {@code lastLogin}
     * @param page             first page is 0
     * @param size             default 20, at most 100
     */
    record CustomerSearchRequest(
            @Size(max = 100, message = "Search text can be at most 100 characters.") String search,
            List<@Pattern(regexp = "^(active|suspended|deleted)$", message = "Status must be active, suspended or deleted.") String> status,
            @Pattern(regexp = "^(resident|nri|unknown)$", message = "Residency must be resident, nri or unknown.") String residency,
            @Pattern(regexp = "^[A-Za-z]{2}$", message = "Use a 2-letter country code, e.g. AE.") String residenceCountry,
            LocalDate signedUpFrom,
            LocalDate signedUpTo,
            @Pattern(regexp = "^(newest|oldest|name|lastLogin)$", message = "Sort must be newest, oldest, name or lastLogin.") String sort,
            @Min(value = 0, message = "Page starts at 0.") @Max(value = 10_000, message = "Page is too large.") Integer page,
            @Min(value = 1, message = "Size must be 1 to 100.") @Max(value = 100, message = "Size must be 1 to 100.") Integer size) {
    }

    /**
     * @param nri true if they live outside India, false if in India, absent if not given
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CustomerRow(long customerId, String fullName, String email, String phone, String status, boolean phoneVerified,
                       boolean emailVerified, CountryRef residenceCountry, Boolean nri, Instant signedUpAt, Instant lastLoginAt) {

        static CustomerRow from(CustomerSummary customer, Map<Long, Country> countriesById) {
            Country residence = customer.residenceCountryId() == null ? null : countriesById.get(customer.residenceCountryId());
            return new CustomerRow(customer.accountId(), customer.fullName(), customer.email(), customer.phone(),
                    customer.status().name().toLowerCase(Locale.ROOT), customer.phoneVerified(), customer.emailVerified(),
                    residence == null ? null : new CountryRef(residence.isoCode(), residence.name()),
                    residence == null ? null : !residence.isIndia(), customer.signedUpAt(), customer.lastLoginAt());
        }
    }

    record CountryRef(String isoCode, String name) {
    }
}
