package com.propzen.notifications.internal;

import com.propzen.notifications.CodePurpose;

/**
 * The wording of one-time code messages. SMS text must later match the templates registered for DLT.
 */
final class CodeMessages {

    private CodeMessages() {
    }

    static String smsText(String code, CodePurpose purpose) {
        return "%s is your Propzen %s code. It expires in 10 minutes. Never share it with anyone."
                .formatted(code, describe(purpose));
    }

    static String emailSubject(CodePurpose purpose) {
        return "Your Propzen %s code".formatted(describe(purpose));
    }

    static String emailText(String code, CodePurpose purpose) {
        return """
                Your Propzen %s code is %s

                It expires in 10 minutes. Never share it with anyone; Propzen will never ask for it.
                If you didn't request this code, you can ignore this email.
                """.formatted(describe(purpose), code);
    }

    private static String describe(CodePurpose purpose) {
        return switch (purpose) {
            case SIGN_UP -> "sign-up";
            case LOGIN -> "login";
            case PASSWORD_RESET -> "password reset";
        };
    }
}
