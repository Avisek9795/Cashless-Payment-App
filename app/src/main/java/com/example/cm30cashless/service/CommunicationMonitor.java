package com.example.cm30cashless.service;

import android.util.Log;
import com.example.cm30cashless.event.EventLogger;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class CommunicationMonitor {
    private static final String TAG = "CommunicationMonitor";

    private EventLogger eventLogger;

    // Statistics counters
    private AtomicInteger initializationCount = new AtomicInteger(0);
    private AtomicInteger resetCount = new AtomicInteger(0);
    private AtomicInteger sessionStartCount = new AtomicInteger(0);
    private AtomicInteger sessionCompleteCount = new AtomicInteger(0);
    private AtomicInteger vendRequestCount = new AtomicInteger(0);
    private AtomicInteger vendApprovalCount = new AtomicInteger(0);
    private AtomicInteger vendSuccessCount = new AtomicInteger(0);
    private AtomicInteger vendFailureCount = new AtomicInteger(0);
    private AtomicInteger vendCancelCount = new AtomicInteger(0);
    private AtomicInteger vendDenialCount = new AtomicInteger(0);

    private AtomicLong lastEventTime = new AtomicLong(0);
    private AtomicLong totalEvents = new AtomicLong(0);

    public CommunicationMonitor() {
        this.eventLogger = EventLogger.getInstance();
    }

    public void recordInitialization() {
        initializationCount.incrementAndGet();
        recordEvent();
        logStatistics();
    }

    public void recordReset() {
        resetCount.incrementAndGet();
        recordEvent();
    }

    public void recordSessionStart() {
        sessionStartCount.incrementAndGet();
        recordEvent();
    }

    public void recordSessionComplete() {
        sessionCompleteCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendRequest() {
        vendRequestCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendApproval() {
        vendApprovalCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendSuccess() {
        vendSuccessCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendFailure() {
        vendFailureCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendCancel() {
        vendCancelCount.incrementAndGet();
        recordEvent();
    }

    public void recordVendDenial() {
        vendDenialCount.incrementAndGet();
        recordEvent();
    }

    private void recordEvent() {
        lastEventTime.set(System.currentTimeMillis());
        totalEvents.incrementAndGet();
    }

    public void logStatistics() {
        StringBuilder stats = new StringBuilder();
        stats.append("=== Communication Statistics ===\n");
        stats.append("Initializations: ").append(initializationCount.get()).append("\n");
        stats.append("Resets: ").append(resetCount.get()).append("\n");
        stats.append("Sessions Started: ").append(sessionStartCount.get()).append("\n");
        stats.append("Sessions Completed: ").append(sessionCompleteCount.get()).append("\n");
        stats.append("Vend Requests: ").append(vendRequestCount.get()).append("\n");
        stats.append("Vend Approvals: ").append(vendApprovalCount.get()).append("\n");
        stats.append("Vend Successes: ").append(vendSuccessCount.get()).append("\n");
        stats.append("Vend Failures: ").append(vendFailureCount.get()).append("\n");
        stats.append("Vend Cancels: ").append(vendCancelCount.get()).append("\n");
        stats.append("Vend Denials: ").append(vendDenialCount.get()).append("\n");
        stats.append("Total Events: ").append(totalEvents.get()).append("\n");

        long timeSinceLastEvent = System.currentTimeMillis() - lastEventTime.get();
        stats.append("Time since last event: ").append(timeSinceLastEvent).append("ms\n");

        // Calculate reliability metrics
        if (vendRequestCount.get() > 0) {
            double successRate = (double) vendSuccessCount.get() / vendRequestCount.get() * 100;
            stats.append(String.format("Success Rate: %.2f%%\n", successRate));
        }

        eventLogger.logSystem(stats.toString());
    }

    public boolean isCommunicationHealthy() {
        long timeSinceLastEvent = System.currentTimeMillis() - lastEventTime.get();
        return timeSinceLastEvent < 30000; // 30 seconds threshold
    }

    public String getHealthStatus() {
        if (totalEvents.get() == 0) {
            return "No events recorded";
        }

        long timeSinceLastEvent = System.currentTimeMillis() - lastEventTime.get();
        if (timeSinceLastEvent > 60000) {
            return "COMMUNICATION STALLED - No events for " + (timeSinceLastEvent / 1000) + "s";
        } else if (timeSinceLastEvent > 30000) {
            return "COMMUNICATION SLOW - Last event " + (timeSinceLastEvent / 1000) + "s ago";
        } else {
            return "HEALTHY - " + totalEvents.get() + " total events";
        }
    }
}