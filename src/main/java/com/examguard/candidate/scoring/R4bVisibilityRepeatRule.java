package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R4bVisibilityRepeatRule implements ScoringRule {

    public static final String RULE_ID = "R4B_VIS_REPEAT";

    private final ScoringProperties props;

    public R4bVisibilityRepeatRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.VISIBILITY_HIDDEN) {
            return Optional.empty();
        }
        if (ctx.recentVisibilityHiddenCount() < props.getR4bMinCount()) {
            return Optional.empty();
        }

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR4bVisRepeatPoints(),
            true,
            "Repeated visibility-hidden transitions observed",
            String.format(
                "Observed %d visibility-hidden transitions within %d seconds",
                ctx.recentVisibilityHiddenCount(),
                props.getR4bWindowSeconds()
            )
        ));
    }
}
