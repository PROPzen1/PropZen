package com.propzen.admin.internal.domain;

import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin from the command line, then the app exits (no web server starts):
 * <pre>
 * java -jar propzen.jar --create-admin --email=you@propzen.in --name="Your Name" --phone=9876543210
 * </pre>
 * Refuses if any admin already exists. Sets no password: the admin sets their own with an SMS code, so no
 * password is ever printed or logged.
 */
@Component
class CreateAdminCommand implements ApplicationRunner, ExitCodeGenerator {

    static final String OPTION = "create-admin";

    private final AdminCreator creator;
    private int exitCode;

    CreateAdminCommand(AdminCreator creator) {
        this.creator = creator;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption(OPTION)) {
            return;
        }
        try {
            Admin admin = creator.createFirst(single(args, "email"), single(args, "name"), single(args, "phone"));
            System.out.printf("%nAdmin created: %s (%s).%nNext: open the admin panel, choose \"Set your password\", and enter %s.%n"
                    + "A code will be sent by SMS to %s.%n%n", admin.name(), admin.email(), admin.email(), admin.phone());
        } catch (RuntimeException e) {
            exitCode = 1;
            System.err.printf("%nCould not create the admin: %s%n%n", e.getMessage());
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }
}
