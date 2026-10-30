package com.propzen.queue;

/**
 * A kind of background job. Each type gets its own queue, so a backlog or failure in one
 * (say, photo processing) never delays another (say, sending login codes).
 *
 * @param name    short name, used for the queue name, e.g. {@code notifications-send-code}
 * @param payload the record class holding the job's data
 */
public record JobType<T>(String name, Class<T> payload) {

    public JobType {
        if (!name.matches("^[a-z0-9-]{1,60}$")) {
            throw new IllegalArgumentException("Job type names use lowercase letters, digits and dashes: " + name);
        }
    }
}
