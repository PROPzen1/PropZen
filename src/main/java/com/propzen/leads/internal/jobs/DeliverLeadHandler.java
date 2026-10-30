package com.propzen.leads.internal.jobs;

import com.propzen.identity.ContactRoutes;
import com.propzen.identity.ContactRoutes.ContactRoute;
import com.propzen.identity.CustomerContacts;
import com.propzen.identity.CustomerContacts.CustomerContact;
import com.propzen.leads.internal.domain.Lead;
import com.propzen.leads.internal.domain.LeadsProperties;
import com.propzen.leads.internal.persistence.LeadDeliveryQueries;
import com.propzen.leads.internal.persistence.LeadRepository;
import com.propzen.listings.ListingLookups;
import com.propzen.listings.ListingLookups.ListingSummary;
import com.propzen.notifications.NewLeadAlert;
import com.propzen.notifications.Notifications;
import com.propzen.queue.JobHandler;
import com.propzen.queue.JobType;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Tells the dealer about a lead: claims it, hands the message to Notifications (which sends it and retries on its
 * own), then marks it delivered. A lead someone else claimed, or already delivered, is skipped, so running twice
 * sends one message. If it fails, the lead goes back to {@code new} for the sweeper to retry, and after
 * {@code maxAttempts} it's marked {@code failed}; either way it stays in the dealer's inbox.
 */
@Component
class DeliverLeadHandler implements JobHandler<DeliverLeadJob> {

    private static final Logger log = LoggerFactory.getLogger(DeliverLeadHandler.class);

    private final LeadDeliveryQueries delivery;
    private final LeadRepository leads;
    private final ContactRoutes dealerRoutes;
    private final CustomerContacts customers;
    private final ListingLookups listings;
    private final Notifications notifications;
    private final LeadsProperties properties;

    DeliverLeadHandler(LeadDeliveryQueries delivery, LeadRepository leads, ContactRoutes dealerRoutes, CustomerContacts customers,
                       ListingLookups listings, Notifications notifications, LeadsProperties properties) {
        this.delivery = delivery;
        this.leads = leads;
        this.dealerRoutes = dealerRoutes;
        this.customers = customers;
        this.listings = listings;
        this.notifications = notifications;
        this.properties = properties;
    }

    @Override
    public JobType<DeliverLeadJob> type() {
        return DeliverLeadJob.TYPE;
    }

    @Override
    public void handle(DeliverLeadJob job) {
        Optional<Integer> attempt = delivery.claim(job.leadId(), properties.staleClaim());
        if (attempt.isEmpty()) {
            return; // someone else has it, or it's done
        }
        try {
            Lead lead = leads.findById(job.leadId()).orElseThrow();
            ContactRoute dealer = dealerRoutes.forAccount(lead.dealerId()).orElseThrow();
            CustomerContact customer = customers.find(List.of(lead.customerId())).get(lead.customerId());
            ListingSummary listing = listings.summaries(List.of(lead.propertyId())).get(lead.propertyId());
            notifications.sendNewLead(dealer.channel(), dealer.to(), new NewLeadAlert(listing.title(), customer.name(), customer.phone(),
                    customer.email(), lead.message().orElse(null)));
            delivery.markDelivered(job.leadId());
        } catch (RuntimeException e) {
            if (attempt.get() >= properties.maxAttempts()) {
                delivery.markFailed(job.leadId());
                log.error("Lead {} couldn't be delivered after {} attempts; it stays in the dealer's inbox", job.leadId(), attempt.get(), e);
            } else {
                delivery.release(job.leadId());
                log.warn("Delivering lead {} failed (attempt {}); the sweeper will retry", job.leadId(), attempt.get(), e);
            }
        }
    }
}
