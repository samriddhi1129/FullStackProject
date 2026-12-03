package com.examguard.candidate.scoring;

import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;

public interface ScoringService {

    ScoringResult evaluateSignal(Signal signal, SessionContext ctx);

    Severity severityForScore(int score);
}
