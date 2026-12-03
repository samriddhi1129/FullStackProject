package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R5BlurLongRule implements ScoringRule {

    public static final String RULE_ID = "R5_BLUR_LONG";

    private final ScoringProperties props;

    public R5BlurLongRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.WINDOW_FOCUS) {
            return Optional.empty();
        }
        Long blurredForMs = PayloadHelper.getLong(ctx.payload(), "blurredForMs");
        if (blurredForMs == null || blurredForMs <= props.getR5MinBlurredMs()) {
            return Optional.empty();
        }

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR5BlurLongPoints(),
            false,
            "Extended window focus loss observed",
            String.format("Exam window remained unfocused for %d ms before regaining focus", blurredForMs)
        ));
    }
}
