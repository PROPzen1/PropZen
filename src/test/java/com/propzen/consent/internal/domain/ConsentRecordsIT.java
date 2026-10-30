package com.propzen.consent.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import com.propzen.consent.PolicyType;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The database keeps policy texts and consents as permanent records.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConsentRecordsIT {

    @Autowired
    private Consents consents;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvcTester mvc;

    private long accountId;
    private List<Long> policyIds;

    @BeforeEach
    void createAccountWithConsents() {
        String phone = "+9198" + ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999);
        accountId = jdbc.queryForObject("""
                insert into accounts (phone, full_name, email, password_hash, phone_verified_at)
                values (?, 'Asha Rao', ?, 'not-a-real-hash', now()) returning id""", Long.class, phone, phone.substring(1) + "@example.com");
        policyIds = consents.currentPolicies().stream().map(Policy::id).toList();
        consents.recordAcceptance(accountId, policyIds, java.time.Instant.now(), "10.0.0.1");
    }

    @Test
    void currentPoliciesAreTheDraftTermsAndPrivacyPolicy() {
        assertThat(consents.currentPolicies())
                .extracting(Policy::type, Policy::version)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(PolicyType.TERMS, "draft-1"),
                        org.assertj.core.groups.Tuple.tuple(PolicyType.PRIVACY, "draft-1"));
        assertThat(consents.currentPolicies()).allSatisfy(policy -> assertThat(policy.content()).startsWith("DRAFT - NOT FOR LAUNCH"));
    }

    @Test
    void theCurrentPoliciesEndpointListsThem() {
        assertThat(mvc.get().uri("/api/v1/policies/current")).hasStatusOk()
                .bodyJson().extractingPath("$[*].type").asArray().containsExactly("TERMS", "PRIVACY");
    }

    @Test
    void onlyTheExactCurrentSetCounts() {
        assertThat(consents.areExactlyCurrent(policyIds)).isTrue();
        assertThat(consents.areExactlyCurrent(policyIds.subList(0, 1))).isFalse();
        assertThat(consents.areExactlyCurrent(List.of(policyIds.get(0), policyIds.get(0)))).isFalse();
        assertThat(consents.areExactlyCurrent(List.of(policyIds.get(0), policyIds.get(1), -1L))).isFalse();
    }

    @Test
    void publishedPolicyTextsCantBeEdited() {
        assertThatThrownBy(() -> jdbc.update("update policy_versions set content = 'changed' where id = ?", policyIds.get(0)))
                .hasMessageContaining("publish a new version instead");
    }

    @Test
    void consentsCantBeDeleted() {
        assertThatThrownBy(() -> jdbc.update("delete from consents where account_id = ?", accountId))
                .hasMessageContaining("set withdrawn_at instead");
    }

    @Test
    void consentsCanOnlyBeWithdrawnOnce() {
        jdbc.update("update consents set withdrawn_at = now() where account_id = ?", accountId);

        assertThatThrownBy(() -> jdbc.update("update consents set withdrawn_at = now() where account_id = ?", accountId))
                .hasMessageContaining("only change allowed");
        assertThatThrownBy(() -> jdbc.update("update consents set ip_address = 'x' where account_id = ?", accountId))
                .hasMessageContaining("only change allowed");
    }
}
