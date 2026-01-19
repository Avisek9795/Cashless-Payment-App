package com.example.cm30cashless;

import android.app.Application;
import android.util.Log;

import com.example.cm30cashless.service.CashlessService;
import com.example.cm30cashless.service.PaymentProcessor;
import com.example.cm30cashless.event.EventLogger;

public class CashlessApplication extends Application {
    private static final String TAG = "CashlessApplication";

    private CashlessService cashlessService;
    private PaymentProcessor paymentProcessor;
    private EventLogger eventLogger;

    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "Application onCreate");

        // Initialize event logger
        eventLogger = EventLogger.getInstance();
        eventLogger.initialize(this);

        // Initialize payment processor (Paysley flow only)
        paymentProcessor = new PaymentProcessor(getApplicationContext());

        // Initialize cashless service (for vend request handling)
        cashlessService = new CashlessService(this);

        eventLogger.logSystem("Application started successfully (Paysley flow enabled)");
    }

    public CashlessService getCashlessService() {
        return cashlessService;
    }

    public PaymentProcessor getPaymentProcessor() {
        return paymentProcessor;
    }

    public EventLogger getEventLogger() {
        return eventLogger;
    }

    @Override
    public void onTerminate() {
        super.onTerminate();

        if (cashlessService != null) {
            cashlessService.destroy();
        }

        eventLogger.logSystem("Application terminated");
    }
}
