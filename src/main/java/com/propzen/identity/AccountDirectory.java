package com.propzen.identity;

import com.propzen.shared.paging.PageResult;
import java.util.Optional;

/**
 * Identity's lists of customers and dealers, for the admin dashboard. Deleted and suspended accounts appear only
 * when the search asks for those statuses.
 */
public interface AccountDirectory {

    PageResult<CustomerSummary> searchCustomers(CustomerSearch search);

    /** An account with the customer role; empty for unknown ids and dealer-only accounts. */
    Optional<CustomerSummary> customer(long accountId);

    PageResult<DealerSummary> searchDealers(DealerSearch search);
}
