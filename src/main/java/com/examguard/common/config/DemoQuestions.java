package com.examguard.common.config;

import java.util.List;

public final class DemoQuestions {

    public record DemoQuestion(String id, String text, List<String> options) {
    }

    public static final List<DemoQuestion> SAMPLE_QUESTIONS = List.of(
        new DemoQuestion(
            "q1",
            "Which HTTP status code indicates that a request requires user authentication?",
            List.of("200 OK", "401 Unauthorized", "403 Forbidden", "409 Conflict")
        ),
        new DemoQuestion(
            "q2",
            "Which browser API observes DOM additions and attribute mutations within an element subtree?",
            List.of("IntersectionObserver", "MutationObserver", "ResizeObserver", "PerformanceObserver")
        ),
        new DemoQuestion(
            "q3",
            "In this monitoring design, what should an automated flag always be treated as?",
            List.of("Automatic disqualification", "Final proof of misconduct", "An advisory review cue for humans", "A client-side score")
        ),
        new DemoQuestion(
            "q4",
            "Which CSS position value fixes an overlay element relative to the browser viewport?",
            List.of("static", "relative", "fixed", "inline")
        ),
        new DemoQuestion(
            "q5",
            "Why does batching signal events help server ingest performance?",
            List.of("It disables TLS", "It reduces HTTP round-trips per session", "It skips validation", "It bypasses authentication")
        )
    );

    private DemoQuestions() {
    }
}
