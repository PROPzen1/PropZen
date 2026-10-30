package com.propzen.queue.internal.sqs;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetryDelayTests {

    private final QueueWorkers workers = new QueueWorkers(null, null,
            new QueueProperties(null, "ap-south-1", "test-", false, false, 5,
                    Duration.ofSeconds(30), Duration.ofMinutes(15), Duration.ofSeconds(20)),
            null, List.of());

    @Test
    void doublesTheWaitAfterEachFailureUpToTheMaximum() {
        assertThat(workers.retryDelay(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(workers.retryDelay(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(workers.retryDelay(3)).isEqualTo(Duration.ofMinutes(2));
        assertThat(workers.retryDelay(4)).isEqualTo(Duration.ofMinutes(4));
        assertThat(workers.retryDelay(6)).isEqualTo(Duration.ofMinutes(15));
        assertThat(workers.retryDelay(100)).isEqualTo(Duration.ofMinutes(15));
    }
}
