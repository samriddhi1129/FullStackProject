package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R4VisibilityLongRule implements ScoringRule {

    public static final String RULE_ID = "R4_VIS_LONG";

    private final ScoringProperties props;

    public R4VisibilityLongRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.VISIBILITY_VISIBLE) {
            return Optional.empty();
        }
        Long hiddenForMs = PayloadHelper.getLong(ctx.payload(), "hiddenForMs");
        if (hiddenForMs == null || hiddenForMs <= props.getR4MinHiddenMs()) {
            return Optional.empty();
        }

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR4VisLongPoints(),
            false,
            "Extended page visibility change observed",
            String.format("Exam page remained hidden for %d ms before returning to visible", hiddenForMs)
        ));
    }
}
