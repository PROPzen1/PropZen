package com.propzen.consent.internal.domain;

import com.propzen.consent.Policy;
import com.propzen.consent.PolicyType;
import com.propzen.shared.persistence.LowercaseEnumConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * A published policy text. Never changed after publishing; the database refuses edits.
 */
@Entity
@Immutable
@Table(name = "policy_versions")
public class PolicyVersion {

    @Id
    private Long id;

    @Convert(converter = PolicyTypeConverter.class)
    @Column(name = "policy_type", nullable = false)
    private PolicyType type;

    @Column(nullable = false)
    private String version;

    @Column(nullable = false)
    private String content;

    @Column(name = "content_sha256", nullable = false)
    private String contentSha256;

    @Column(name = "effective_from", nullable = false)
    private Instant effectiveFrom;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PolicyVersion() {
        // for JPA
    }

    public Long id() {
        return id;
    }

    public PolicyType type() {
        return type;
    }

    public Instant effectiveFrom() {
        return effectiveFrom;
    }

    public Policy toPolicy() {
        return new Policy(id, type, version, effectiveFrom, content);
    }

    @Converter
    static class PolicyTypeConverter extends LowercaseEnumConverter<PolicyType> {
        PolicyTypeConverter() {
            super(PolicyType.class);
        }
    }
}
