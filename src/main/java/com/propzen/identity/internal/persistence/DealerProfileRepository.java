package com.propzen.identity.internal.persistence;

import com.propzen.identity.DealerStatus;
import com.propzen.identity.internal.domain.DealerProfile;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DealerProfileRepository extends JpaRepository<DealerProfile, Long>, JpaSpecificationExecutor<DealerProfile> {

    /** A page of dealers with their accounts loaded in the same query, so listing 20 dealers is not 21 queries. */
    @Override
    @EntityGraph(attributePaths = "account")
    Page<DealerProfile> findAll(Specification<DealerProfile> spec, Pageable pageable);

    /** Several dealers with their accounts, in one query. */
    @EntityGraph(attributePaths = "account")
    List<DealerProfile> findWithAccountByAccountIdIn(Collection<Long> accountIds);

        /** The review queue: served by the (status, submitted_at) index. */
    List<DealerProfile> findByStatusOrderBySubmittedAtAsc(DealerStatus status, Limit limit);
}
