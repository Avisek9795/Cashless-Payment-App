package com.example.cm30cashless.service;

import android.util.Log;
import com.example.cm30cashless.event.EventLogger;
import java.util.concurrent.atomic.AtomicLong;

public class MDBNetworkMonitor {
    private static final String TAG = "MDBNetworkMonitor";
    private EventLogger eventLogger;

    private AtomicLong lastVendRequestTime = new AtomicLong(0);
    private AtomicLong lastResetTime = new AtomicLong(0);
    private AtomicLong totalVendRequests = new AtomicLong(0);
    private AtomicLong successfulResponses = new AtomicLong(0);
    private AtomicLong failedResponses = new AtomicLong(0);
    private AtomicLong initializationCount = new AtomicLong(0);

    public MDBNetworkMonitor() {
        this.eventLogger = EventLogger.getInstance();
    }

    public void recordVendRequest() {
        lastVendRequestTime.set(System.currentTimeMillis());
        totalVendRequests.incrementAndGet();
        eventLogger.logCommunication("MDB: Vend request received");
    }

    public void recordReset() {
        lastResetTime.set(System.currentTimeMillis());
        eventLogger.logCommunication("MDB: Reset received");
    }

    public void recordInitialization() {
        initializationCount.incrementAndGet();
        eventLogger.logCommunication("MDB: Initialization complete");
    }

    public void recordSuccessfulResponse() {
        successfulResponses.incrementAndGet();
        eventLogger.logCommunication("MDB: Response sent successfully");
    }

    public void recordFailedResponse() {
        failedResponses.incrementAndGet();
        eventLogger.logCommunication("MDB: Response failed");
    }

    public void recordVendSuccess() {
        eventLogger.logCommunication("MDB: Vend success received");
    }

    public void recordVendFailure() {
        eventLogger.logCommunication("MDB: Vend failure received");
    }

    public void recordVendCancel() {
        eventLogger.logCommunication("MDB: Vend cancel received");
    }

    public void recordSessionComplete() {
        eventLogger.logCommunication("MDB: Session complete received");
    }

    public void logMDBStatistics() {
        StringBuilder stats = new StringBuilder();
        stats.append("=== MDB Communication Statistics ===\n");
        stats.append("Initializations: ").append(initializationCount.get()).append("\n");
        stats.append("Total Vend Requests: ").append(totalVendRequests.get()).append("\n");
        stats.append("Successful Responses: ").append(successfulResponses.get()).append("\n");
        stats.append("Failed Responses: ").append(failedResponses.get()).append("\n");

        if (totalVendRequests.get() > 0) {
            double successRate = (double) successfulResponses.get() / totalVendRequests.get() * 100;
            stats.append(String.format("Success Rate: %.2f%%\n", successRate));
        }

        long timeSinceLastRequest = System.currentTimeMillis() - lastVendRequestTime.get();
        stats.append("Time since last request: ").append(timeSinceLastRequest).append("ms\n");

        eventLogger.logSystem(stats.toString());
    }

    public boolean isMDBConnected() {
        // If we've received any MDB commands recently, connection is alive
        long timeSinceLastEvent = System.currentTimeMillis() - lastVendRequestTime.get();
        return timeSinceLastEvent < 60000; // 1 minute threshold
    }

    public String getMDBStatus() {
        if (totalVendRequests.get() == 0) {
            return "MDB: No communication yet";
        }

        if (!isMDBConnected()) {
            return "MDB: DISCONNECTED - No communication for " +
                    ((System.currentTimeMillis() - lastVendRequestTime.get()) / 1000) + "s";
        }

        return "MDB: CONNECTED - " + totalVendRequests.get() + " requests handled";
    }
}