package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R1bTransparentRule implements ScoringRule {

    public static final String RULE_ID = "R1B_TRANSPARENT";

    private final ScoringProperties props;

    public R1bTransparentRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.DOM_ELEMENT_ADDED) {
            return Optional.empty();
        }
        Map<String, Object> payload = ctx.payload();
        if (PayloadHelper.isServerAllowlisted(payload) || !PayloadHelper.isOverlayPosition(payload)) {
            return Optional.empty();
        }
        Long zIndex = PayloadHelper.getLong(payload, "zIndex");
        Double coveragePct = PayloadHelper.getDouble(payload, "coveragePct");
        if (zIndex == null || zIndex < props.getR1MinZIndex()
            || coveragePct == null || coveragePct < props.getR1MinCoveragePct()) {
            return Optional.empty();
        }

        String pointerEvents = PayloadHelper.getString(payload, "pointerEvents");
        Double opacity = PayloadHelper.getDouble(payload, "opacity");
        boolean pointerNone = "none".equalsIgnoreCase(pointerEvents);
        boolean lowOpacity = opacity != null && opacity < props.getR1bMaxOpacity();
        if (!pointerNone && !lowOpacity) {
            return Optional.empty();
        }

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR1bTransparentPoints(),
            true,
            "Low-opacity or click-through overlay observed",
            "Overlay element also has low opacity or pointer-events: none"
        ));
    }
}
