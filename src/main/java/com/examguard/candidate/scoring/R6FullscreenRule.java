package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class R6FullscreenRule implements ScoringRule {

    public static final String RULE_ID = "R6_FULLSCREEN";

    private final ScoringProperties props;

    public R6FullscreenRule(ScoringProperties props) {
        this.props = props;
    }

    @Override
    public Optional<RuleHit> evaluate(Signal signal, SessionContext ctx) {
        if (signal.getType() != SignalType.FULLSCREEN_EXIT) {
            return Optional.empty();
        }

        return Optional.of(new RuleHit(
            RULE_ID,
            props.getR6FullscreenPoints(),
            false,
            "Fullscreen mode exited",
            "Browser exited fullscreen mode during the exam session"
        ));
    }
}
