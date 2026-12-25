package com.koinonia.privacy.api;

import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.ConsentEvent.Origin;
import com.koinonia.privacy.model.ConsentStatus;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.PrivacyChoices;
import com.koinonia.privacy.usecase.DecidePrivacyUseCase;
import com.koinonia.privacy.usecase.ReadPolicyUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The policy, and what each person decides about their own data. */
@RestController
@RequestMapping("/api/v1")
class PrivacyController {
    private final ReadPolicyUseCase readPolicy;
    private final DecidePrivacyUseCase decidePrivacy;

    PrivacyController(ReadPolicyUseCase readPolicy, DecidePrivacyUseCase decidePrivacy) {
        this.readPolicy = readPolicy;
        this.decidePrivacy = decidePrivacy;
    }

    @GetMapping("/privacy/policy")
    PolicyResponse policy() {
        final Policy policy = readPolicy.current();
        return new PolicyResponse(policy.version(), policy.title(), policy.body(), policy.publishedAt());
    }

    @GetMapping("/me/privacy")
    PrivacyResponse view(Principal principal) {
        return PrivacyResponse.of(decidePrivacy.view(principal.getName()));
    }

    @PutMapping("/me/privacy/{purpose}")
    PrivacyResponse decide(Principal principal, @PathVariable Purpose purpose,
                           @Valid @RequestBody DecisionRequest decision, HttpServletRequest request) {
        // The web has a session; only the mobile application sends a token.
        final Origin origin = request.getHeader(HttpHeaders.AUTHORIZATION) == null ? Origin.WEB : Origin.MOBILE;
        return PrivacyResponse.of(decidePrivacy.decide(principal.getName(), purpose, decision.granted(),
                decision.policyVersion(), origin));
    }

    /** @param policyVersion version that the person was reading; only needed to accept */
    record DecisionRequest(@NotNull(message = "Indica si lo autorizas.") Boolean granted, Integer policyVersion) {
    }

    record PolicyResponse(int version, String title, String body, Instant publishedAt) {
    }

    /** @param policyVersion {@code null} while the church has not published a policy */
    record PrivacyResponse(Integer policyVersion, List<ChoiceResponse> choices, List<EventResponse> history) {
        static PrivacyResponse of(PrivacyChoices choices) {
            return new PrivacyResponse(choices.currentPolicy().map(Policy::version).orElse(null),
                    Arrays.stream(Purpose.values()).map(purpose -> new ChoiceResponse(purpose, purpose.audience(),
                            purpose.parent(), choices.status(purpose))).toList(),
                    choices.history().reversed().stream().map(event -> new EventResponse(event.purpose(),
                            event.granted(), event.policyVersion(), event.origin(), event.decidedAt())).toList());
        }
    }

    record ChoiceResponse(Purpose purpose, Purpose.Audience audience, Purpose requires, ConsentStatus status) {
    }

    record EventResponse(Purpose purpose, boolean granted, int policyVersion, Origin origin, Instant at) {
    }
}
