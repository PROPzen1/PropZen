package com.propzen.consent.internal.persistence;

import com.propzen.consent.internal.domain.PolicyVersion;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyVersionRepository extends JpaRepository<PolicyVersion, Long> {

    List<PolicyVersion> findByEffectiveFromLessThanEqual(Instant now);
}
