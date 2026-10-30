package com.propzen.queue.internal.sqs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.propzen.queue.JobHandler;
import com.propzen.queue.JobQueue;
import com.propzen.queue.JobType;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;

/**
 * Sends real jobs through the local SQS stand-in (ElasticMQ must be running) and waits for the workers.
 */
// Own queue names, so workers left running by other test classes can't take this test's jobs.
@SpringBootTest(properties = {"propzen.queue.workers-enabled=true", "propzen.queue.name-prefix=propzen-test-jobqueue-"})
@ActiveProfiles("test")
class JobQueueIT {

    static final JobType<TestJob> ECHO = new JobType<>("test-echo", TestJob.class);
    static final JobType<TestJob> FLAKY = new JobType<>("test-flaky", TestJob.class);

    static final Set<String> handled = ConcurrentHashMap.newKeySet();
    static final Map<String, Integer> flakyAttempts = new ConcurrentHashMap<>();

    @Autowired
    private JobQueue jobs;

    @Test
    void aWorkerRunsEachQueuedJob() {
        String id = UUID.randomUUID().toString();

        jobs.send(ECHO, new TestJob(id));

        await().atMost(Duration.ofSeconds(15)).until(() -> handled.contains(id));
    }

    @Test
    void aFailedJobIsRetried() {
        String id = UUID.randomUUID().toString();

        jobs.send(FLAKY, new TestJob(id));

        await().atMost(Duration.ofSeconds(20)).until(() -> handled.contains("flaky:" + id));
        assertThat(flakyAttempts.get(id)).isEqualTo(2);
    }

    record TestJob(String id) {
    }

    @TestConfiguration
    static class TestHandlers {

        @Bean
        JobHandler<TestJob> echoHandler() {
            return new JobHandler<>() {
                @Override
                public JobType<TestJob> type() {
                    return ECHO;
                }

                @Override
                public void handle(TestJob job) {
                    handled.add(job.id());
                }
            };
        }

        // Fails the first time it sees each job, succeeds the second time.
        @Bean
        JobHandler<TestJob> flakyHandler() {
            return new JobHandler<>() {
                @Override
                public JobType<TestJob> type() {
                    return FLAKY;
                }

                @Override
                public void handle(TestJob job) {
                    if (flakyAttempts.merge(job.id(), 1, Integer::sum) == 1) {
                        throw new IllegalStateException("simulated failure");
                    }
                    handled.add("flaky:" + job.id());
                }
            };
        }
    }
}
