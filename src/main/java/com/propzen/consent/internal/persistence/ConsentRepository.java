package com.propzen.consent.internal.persistence;

import com.propzen.consent.internal.domain.Consent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentRepository extends JpaRepository<Consent, Long> {

    List<Consent> findByAccountId(long accountId);
}
