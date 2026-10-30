package com.propzen.queue;

/**
 * Does one type of background job. Declare an implementation as a Spring bean and the queue module
 * starts a worker for it.
 *
 * <p>If {@link #handle} throws, the job is retried later with growing gaps; after several failures it is
 * moved aside to a dead-letter queue for inspection. Jobs can occasionally be delivered twice, so handling
 * the same job again must be harmless.
 */
public interface JobHandler<T> {

    JobType<T> type();

    void handle(T job) throws Exception;
}
