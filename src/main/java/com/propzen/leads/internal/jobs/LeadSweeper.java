package com.propzen.leads.internal.jobs;

import com.propzen.leads.internal.domain.LeadsProperties;
import com.propzen.leads.internal.persistence.LeadDeliveryQueries;
import com.propzen.queue.JobQueue;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Every few minutes, re-queues leads left undelivered: saved but never queued (for example the server stopped right
 * after saving), given back after a failed attempt, or claimed by a worker that stopped part-way. Safe on several
 * servers at once: delivery claims each lead, so a lead queued twice is still delivered once.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "propzen.leads.sweeper-enabled", havingValue = "true", matchIfMissing = true)
class LeadSweeper {

    private static final Logger log = LoggerFactory.getLogger(LeadSweeper.class);
    private static final int BATCH = 100;

    private final LeadDeliveryQueries delivery;
    private final JobQueue jobs;
    private final LeadsProperties properties;

    LeadSweeper(LeadDeliveryQueries delivery, JobQueue jobs, LeadsProperties properties) {
        this.delivery = delivery;
        this.jobs = jobs;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${propzen.leads.sweep-every:2m}", initialDelayString = "${propzen.leads.sweep-every:2m}")
    void sweep() {
        try {
            List<Long> leftBehind = delivery.leftBehind(properties.sweepAfter(), properties.staleClaim(), BATCH);
            leftBehind.forEach(id -> jobs.send(DeliverLeadJob.TYPE, new DeliverLeadJob(id)));
            if (!leftBehind.isEmpty()) {
                log.info("Re-queued {} undelivered lead(s)", leftBehind.size());
            }
        } catch (RuntimeException e) {
            log.warn("Lead sweep failed; trying again next time", e);
        }
    }
}
