package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R3TamperRule implements ScoringRule {

    public static final String RULE_ID = "R3_TAMPER";

    private final ScoringProperties props;

    public R3TamperRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.DOM_ATTR_CHANGED) {
            return Optional.empty();
        }
        Map<String, Object> payload = ctx.payload();
        if (!PayloadHelper.getBoolean(payload, "protectedTarget")) {
            return Optional.empty();
        }

        String attr = PayloadHelper.getString(payload, "attribute");
        String summary = attr != null && !attr.isBlank()
            ? String.format("Attribute '%s' changed on a protected exam container element", attr)
            : "Attribute changed on a protected exam container element";

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR3TamperPoints(),
            false,
            "Protected exam element attribute changed",
            summary
        ));
    }
}
