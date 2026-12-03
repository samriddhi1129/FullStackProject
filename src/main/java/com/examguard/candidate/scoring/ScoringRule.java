package com.examguard.candidate.scoring;

import com.examguard.common.domain.Signal;
import java.util.Optional;

public interface ScoringRule {

    Optional<RuleHit> evaluate(Signal signal, SessionContext ctx);
}
