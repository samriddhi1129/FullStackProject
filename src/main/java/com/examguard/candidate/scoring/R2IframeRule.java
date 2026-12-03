package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R2IframeRule implements ScoringRule {

    public static final String RULE_ID = "R2_IFRAME";

    private final ScoringProperties props;

    public R2IframeRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.IFRAME_ADDED) {
            return Optional.empty();
        }
        Map<String, Object> payload = ctx.payload();
        if (PayloadHelper.isServerAllowlisted(payload)) {
            return Optional.empty();
        }

        boolean crossOrigin = PayloadHelper.getBoolean(payload, "crossOrigin");
        Double coveragePct = PayloadHelper.getDouble(payload, "coveragePct");
        boolean largeCoverage = coveragePct != null && coveragePct >= props.getR2MinCoveragePct();

        if (!crossOrigin && !largeCoverage) {
            return Optional.empty();
        }

        String summary = String.format(
            "Embedded iframe element (crossOrigin=%s, coverage=%.1f%%) was added inside the exam container",
            crossOrigin, coveragePct != null ? coveragePct : 0.0
        );
        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR2IframePoints(),
            false,
            "Embedded iframe element observed",
            summary
        ));
    }
}
