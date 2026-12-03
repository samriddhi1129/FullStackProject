package com.examguard.candidate.scoring;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("examguard.scoring")
public class ScoringProperties {

    private int r1OverlayPoints = 60;
    private int r1MinZIndex = 1000;
    private double r1MinCoveragePct = 30.0;

    private int r1bTransparentPoints = 15;
    private double r1bMaxOpacity = 0.2;

    private int r2IframePoints = 50;
    private double r2MinCoveragePct = 30.0;

    private int r3TamperPoints = 40;

    private int r4VisLongPoints = 20;
    private long r4MinHiddenMs = 5000L;

    private int r4bVisRepeatPoints = 20;
    private int r4bMinCount = 3;
    private long r4bWindowSeconds = 300L;

    private int r5BlurLongPoints = 10;
    private long r5MinBlurredMs = 10000L;

    private int r6FullscreenPoints = 15;

    private double benignMaxCoveragePct = 5.0;
    private long flagDedupeWindowSeconds = 30L;

    private int lowThreshold = 1;
    private int mediumThreshold = 25;
    private int highThreshold = 50;

    public int getR1OverlayPoints() {
        return r1OverlayPoints;
    }

    public void setR1OverlayPoints(int r1OverlayPoints) {
        this.r1OverlayPoints = r1OverlayPoints;
    }

    public int getR1MinZIndex() {
        return r1MinZIndex;
    }

    public void setR1MinZIndex(int r1MinZIndex) {
        this.r1MinZIndex = r1MinZIndex;
    }

    public double getR1MinCoveragePct() {
        return r1MinCoveragePct;
    }

    public void setR1MinCoveragePct(double r1MinCoveragePct) {
        this.r1MinCoveragePct = r1MinCoveragePct;
    }

    public int getR1bTransparentPoints() {
        return r1bTransparentPoints;
    }

    public void setR1bTransparentPoints(int r1bTransparentPoints) {
        this.r1bTransparentPoints = r1bTransparentPoints;
    }

    public double getR1bMaxOpacity() {
        return r1bMaxOpacity;
    }

    public void setR1bMaxOpacity(double r1bMaxOpacity) {
        this.r1bMaxOpacity = r1bMaxOpacity;
    }

    public int getR2IframePoints() {
        return r2IframePoints;
    }

    public void setR2IframePoints(int r2IframePoints) {
        this.r2IframePoints = r2IframePoints;
    }

    public double getR2MinCoveragePct() {
        return r2MinCoveragePct;
    }

    public void setR2MinCoveragePct(double r2MinCoveragePct) {
        this.r2MinCoveragePct = r2MinCoveragePct;
    }

    public int getR3TamperPoints() {
        return r3TamperPoints;
    }

    public void setR3TamperPoints(int r3TamperPoints) {
        this.r3TamperPoints = r3TamperPoints;
    }

    public int getR4VisLongPoints() {
        return r4VisLongPoints;
    }

    public void setR4VisLongPoints(int r4VisLongPoints) {
        this.r4VisLongPoints = r4VisLongPoints;
    }

    public long getR4MinHiddenMs() {
        return r4MinHiddenMs;
    }

    public void setR4MinHiddenMs(long r4MinHiddenMs) {
        this.r4MinHiddenMs = r4MinHiddenMs;
    }

    public int getR4bVisRepeatPoints() {
        return r4bVisRepeatPoints;
    }

    public void setR4bVisRepeatPoints(int r4bVisRepeatPoints) {
        this.r4bVisRepeatPoints = r4bVisRepeatPoints;
    }

    public int getR4bMinCount() {
        return r4bMinCount;
    }

    public void setR4bMinCount(int r4bMinCount) {
        this.r4bMinCount = r4bMinCount;
    }

    public long getR4bWindowSeconds() {
        return r4bWindowSeconds;
    }

    public void setR4bWindowSeconds(long r4bWindowSeconds) {
        this.r4bWindowSeconds = r4bWindowSeconds;
    }

    public int getR5BlurLongPoints() {
        return r5BlurLongPoints;
    }

    public void setR5BlurLongPoints(int r5BlurLongPoints) {
        this.r5BlurLongPoints = r5BlurLongPoints;
    }

    public long getR5MinBlurredMs() {
        return r5MinBlurredMs;
    }

    public void setR5MinBlurredMs(long r5MinBlurredMs) {
        this.r5MinBlurredMs = r5MinBlurredMs;
    }

    public int getR6FullscreenPoints() {
        return r6FullscreenPoints;
    }

    public void setR6FullscreenPoints(int r6FullscreenPoints) {
        this.r6FullscreenPoints = r6FullscreenPoints;
    }

    public double getBenignMaxCoveragePct() {
        return benignMaxCoveragePct;
    }

    public void setBenignMaxCoveragePct(double benignMaxCoveragePct) {
        this.benignMaxCoveragePct = benignMaxCoveragePct;
    }

    public long getFlagDedupeWindowSeconds() {
        return flagDedupeWindowSeconds;
    }

    public void setFlagDedupeWindowSeconds(long flagDedupeWindowSeconds) {
        this.flagDedupeWindowSeconds = flagDedupeWindowSeconds;
    }

    public int getLowThreshold() {
        return lowThreshold;
    }

    public void setLowThreshold(int lowThreshold) {
        this.lowThreshold = lowThreshold;
    }

    public int getMediumThreshold() {
        return mediumThreshold;
    }

    public void setMediumThreshold(int mediumThreshold) {
        this.mediumThreshold = mediumThreshold;
    }

    public int getHighThreshold() {
        return highThreshold;
    }

    public void setHighThreshold(int highThreshold) {
        this.highThreshold = highThreshold;
    }
}
