package com.propzen.identity;

import java.util.Collection;
import java.util.Map;

/**
 * What customers may see about dealers: name and company only. Phone and email are never public; customers reach
 * dealers through Leads.
 */
public interface PublicDealers {

    /** By dealer account id; unknown ids are left out. */
    Map<Long, PublicDealer> find(Collection<Long> dealerIds);

    /**
     * @param companyName null if the dealer didn't give one
     */
    record PublicDealer(String name, String companyName) {
    }
}
