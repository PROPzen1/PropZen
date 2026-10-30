package com.propzen;

import java.util.Arrays;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PropzenApplication {

    // A one-off job from the command line (such as --create-admin) runs without a web server or background workers,
    // then exits.
    private static final String CREATE_ADMIN = "--create-admin";

    public static void main(String[] args) {
        var app = new SpringApplication(PropzenApplication.class);
        boolean oneOffCommand = Arrays.asList(args).contains(CREATE_ADMIN);
        if (oneOffCommand) {
            app.setWebApplicationType(WebApplicationType.NONE);
            app.setDefaultProperties(Map.of("propzen.queue.workers-enabled", "false"));
        }
        var context = app.run(args);
        if (oneOffCommand) {
            System.exit(SpringApplication.exit(context));
        }
    }
}
