package com.propzen.admin.internal.persistence;

import com.propzen.admin.internal.domain.AdminSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminSessionRepository extends JpaRepository<AdminSession, Long> {

    Optional<AdminSession> findByTokenHash(String tokenHash);

    Optional<AdminSession> findByPreviousTokenHash(String previousTokenHash);

    List<AdminSession> findByAdminIdAndRevokedAtIsNull(long adminId);

    /** Swaps in a new refresh token only if {@code oldHash} is still current; the expiry doesn't move. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update AdminSession s
               set s.tokenHash = :newHash, s.previousTokenHash = :oldHash, s.lastActiveAt = :now
             where s.id = :id and s.tokenHash = :oldHash and s.revokedAt is null""")
    int rotate(@Param("id") long id, @Param("oldHash") String oldHash, @Param("newHash") String newHash,
               @Param("now") Instant now);
}
