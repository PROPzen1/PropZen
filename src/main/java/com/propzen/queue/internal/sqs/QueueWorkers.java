package com.propzen.queue.internal.sqs;

import com.propzen.queue.JobHandler;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs one worker per {@link JobHandler}. Each worker repeatedly asks SQS for jobs, runs them, and
 * deletes each job once it succeeds. A job that fails is left on the queue and comes back after a
 * growing wait (30s, 1m, 2m, ... up to 15m); after {@code maxReceives} tries SQS moves it to the
 * dead-letter queue.
 */
@Component
class QueueWorkers implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(QueueWorkers.class);
    private static final int BATCH_SIZE = 10;
    private static final Duration PAUSE_AFTER_SQS_ERROR = Duration.ofSeconds(5);

    private final SqsClient sqs;
    private final Queues queues;
    private final QueueProperties properties;
    private final JsonMapper json;
    private final List<JobHandler<?>> handlers;
    private final List<Thread> threads = new ArrayList<>();
    private volatile boolean running;

    QueueWorkers(SqsClient sqs, Queues queues, QueueProperties properties, JsonMapper json, List<JobHandler<?>> handlers) {
        this.sqs = sqs;
        this.queues = queues;
        this.properties = properties;
        this.json = json;
        this.handlers = handlers;
    }

    @Override
    public void start() {
        if (!properties.workersEnabled()) {
            log.info("Background workers are disabled in this process");
            return;
        }
        running = true;
        for (JobHandler<?> handler : handlers) {
            threads.add(Thread.ofVirtual().name("worker-" + handler.type().name()).start(() -> work(handler)));
        }
        log.info("Started {} background worker(s)", threads.size());
    }

    @Override
    public void stop() {
        running = false;
        threads.forEach(Thread::interrupt);
        threads.clear();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private <T> void work(JobHandler<T> handler) {
        while (running) {
            try {
                String url = queues.urlFor(handler.type());
                List<Message> messages = sqs.receiveMessage(request -> request
                        .queueUrl(url)
                        .maxNumberOfMessages(BATCH_SIZE)
                        .waitTimeSeconds((int) properties.pollWait().toSeconds())
                        .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT))
                        .messages();
                for (Message message : messages) {
                    process(handler, url, message);
                }
            } catch (Exception e) {
                if (!running) {
                    return;
                }
                log.warn("Worker for {} couldn't reach the queue; retrying shortly", handler.type().name(), e);
                sleep(PAUSE_AFTER_SQS_ERROR);
            }
        }
    }

    private <T> void process(JobHandler<T> handler, String url, Message message) {
        int receiveCount = Integer.parseInt(message.attributes().getOrDefault(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT, "1"));
        try {
            T job = json.readValue(message.body(), handler.type().payload());
            handler.handle(job);
            sqs.deleteMessage(request -> request.queueUrl(url).receiptHandle(message.receiptHandle()));
        } catch (Exception e) {
            Duration retryIn = retryDelay(receiveCount);
            log.warn("Job {} on {} failed (attempt {} of {}); retrying in {}",
                    message.messageId(), handler.type().name(), receiveCount, properties.maxReceives(), retryIn, e);
            sqs.changeMessageVisibility(request -> request
                    .queueUrl(url)
                    .receiptHandle(message.receiptHandle())
                    .visibilityTimeout((int) retryIn.toSeconds()));
        }
    }

    // 1st retry after the base delay, then doubling each time, capped at the maximum.
    Duration retryDelay(int receiveCount) {
        long factor = 1L << Math.min(Math.max(receiveCount - 1, 0), 20);
        Duration delay = properties.retryBaseDelay().multipliedBy(factor);
        return delay.compareTo(properties.maxRetryDelay()) > 0 ? properties.maxRetryDelay() : delay;
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
