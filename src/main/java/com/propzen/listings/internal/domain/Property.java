package com.propzen.listings.internal.domain;

import com.propzen.listings.ListingEnums.PropertyType;
import com.propzen.listings.ListingEnums.Purpose;
import com.propzen.listings.ListingEnums.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A listing. The dealer and locality belong to other modules, so only their ids are stored.
 */
@Entity
@Table(name = "properties")
public class Property {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "posted_by", nullable = false, updatable = false)
    private Long postedBy;

    @Column(name = "locality_id", nullable = false)
    private Long localityId;

    @Column(nullable = false)
    private Purpose purpose;

    @Column(name = "property_type", nullable = false)
    private PropertyType propertyType;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String description;

    @Column(name = "address_line")
    private String addressLine;

    @Column(nullable = false)
    private Long price;

    @Column(name = "area_sqft", nullable = false)
    private Integer areaSqft;

    private Integer bhk;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    // Type-specific fields as JSON text, written into the jsonb column.
    @Column(nullable = false, columnDefinition = "jsonb")
    @ColumnTransformer(write = "?::jsonb")
    private String details;

    @Column(nullable = false)
    private Status status;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "paused_at")
    private Instant pausedAt;

    @Column(name = "sold_at")
    private Instant soldAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Property() {
        // for JPA
    }

    /** A new listing, submitted for review. There are no drafts. */
    public static Property submit(long dealerId, ListingContent content, Instant now) {
        var property = new Property();
        property.postedBy = dealerId;
        property.apply(content);
        property.status = Status.PENDING_REVIEW;
        property.submittedAt = now;
        return property;
    }

    /** Replaces the editable content (the whole form) of a listing waiting for review. */
    public void edit(ListingContent content) {
        require(status == Status.PENDING_REVIEW, "edit");
        apply(content);
    }

    /**
     * A rejected listing, fixed by the dealer, goes back to the review queue as if newly submitted. The old
     * decision is cleared; the caller checks the dealer has a free slot.
     */
    public void resubmit(ListingContent content, Instant now) {
        require(status == Status.REJECTED, "resubmit");
        apply(content);
        status = Status.PENDING_REVIEW;
        submittedAt = now;
        reviewedBy = null;
        reviewedAt = null;
        rejectionReason = null;
    }

    public void approve(long adminId, Instant now) {
        require(status == Status.PENDING_REVIEW, "approve");
        status = Status.ACTIVE;
        reviewedBy = adminId;
        reviewedAt = now;
        publishedAt = now;
    }

    public void reject(long adminId, String reason, Instant now) {
        require(status == Status.PENDING_REVIEW, "reject");
        status = Status.REJECTED;
        reviewedBy = adminId;
        reviewedAt = now;
        rejectionReason = reason;
    }

    /** Hidden from customers; keeps its slot. */
    public void pause(Instant now) {
        require(status == Status.ACTIVE, "pause");
        status = Status.PAUSED;
        pausedAt = now;
    }

    public void resume() {
        require(status == Status.PAUSED, "resume");
        status = Status.ACTIVE;
        pausedAt = null;
    }

    /** Sold or rented: final, and frees the slot. */
    public void markSold(Instant now) {
        require(status == Status.ACTIVE || status == Status.PAUSED, "mark as sold");
        status = Status.SOLD;
        pausedAt = null;
        soldAt = now;
    }

    // The service checks first and gives the user a clear error; this is the last line of defence.
    private void require(boolean allowed, String action) {
        if (!allowed) {
            throw new IllegalStateException("Can't " + action + " a listing that is " + status);
        }
    }

    private void apply(ListingContent content) {
        this.localityId = content.localityId();
        this.purpose = content.purpose();
        this.propertyType = content.propertyType();
        this.title = content.title();
        this.description = content.description();
        this.addressLine = content.addressLine();
        this.price = content.price();
        this.areaSqft = content.areaSqft();
        this.bhk = content.bhk();
        this.latitude = content.latitude();
        this.longitude = content.longitude();
        this.details = content.detailsJson();
    }

    public Long id() {
        return id;
    }

    public Long postedBy() {
        return postedBy;
    }

    public Long localityId() {
        return localityId;
    }

    public Purpose purpose() {
        return purpose;
    }

    public PropertyType propertyType() {
        return propertyType;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public Optional<String> addressLine() {
        return Optional.ofNullable(addressLine);
    }

    public Long price() {
        return price;
    }

    public Integer areaSqft() {
        return areaSqft;
    }

    public Optional<Integer> bhk() {
        return Optional.ofNullable(bhk);
    }

    public BigDecimal latitude() {
        return latitude;
    }

    public BigDecimal longitude() {
        return longitude;
    }

    public String detailsJson() {
        return details;
    }

    public Status status() {
        return status;
    }

    public Instant submittedAt() {
        return submittedAt;
    }

    public Optional<Long> reviewedBy() {
        return Optional.ofNullable(reviewedBy);
    }

    public Optional<Instant> reviewedAt() {
        return Optional.ofNullable(reviewedAt);
    }

    public Optional<String> rejectionReason() {
        return Optional.ofNullable(rejectionReason);
    }

    public Optional<Instant> publishedAt() {
        return Optional.ofNullable(publishedAt);
    }

    public Optional<Instant> pausedAt() {
        return Optional.ofNullable(pausedAt);
    }

    public Optional<Instant> soldAt() {
        return Optional.ofNullable(soldAt);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
