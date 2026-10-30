package com.propzen.listings.internal.persistence;

import com.propzen.listings.ListingEnums.Status;
import com.propzen.listings.internal.domain.Property;
import java.util.Collection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PropertyRepository extends JpaRepository<Property, Long>, JpaSpecificationExecutor<Property> {

    /** Served by the (posted_by, status) index. */
    long countByPostedByAndStatusIn(long dealerId, Collection<Status> statuses);

    Optional<Property> findByIdAndPostedBy(long id, long dealerId);

    /**
     * Reads a listing and locks its row until the transaction ends, so an admin's decision and the dealer's
     * change can't both act on the same listing at once.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Property p where p.id = :id")
    Optional<Property> findByIdForUpdate(long id);

    @Query("select p.status, count(p) from Property p where p.postedBy = :dealerId group by p.status")
    List<Object[]> countByStatus(long dealerId);
}
