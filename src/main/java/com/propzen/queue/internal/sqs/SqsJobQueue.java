package com.propzen.queue.internal.sqs;

import com.propzen.queue.JobQueue;
import com.propzen.queue.JobType;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sqs.SqsClient;
import tools.jackson.databind.json.JsonMapper;

@Service
class SqsJobQueue implements JobQueue {

    private final SqsClient sqs;
    private final Queues queues;
    private final JsonMapper json;

    SqsJobQueue(SqsClient sqs, Queues queues, JsonMapper json) {
        this.sqs = sqs;
        this.queues = queues;
        this.json = json;
    }

    @Override
    public <T> void send(JobType<T> type, T job) {
        String body = json.writeValueAsString(job);
        sqs.sendMessage(request -> request.queueUrl(queues.urlFor(type)).messageBody(body));
    }
}
