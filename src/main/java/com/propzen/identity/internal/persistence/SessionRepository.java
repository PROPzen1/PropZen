package com.propzen.identity.internal.persistence;

import com.propzen.identity.internal.domain.Session;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessionRepository extends JpaRepository<Session, Long> {

    Optional<Session> findByTokenHash(String tokenHash);

    Optional<Session> findByPreviousTokenHash(String previousTokenHash);

    List<Session> findByAccountIdAndRevokedAtIsNull(long accountId);

    /**
     * Swaps in a new refresh token, only if {@code oldHash} is still the current one. Returns 0 if another
     * request rotated it first, so two refreshes racing each other can't both succeed.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Session s
               set s.tokenHash = :newHash, s.previousTokenHash = :oldHash, s.lastActiveAt = :now, s.expiresAt = :expiresAt
             where s.id = :id and s.tokenHash = :oldHash and s.revokedAt is null""")
    int rotate(@Param("id") long id, @Param("oldHash") String oldHash, @Param("newHash") String newHash,
               @Param("now") Instant now, @Param("expiresAt") Instant expiresAt);
}
