package com.ledger.event.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * in-memory request counter (custom metric).
 * Counts how many times each endpoint is called.
 * Exposed via GET /metrics in EventController.
 */
@Component
public class RequestMetrics {

    private final ConcurrentHashMap<String, AtomicLong> counters = new ConcurrentHashMap<>();

    public void increment(String endpoint) {
        counters.computeIfAbsent(endpoint, k -> new AtomicLong(0)).incrementAndGet();
    }

    public ConcurrentHashMap<String, AtomicLong> getAll() {
        return counters;
    }
}
