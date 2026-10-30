package com.propzen.leads.internal.persistence;

import com.propzen.leads.internal.domain.Lead;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LeadRepository extends JpaRepository<Lead, Long>, JpaSpecificationExecutor<Lead> {

    Optional<Lead> findByCustomerIdAndRequestId(long customerId, String requestId);

    /** The latest enquiry by this customer about this listing since a time: the 7-day repeat check. */
    Optional<Lead> findFirstByCustomerIdAndPropertyIdAndCreatedAtAfterOrderByCreatedAtDesc(long customerId, long propertyId, Instant since);

    Optional<Lead> findByIdAndDealerId(long id, long dealerId);

    long countByDealerIdAndSeenAtIsNull(long dealerId);

    long countByDealerId(long dealerId);
}
