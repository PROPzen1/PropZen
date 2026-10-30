package com.propzen.queue;

/**
 * Hands work to the background workers. Returns as soon as the job is safely queued; the work itself
 * happens later, outside the web request.
 */
public interface JobQueue {

    <T> void send(JobType<T> type, T job);
}
