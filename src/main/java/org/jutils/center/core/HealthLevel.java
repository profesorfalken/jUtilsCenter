package org.jutils.center.core;

public enum HealthLevel {
    NOMINAL(100),
    WATCH(70),
    DEGRADED(40),
    CRITICAL(10),
    UNKNOWN(-1);

    private final int score;

    HealthLevel(int score) {
        this.score = score;
    }

    public int score() {
        return score;
    }
}
