package com.propzen.identity;

import java.util.Collection;
import java.util.Map;

/**
 * A customer's contact details, for showing to a dealer the customer chose to contact (Leads records that choice).
 * Never use this to show contacts anywhere else.
 */
public interface CustomerContacts {

    /** By account id; unknown ids are left out. */
    Map<Long, CustomerContact> find(Collection<Long> accountIds);

    /**
     * @param phone international format
     */
    record CustomerContact(String name, String phone, String email) {
    }
}
