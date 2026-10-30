package com.propzen.notifications.internal;

/**
 * The wording of account alerts. SMS text must later match the templates registered for DLT.
 */
final class AlertMessages {

    private AlertMessages() {
    }

    static String sms(AccountAlertJob job) {
        return switch (job.kind()) {
            case PASSWORD_CHANGED -> "Your Propzen password was just changed and you were logged out on other devices. "
                    + "If this wasn't you, reset your password now and contact Propzen support.";
            case DEALER_APPROVED -> "Your Propzen dealer profile has been approved. You can now post listings.";
            case DEALER_REJECTED -> "Your Propzen dealer profile wasn't approved: %s. Log in to update your details and resubmit."
                    .formatted(sentence(job.reason()));
            case LISTING_APPROVED -> "Your Propzen listing \"%s\" is approved and now live.".formatted(job.listingTitle());
            case LISTING_REJECTED -> "Your Propzen listing \"%s\" wasn't approved: %s. Log in to fix it and resubmit."
                    .formatted(job.listingTitle(), sentence(job.reason()));
        };
    }

    // The admin's reason sits mid-sentence before ". Log in…", so drop its own closing full stop.
    static String sentence(String reason) {
        return reason.strip().replaceAll("[.\\s]+$", "");
    }

    static String emailSubject(AccountAlertJob job) {
        return switch (job.kind()) {
            case PASSWORD_CHANGED -> "Your Propzen password was changed";
            case DEALER_APPROVED -> "Your Propzen dealer profile is approved";
            case DEALER_REJECTED -> "Your Propzen dealer profile needs changes";
            case LISTING_APPROVED -> "Your listing is live on Propzen";
            case LISTING_REJECTED -> "Your Propzen listing needs changes";
        };
    }

    static String emailText(AccountAlertJob job) {
        return switch (job.kind()) {
            case PASSWORD_CHANGED -> """
                    Your Propzen password was just changed, and you were logged out on your other devices.

                    If this was you, there's nothing more to do.
                    If it wasn't you, reset your password now using "Forgot password" and contact Propzen support.
                    """;
            case DEALER_APPROVED -> """
                    Good news: your Propzen dealer profile has been approved.

                    You can now post listings and receive enquiries from customers.
                    """;
            case DEALER_REJECTED -> """
                    Your Propzen dealer profile wasn't approved yet.

                    Reason: %s

                    Log in to Propzen, update your details and resubmit; we'll review them again.
                    """.formatted(job.reason());
            case LISTING_APPROVED -> """
                    Good news: your listing "%s" has been approved and is now live on Propzen.

                    You can pause it or mark it sold or rented from your dashboard at any time.
                    """.formatted(job.listingTitle());
            case LISTING_REJECTED -> """
                    Your listing "%s" wasn't approved yet.

                    Reason: %s

                    Log in to Propzen, fix the listing and resubmit it; we'll review it again.
                    """.formatted(job.listingTitle(), job.reason());
        };
    }
}
