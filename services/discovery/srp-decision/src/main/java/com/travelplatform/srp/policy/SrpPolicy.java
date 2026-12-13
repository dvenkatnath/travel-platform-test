package com.travelplatform.srp.policy;

import java.util.List;
import java.util.Objects;

/**
 * Everything that decides one bank's results page.
 *
 * @param markupRules checked in order; the first match wins, otherwise {@code defaultMarkup} applies
 * @param promotions  every live, matching promotion is considered; the biggest discount wins (no stacking)
 */
public record SrpPolicy(Strategy strategy, MarkupRule defaultMarkup, List<MarkupRule> markupRules,
                        List<Promotion> promotions, Guardrails guardrails) {

    public SrpPolicy {
        Objects.requireNonNull(strategy, "strategy");
        defaultMarkup = defaultMarkup == null ? new MarkupRule("default", null, null, null) : defaultMarkup;
        markupRules = markupRules == null ? List.of() : List.copyOf(markupRules);
        promotions = promotions == null ? List.of() : List.copyOf(promotions);
        guardrails = guardrails == null ? new Guardrails(null, null, null) : guardrails;
    }
}
