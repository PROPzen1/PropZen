package com.propzen.leads.internal.jobs;

import com.propzen.queue.JobType;

/**
 * Tell the dealer about one saved lead.
 */
public record DeliverLeadJob(long leadId) {

    public static final JobType<DeliverLeadJob> TYPE = new JobType<>("leads-deliver", DeliverLeadJob.class);
}
