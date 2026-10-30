package com.propzen.notifications;

/**
 * Sends messages to users. Every method only queues the message and returns straight away; a background
 * worker does the actual sending, so a slow SMS or email provider never slows down a web request.
 */
public interface Notifications {

    /**
     * @param channel SMS for Indian numbers, email otherwise
     * @param to      phone in international format, or email address
     */
    void sendOneTimeCode(Channel channel, String to, String code, CodePurpose purpose);

    /**
     * Tells the account owner their password was just changed, so they notice if it wasn't them.
     *
     * @param to phone in international format, or email address
     */
    void sendPasswordChangedAlert(Channel channel, String to);

    /** Tells a dealer an admin approved them and they can start listing. */
    void sendDealerApproved(Channel channel, String to);

    /** Tells a dealer an admin rejected them, with the reason, so they can fix their details. */
    void sendDealerRejected(Channel channel, String to, String reason);

    /** Tells a dealer their listing was approved and is now live. */
    void sendListingApproved(Channel channel, String to, String listingTitle);

    /** Tells a dealer their listing wasn't approved, with the reason, so they can fix and resubmit it. */
    void sendListingRejected(Channel channel, String to, String listingTitle, String reason);

    /** Tells a dealer a customer enquired about one of their listings, with the customer's contact details. */
    void sendNewLead(Channel channel, String to, NewLeadAlert lead);
}
