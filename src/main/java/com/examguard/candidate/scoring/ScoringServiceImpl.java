package com.examguard.candidate.scoring;

import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class ScoringServiceImpl implements ScoringService {

    private final List<ScoringRule> rules;
    private final ScoringProperties props;

    public ScoringServiceImpl(List<ScoringRule> rules, ScoringProperties props) {
        this.rules = rules;
        this.props = props;
    }

    @Override
    public ScoringResult evaluateSignal(Signal signal, SessionContext ctx) {
        if (signal.getType() == SignalType.DOM_ELEMENT_REMOVED) {
            return ScoringResult.benign();
        }
        if ((signal.getType() == SignalType.DOM_ELEMENT_ADDED || signal.getType() == SignalType.IFRAME_ADDED)
            && PayloadHelper.isServerAllowlisted(ctx.payload())) {
            return ScoringResult.benign();
        }
        if (signal.getType() == SignalType.DOM_ELEMENT_ADDED) {
            Double coverage = PayloadHelper.getDouble(ctx.payload(), "coveragePct");
            if (coverage != null && coverage < props.getBenignMaxCoveragePct()) {
                return ScoringResult.benign();
            }
        }

        List<RuleHit> hits = rules.stream()
            .map(rule -> rule.evaluate(signal, ctx))
            .flatMap(Optional::stream)
            .toList();

        if (hits.isEmpty()) {
            return ScoringResult.benign();
        }

        RuleHit highestBase = hits.stream()
            .filter(h -> !h.additive())
            .max(Comparator.comparingInt(RuleHit::points))
            .orElse(null);

        int additivePoints = hits.stream()
            .filter(RuleHit::additive)
            .mapToInt(RuleHit::points)
            .sum();

        RuleHit primary = highestBase != null ? highestBase : hits.get(0);
        int totalScore = (highestBase != null ? highestBase.points() : 0) + additivePoints;
        if (totalScore <= 0) {
            return ScoringResult.benign();
        }

        String selector = PayloadHelper.getString(ctx.payload(), "selector");
        String summary = primary.summary();
        if (highestBase != null && additivePoints > 0) {
            summary = summary + " (additional transparent/click-through attributes observed)";
        }

        return new ScoringResult(
            totalScore,
            primary.ruleId(),
            severityForScore(totalScore),
            primary.title(),
            summary,
            selector != null && !selector.isBlank() ? selector : null
        );
    }

    @Override
    public Severity severityForScore(int score) {
        if (score < props.getLowThreshold()) {
            return Severity.NONE;
        }
        if (score < props.getMediumThreshold()) {
            return Severity.LOW;
        }
        if (score < props.getHighThreshold()) {
            return Severity.MEDIUM;
        }
        return Severity.HIGH;
    }
}
