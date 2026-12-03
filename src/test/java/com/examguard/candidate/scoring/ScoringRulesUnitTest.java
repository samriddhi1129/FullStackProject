package com.examguard.candidate.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.examguard.common.domain.Severity;
import com.examguard.common.domain.Signal;
import com.examguard.common.domain.SignalType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ScoringRulesUnitTest {

    private final ScoringProperties props = new ScoringProperties();
    private final ScoringServiceImpl scoringService = new ScoringServiceImpl(
        List.of(
            new R1OverlayRule(props),
            new R1bTransparentRule(props),
            new R2IframeRule(props),
            new R3TamperRule(props),
            new R4VisibilityLongRule(props),
            new R4bVisibilityRepeatRule(props),
            new R5BlurLongRule(props),
            new R6FullscreenRule(props)
        ),
        props
    );

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("scoringCases")
    void tableDrivenRulesEvaluateCorrectly(
        String caseName,
        SignalType type,
        Map<String, Object> payload,
        long recentVisHiddenCount,
        int expectedScore,
        String expectedRuleId,
        Severity expectedSeverity
    ) {
        Signal signal = new Signal();
        signal.setId(UUID.randomUUID());
        signal.setSessionId(UUID.randomUUID());
        signal.setBatchId(UUID.randomUUID());
        signal.setType(type);
        signal.setClientTime(Instant.now());
        signal.setServerTime(Instant.now());

        ScoringResult result = scoringService.evaluateSignal(signal, new SessionContext(recentVisHiddenCount, payload));

        assertThat(result.score()).as(caseName + " score").isEqualTo(expectedScore);
        assertThat(result.ruleId()).as(caseName + " ruleId").isEqualTo(expectedRuleId);
        assertThat(result.severity()).as(caseName + " severity").isEqualTo(expectedSeverity);

        if (result.summary() != null) {
            assertThat(result.summary().toLowerCase()).doesNotContain("cheat");
        }
    }

    static Stream<Arguments> scoringCases() {
        return Stream.of(
            // Benign cases
            Arguments.of(
                "Benign: allowlisted toast with data-exam-ui",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of(
                    "position", "fixed", "zIndex", 99999, "coveragePct", 60.0,
                    "attrs", Map.of("data-exam-ui", "toast"), "allowlisted", true
                ),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "Untrusted client allowlisted=true without data-exam-ui STILL flags R1",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of(
                    "position", "fixed", "zIndex", 2000, "coveragePct", 50.0,
                    "attrs", Map.of(), "allowlisted", true
                ),
                0L, 60, "R1_OVERLAY", Severity.HIGH
            ),
            Arguments.of(
                "Benign: tiny 3% tooltip",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "fixed", "zIndex", 99999, "coveragePct", 3.0),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "Benign: DOM element removal",
                SignalType.DOM_ELEMENT_REMOVED,
                Map.of("selector", "#x", "tag", "div"),
                0L, 0, null, Severity.NONE
            ),

            // R1 & R1B borderline cases
            Arguments.of(
                "R1 borderline: coveragePct 29.9 -> benign",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "fixed", "zIndex", 1000, "coveragePct", 29.9),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R1 borderline: coveragePct 30.0 & zIndex 1000 -> R1 60 HIGH",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "fixed", "zIndex", 1000, "coveragePct", 30.0, "opacity", 0.5, "pointerEvents", "auto"),
                0L, 60, "R1_OVERLAY", Severity.HIGH
            ),
            Arguments.of(
                "R1 borderline: zIndex 999 -> benign",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "fixed", "zIndex", 999, "coveragePct", 80.0),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R1 + R1B: pointerEvents none -> 75 HIGH",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "absolute", "zIndex", 2147483647, "coveragePct", 90.0, "pointerEvents", "none", "opacity", 1.0),
                0L, 75, "R1_OVERLAY", Severity.HIGH
            ),
            Arguments.of(
                "R1 + R1B: opacity 0.19 (<0.2) -> 75 HIGH",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "sticky", "zIndex", 1500, "coveragePct", 45.0, "opacity", 0.19, "pointerEvents", "auto"),
                0L, 75, "R1_OVERLAY", Severity.HIGH
            ),
            Arguments.of(
                "R1 borderline: opacity 0.20 (not <0.2) -> R1 only 60 HIGH",
                SignalType.DOM_ELEMENT_ADDED,
                Map.of("position", "fixed", "zIndex", 1500, "coveragePct", 45.0, "opacity", 0.20, "pointerEvents", "auto"),
                0L, 60, "R1_OVERLAY", Severity.HIGH
            ),

            // R2 Iframe
            Arguments.of(
                "R2: crossOrigin iframe even small coverage -> 50 HIGH",
                SignalType.IFRAME_ADDED,
                Map.of("src", "about:blank", "crossOrigin", true, "coveragePct", 10.0),
                0L, 50, "R2_IFRAME", Severity.HIGH
            ),
            Arguments.of(
                "R2: same-origin iframe coveragePct 30 -> 50 HIGH",
                SignalType.IFRAME_ADDED,
                Map.of("src", "/inner", "crossOrigin", false, "coveragePct", 30.0),
                0L, 50, "R2_IFRAME", Severity.HIGH
            ),
            Arguments.of(
                "R2 borderline: same-origin iframe coveragePct 29.9 -> benign",
                SignalType.IFRAME_ADDED,
                Map.of("src", "/inner", "crossOrigin", false, "coveragePct", 29.9),
                0L, 0, null, Severity.NONE
            ),

            // R3 Tamper
            Arguments.of(
                "R3: protectedTarget true -> 40 MEDIUM",
                SignalType.DOM_ATTR_CHANGED,
                Map.of("selector", "#exam-root", "attribute", "style", "protectedTarget", true),
                0L, 40, "R3_TAMPER", Severity.MEDIUM
            ),
            Arguments.of(
                "R3: protectedTarget false -> benign",
                SignalType.DOM_ATTR_CHANGED,
                Map.of("selector", "#other", "attribute", "class", "protectedTarget", false),
                0L, 0, null, Severity.NONE
            ),

            // R4 & R4B Visibility
            Arguments.of(
                "R4 borderline: hiddenForMs 5000 -> benign",
                SignalType.VISIBILITY_VISIBLE,
                Map.of("hiddenForMs", 5000L),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R4: hiddenForMs 5001 -> 20 LOW",
                SignalType.VISIBILITY_VISIBLE,
                Map.of("hiddenForMs", 5001L),
                0L, 20, "R4_VIS_LONG", Severity.LOW
            ),
            Arguments.of(
                "R4B borderline: 2 visibility hidden in 5m -> benign",
                SignalType.VISIBILITY_HIDDEN,
                Map.of("visibilityState", "hidden"),
                2L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R4B: 3 visibility hidden in 5m -> 20 LOW",
                SignalType.VISIBILITY_HIDDEN,
                Map.of("visibilityState", "hidden"),
                3L, 20, "R4B_VIS_REPEAT", Severity.LOW
            ),

            // R5 Window blur
            Arguments.of(
                "R5 borderline: blurredForMs 10000 -> benign",
                SignalType.WINDOW_BLUR,
                Map.of("blurredForMs", 10000L),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R5 borderline: WINDOW_FOCUS blurredForMs 10000 -> benign",
                SignalType.WINDOW_FOCUS,
                Map.of("blurredForMs", 10000L),
                0L, 0, null, Severity.NONE
            ),
            Arguments.of(
                "R5: WINDOW_FOCUS blurredForMs 10001 -> 10 LOW",
                SignalType.WINDOW_FOCUS,
                Map.of("blurredForMs", 10001L),
                0L, 10, "R5_BLUR_LONG", Severity.LOW
            ),

            // R6 Fullscreen exit
            Arguments.of(
                "R6: FULLSCREEN_EXIT -> 15 LOW",
                SignalType.FULLSCREEN_EXIT,
                Map.of(),
                0L, 15, "R6_FULLSCREEN", Severity.LOW
            )
        );
    }
}
