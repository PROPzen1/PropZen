package com.propzen.queue.internal.sqs;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Queue settings, under {@code propzen.queue}.
 *
 * @param endpoint        SQS address; set locally to ElasticMQ (http://localhost:9324), left empty in AWS
 * @param region          AWS region (Mumbai)
 * @param namePrefix      added to every queue name so environments never share queues,
 *                        e.g. {@code propzen-local-}, {@code propzen-test-}, {@code propzen-prod-}
 * @param createQueues    create missing queues at startup; true locally, false in AWS where queues are set up separately
 * @param workersEnabled  run background workers in this process
 * @param maxReceives     deliveries before a failing job is moved to the dead-letter queue
 * @param retryBaseDelay  wait before the first retry; each further retry waits twice as long
 * @param maxRetryDelay   the longest wait between retries
 * @param pollWait        how long one "any jobs?" request waits for a job before returning empty (long polling)
 */
@Validated
@ConfigurationProperties("propzen.queue")
public record QueueProperties(
        URI endpoint,
        @DefaultValue("ap-south-1") @NotBlank String region,
        @NotBlank String namePrefix,
        @DefaultValue("false") boolean createQueues,
        @DefaultValue("true") boolean workersEnabled,
        @DefaultValue("5") @Positive int maxReceives,
        @DefaultValue("30s") Duration retryBaseDelay,
        @DefaultValue("15m") Duration maxRetryDelay,
        @DefaultValue("20s") Duration pollWait) {
}
