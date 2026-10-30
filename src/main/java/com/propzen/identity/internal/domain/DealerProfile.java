package com.propzen.identity.internal.domain;

import com.propzen.identity.DealerReviewException;
import com.propzen.identity.DealerStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Details only dealers have, and the admin review of them. Shares its id with the {@link Account}.
 * A new dealer starts in {@link DealerStatus#PENDING_REVIEW} and can't act as a dealer until approved.
 */
@Entity
@Table(name = "dealer_profiles")
public class DealerProfile {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    // Read-only link to the account (same module), used for the admin dealer list's filters and sorting.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", insertable = false, updatable = false)
    private Account account;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "rera_number", nullable = false)
    private String reraNumber;

    @Column(nullable = false)
    private DealerStatus status;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    // An admin's id; admins belong to the Admin module, so only the id is stored.
    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DealerProfile() {
        // for JPA
    }

    /**
     * A new dealer's profile, waiting for an admin.
     *
     * @param companyName already tidied; null if not given
     * @param reraNumber  already tidied (trimmed, capitals)
     */
    public static DealerProfile submittedFor(Account account, String companyName, String reraNumber, Instant now) {
        var profile = new DealerProfile();
        profile.accountId = account.id();
        profile.companyName = companyName;
        profile.reraNumber = Objects.requireNonNull(reraNumber);
        profile.status = DealerStatus.PENDING_REVIEW;
        profile.submittedAt = now;
        return profile;
    }

    /** An admin approves the dealer; only a pending application can be approved. */
    public void approve(long adminId, Instant now) {
        requirePending();
        status = DealerStatus.APPROVED;
        reviewedAt = now;
        reviewedBy = adminId;
        rejectionReason = null;
    }

    /** An admin rejects the dealer with a reason the dealer will see; only a pending application can be rejected. */
    public void reject(long adminId, String reason, Instant now) {
        requirePending();
        status = DealerStatus.REJECTED;
        reviewedAt = now;
        reviewedBy = adminId;
        rejectionReason = Objects.requireNonNull(reason);
    }

    /**
     * The dealer changes their business details. A rejected application goes back into the review queue;
     * a pending one keeps its place in the queue.
     *
     * @throws IllegalStateException if already approved: an approved profile is changed only through support
     */
    public void updateDetails(String companyName, String reraNumber, Instant now) {
        if (status == DealerStatus.APPROVED) {
            throw new IllegalStateException("Approved dealer details can't be changed here");
        }
        this.companyName = companyName;
        this.reraNumber = Objects.requireNonNull(reraNumber);
        if (status == DealerStatus.REJECTED) {
            status = DealerStatus.PENDING_REVIEW;
            submittedAt = now;
            reviewedAt = null;
            reviewedBy = null;
            rejectionReason = null;
        }
    }

    private void requirePending() {
        if (status != DealerStatus.PENDING_REVIEW) {
            throw new DealerReviewException.NotPending(status);
        }
    }

    public Long accountId() {
        return accountId;
    }

    public Account account() {
        return account;
    }

    public Optional<Instant> reviewedAt() {
        return Optional.ofNullable(reviewedAt);
    }

    public Optional<Long> reviewedBy() {
        return Optional.ofNullable(reviewedBy);
    }

    public Optional<String> companyName() {
        return Optional.ofNullable(companyName);
    }

    public String reraNumber() {
        return reraNumber;
    }

    public DealerStatus status() {
        return status;
    }

    public Instant submittedAt() {
        return submittedAt;
    }

    /** The admin's reason, shown to the dealer; present only when rejected. */
    public Optional<String> rejectionReason() {
        return Optional.ofNullable(rejectionReason);
    }
}
