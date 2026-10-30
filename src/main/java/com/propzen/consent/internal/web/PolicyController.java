package com.propzen.consent.internal.web;

import com.propzen.consent.Consents;
import com.propzen.consent.Policy;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The policies a new user must accept. Sign-up forms show these and send back their ids.
 */
@RestController
@RequestMapping("/api/v1/policies")
class PolicyController {

    private final Consents consents;

    PolicyController(Consents consents) {
        this.consents = consents;
    }

    @GetMapping("/current")
    List<Policy> current() {
        return consents.currentPolicies();
    }
}
