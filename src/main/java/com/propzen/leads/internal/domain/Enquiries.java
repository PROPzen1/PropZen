package com.propzen.leads.internal.domain;

import com.propzen.leads.internal.jobs.DeliverLeadJob;
import com.propzen.leads.internal.persistence.LeadRepository;
import com.propzen.listings.ListingLookups;
import com.propzen.listings.ListingLookups.LiveListing;
import com.propzen.queue.JobQueue;
import com.propzen.shared.redis.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * A customer contacting the dealer of a live listing. Checks, in order: the listing is live; it isn't the
 * customer's own; the same tap wasn't already sent; no enquiry about it in the last 7 days; the hourly limit.
 * Only then is a lead saved, and the dealer is told once it's committed.
 */
@Service
@EnableConfigurationProperties(LeadsProperties.class)
public class Enquiries {

    private static final Logger log = LoggerFactory.getLogger(Enquiries.class);
    private static final String RATE_LIMIT_PREFIX = "leads:ratelimit:customer:";

    private final LeadRepository leads;
    private final ListingLookups listings;
    private final RateLimiter rateLimiter;
    private final JobQueue jobs;
    private final JdbcTemplate jdbc;
    private final LeadsProperties properties;
    private final Clock clock;

    public Enquiries(LeadRepository leads, ListingLookups listings, RateLimiter rateLimiter, JobQueue jobs, JdbcTemplate jdbc,
                     LeadsProperties properties, Clock clock) {
        this.leads = leads;
        this.listings = listings;
        this.rateLimiter = rateLimiter;
        this.jobs = jobs;
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param message tidied; null if none
     * @throws LeadException if the listing isn't live, is the customer's own, or they've sent too many enquiries
     */
    @Transactional
    public Sent send(long customerId, long listingId, String requestId, String message) {
        LiveListing listing = listings.findLive(listingId).orElseThrow(() -> new LeadException.NotFound("listing"));
        if (listing.dealerId() == customerId) {
            throw new LeadException.OwnListing();
        }
        // One enquiry at a time per customer, so a double tap or two quick enquiries can't slip past the checks below.
        jdbc.query("select pg_advisory_xact_lock(hashtext('leads:customer'), ?)", resultSet -> { }, Math.toIntExact(customerId));

        Optional<Lead> sameTap = leads.findByCustomerIdAndRequestId(customerId, requestId);
        if (sameTap.isPresent()) {
            return new Sent(sameTap.get(), false);
        }
        Instant now = Instant.now(clock);
        Optional<Lead> recent = leads.findFirstByCustomerIdAndPropertyIdAndCreatedAtAfterOrderByCreatedAtDesc(customerId, listingId,
                now.minus(properties.repeatWindow()));
        if (recent.isPresent()) {
            return new Sent(recent.get(), true);
        }
        Optional<Duration> wait = rateLimiter.tryAcquire(RATE_LIMIT_PREFIX + customerId, properties.leadsPerWindow(), properties.rateWindow());
        if (wait.isPresent()) {
            throw new LeadException.TooManyRequests(wait.get());
        }
        Lead lead = leads.saveAndFlush(Lead.create(listingId, customerId, listing.dealerId(), requestId, message, now));
        long leadId = lead.id();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    jobs.send(DeliverLeadJob.TYPE, new DeliverLeadJob(leadId));
                } catch (RuntimeException e) {
                    // Saved, so not lost: the sweeper re-queues it within a few minutes.
                    log.warn("Couldn't queue delivery of lead {}; the sweeper will retry", leadId, e);
                }
            }
        });
        return new Sent(lead, false);
    }

    /**
     * @param alreadyContacted the customer enquired about this listing recently; this is that earlier enquiry
     */
    public record Sent(Lead lead, boolean alreadyContacted) {
    }
}
