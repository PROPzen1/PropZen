package com.propzen.queue.internal.sqs;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration(proxyBeanMethods = false)
class SqsConfiguration {

    @Bean(destroyMethod = "close")
    SqsClient sqsClient(QueueProperties properties) {
        var builder = SqsClient.builder().region(Region.of(properties.region()));
        if (properties.endpoint() != null) {
            // Local stand-in (ElasticMQ): it ignores credentials, but the SDK requires some.
            builder.endpointOverride(properties.endpoint())
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local")));
        } else {
            // In AWS the server's IAM role provides credentials; no keys are stored anywhere.
            builder.credentialsProvider(DefaultCredentialsProvider.builder().build());
        }
        return builder.build();
    }
}
