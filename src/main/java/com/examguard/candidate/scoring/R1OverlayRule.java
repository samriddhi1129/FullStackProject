package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R1OverlayRule implements ScoringRule {

    public static final String RULE_ID = "R1_OVERLAY";

    private final ScoringProperties props;

    public R1OverlayRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.DOM_ELEMENT_ADDED) {
            return Optional.empty();
        }
        Map<String, Object> payload = ctx.payload();
        if (PayloadHelper.isServerAllowlisted(payload)) {
            return Optional.empty();
        }
        if (!PayloadHelper.isOverlayPosition(payload)) {
            return Optional.empty();
        }
        Long zIndex = PayloadHelper.getLong(payload, "zIndex");
        Double coveragePct = PayloadHelper.getDouble(payload, "coveragePct");
        if (zIndex == null || zIndex < props.getR1MinZIndex()) {
            return Optional.empty();
        }
        if (coveragePct == null || coveragePct < props.getR1MinCoveragePct()) {
            return Optional.empty();
        }

        String position = PayloadHelper.getString(payload, "position");
        String summary = String.format(
            "Positioned DOM element (%s, z-index %d, %.1f%% viewport coverage) appeared above exam content",
            position, zIndex, coveragePct
        );
        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR1OverlayPoints(),
            false,
            "High z-index overlay element observed",
            summary
        ));
    }
}
