package com.propzen.notifications;

/**
 * What a dealer is told about a new enquiry.
 *
 * @param customerPhone international format
 * @param message       the customer's message; null if they didn't write one (only sent by email; SMS stays short)
 */
public record NewLeadAlert(String listingTitle, String customerName, String customerPhone, String customerEmail, String message) {
}
