package com.example.catalogue.domain;

public record TimingMetrics(
        long operationNanos,
        double operationMs,
        long budgetMs,
        boolean withinBudget,
        Long jwtVerifyNanos
) {
    public static TimingMetrics from(long durationNanos, long budgetMs, Long jwtVerifyNanos) {
        double ms = Math.round((durationNanos / 1_000_000.0) * 1000.0) / 1000.0;
        boolean within = durationNanos <= budgetMs * 1_000_000L;
        return new TimingMetrics(durationNanos, ms, budgetMs, within, jwtVerifyNanos);
    }
}
