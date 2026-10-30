package com.propzen.queue.internal.sqs;

import com.propzen.queue.JobType;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * Finds the SQS queue for each job type (and creates it, with its dead-letter queue, where allowed).
 */
@Component
class Queues {

    private final SqsClient sqs;
    private final QueueProperties properties;
    private final Map<String, String> urls = new ConcurrentHashMap<>();

    Queues(SqsClient sqs, QueueProperties properties) {
        this.sqs = sqs;
        this.properties = properties;
    }

    String urlFor(JobType<?> type) {
        return urls.computeIfAbsent(properties.namePrefix() + type.name(), this::resolve);
    }

    private String resolve(String name) {
        if (!properties.createQueues()) {
            return sqs.getQueueUrl(request -> request.queueName(name)).queueUrl();
        }
        // Jobs that keep failing are moved to "<name>-dlq" instead of retrying forever.
        String deadLetterUrl = sqs.createQueue(request -> request.queueName(name + "-dlq")).queueUrl();
        String deadLetterArn = sqs.getQueueAttributes(request -> request
                        .queueUrl(deadLetterUrl)
                        .attributeNames(QueueAttributeName.QUEUE_ARN))
                .attributes().get(QueueAttributeName.QUEUE_ARN);
        String redrivePolicy = """
                {"maxReceiveCount":"%d","deadLetterTargetArn":"%s"}""".formatted(properties.maxReceives(), deadLetterArn);

        String url = sqs.createQueue(request -> request.queueName(name)).queueUrl();
        sqs.setQueueAttributes(request -> request
                .queueUrl(url)
                .attributes(Map.of(QueueAttributeName.REDRIVE_POLICY, redrivePolicy)));
        return url;
    }
}
