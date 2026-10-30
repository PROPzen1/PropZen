package com.propzen.leads.internal.persistence;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Delivery status changes as single SQL updates. Each one only succeeds from the expected status, so whichever
 * worker claims a lead first delivers it and any other gives up: one SMS per lead even if a job runs twice or on
 * two servers.
 */
@Repository
public class LeadDeliveryQueries {

    private final JdbcTemplate jdbc;

    public LeadDeliveryQueries(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims a lead for delivery: a {@code new} one, or one whose earlier claim is older than {@code staleClaim}
     * (that worker stopped part-way).
     *
     * @return the attempt number, or empty if someone else has it or it's already done
     */
    public Optional<Integer> claim(long leadId, Duration staleClaim) {
        List<Integer> attempts = jdbc.queryForList("""
                update leads set status = 'delivering', claimed_at = now(), delivery_attempts = delivery_attempts + 1
                where id = ? and (status = 'new' or (status = 'delivering' and claimed_at < now() - make_interval(secs => ?)))
                returning delivery_attempts""", Integer.class, leadId, staleClaim.toSeconds());
        return attempts.stream().findFirst();
    }

    public void markDelivered(long leadId) {
        jdbc.update("update leads set status = 'delivered', delivered_at = now() where id = ? and status = 'delivering'", leadId);
    }

    /** Gives the lead back for another try later (the sweeper re-queues it). */
    public void release(long leadId) {
        jdbc.update("update leads set status = 'new', claimed_at = null where id = ? and status = 'delivering'", leadId);
    }

    public void markFailed(long leadId) {
        jdbc.update("update leads set status = 'failed' where id = ? and status = 'delivering'", leadId);
    }

    /** Leads left undelivered: still {@code new} after {@code after}, or claimed and abandoned. Oldest first, a batch at a time. */
    public List<Long> leftBehind(Duration after, Duration staleClaim, int limit) {
        return jdbc.queryForList("""
                select id from leads
                where (status = 'new' and created_at < now() - make_interval(secs => ?))
                   or (status = 'delivering' and claimed_at < now() - make_interval(secs => ?))
                order by created_at
                limit ?""", Long.class, after.toSeconds(), staleClaim.toSeconds(), limit);
    }
}
