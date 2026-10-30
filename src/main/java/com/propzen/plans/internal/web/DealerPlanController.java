package com.propzen.plans.internal.web;

import static com.propzen.shared.web.ApiExceptionHandler.problem;

import com.propzen.plans.Plans;
import com.propzen.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in dealer's plan. Only callers with the dealer role reach this.
 */
@RestController
class DealerPlanController {

    private final Plans plans;

    DealerPlanController(Plans plans) {
        this.plans = plans;
    }

    /** The active plan, or {@code 404 no_plan} while the dealer is waiting for approval. */
    @GetMapping("/api/v1/dealer/plan")
    ResponseEntity<?> current(@AuthenticationPrincipal Jwt jwt) {
        return plans.currentPlan(CurrentUser.from(jwt).accountId())
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(problem(HttpStatus.NOT_FOUND, "no_plan", "You'll get the Free plan once your dealer profile is approved.")));
    }
}
