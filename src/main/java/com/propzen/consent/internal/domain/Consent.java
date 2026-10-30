package com.propzen.consent.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/**
 * One person's agreement to one policy version. The account and policy are stored by id only: accounts
 * belong to the Identity module.
 */
@Entity
@Table(name = "consents")
public class Consent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "policy_version_id", nullable = false, updatable = false)
    private Long policyVersionId;

    @Column(name = "given_at", nullable = false, updatable = false)
    private Instant givenAt;

    @Column(name = "ip_address", updatable = false)
    private String ipAddress;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Consent() {
        // for JPA
    }

    public static Consent given(long accountId, long policyVersionId, Instant givenAt, String ipAddress) {
        var consent = new Consent();
        consent.accountId = accountId;
        consent.policyVersionId = policyVersionId;
        consent.givenAt = givenAt;
        consent.ipAddress = ipAddress;
        return consent;
    }

    public Long accountId() {
        return accountId;
    }

    public Long policyVersionId() {
        return policyVersionId;
    }

    public Instant givenAt() {
        return givenAt;
    }

    public String ipAddress() {
        return ipAddress;
    }
}
