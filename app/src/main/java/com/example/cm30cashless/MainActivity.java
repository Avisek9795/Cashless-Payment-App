package com.example.cm30cashless;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import com.example.cm30cashless.service.CashlessService;
import com.example.cm30cashless.service.PaymentProcessor;
import com.example.cm30cashless.event.EventLogger;

public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";

    private CashlessApplication app;
    private CashlessService cashlessService;
    private PaymentProcessor paymentProcessor;
    private EventLogger eventLogger;

    private TextView statusText;
    private TextView amountText;
    private TextView instructionText;
    private TextView healthText;  // Add this line
    private TextView serviceStatusText;
    private Button cancelButton;

    private Handler uiHandler;
    private Runnable statusUpdater;

    // Payment flow states
    private enum PaymentState {
        IDLE,
        WAITING_FOR_VEND_REQUEST,
        PROCESSING_PAYMENT,
        WAITING_FOR_CARD,
        COMMUNICATING_WITH_SERVER,
        PAYMENT_APPROVED,
        PAYMENT_DECLINED,
        ERROR
    }

    private PaymentState currentState = PaymentState.IDLE;
    private int currentAmount = 0;
    private int currentItemNumber = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initializeApp();
        initializeUI();
        startStatusUpdates();

        // Start in idle state, waiting for vend request from VMC
        setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
    }

    private void initializeApp() {
        app = (CashlessApplication) getApplication();
        cashlessService = app.getCashlessService();
        paymentProcessor = app.getPaymentProcessor();
        eventLogger = app.getEventLogger();

        uiHandler = new Handler(Looper.getMainLooper());

        // Set the activity reference for callbacks
        cashlessService.setMainActivity(this);
        paymentProcessor.setMainActivity(this);
    }

    private void initializeUI() {
        statusText = findViewById(R.id.status_text);
        amountText = findViewById(R.id.amount_text);
        instructionText = findViewById(R.id.instruction_text);
        healthText = findViewById(R.id.health_text);  // Initialize healthText
        serviceStatusText = findViewById(R.id.service_status);
        cancelButton = findViewById(R.id.cancel_button);

        cancelButton.setOnClickListener(v -> cancelPayment());

        updateUIForState();
    }

    private void startStatusUpdates() {
        statusUpdater = new Runnable() {
            @Override
            public void run() {
                updateStatusFromService();
                uiHandler.postDelayed(this, 1000);
            }
        };
        uiHandler.post(statusUpdater);
    }

    private void updateStatusFromService() {
        runOnUiThread(() -> {
            if (cashlessService != null) {
                String status = cashlessService.isInitialized() ?
                        "Service: ACTIVE" : "Service: INITIALIZING";
                status += cashlessService.isActive() ? " [READY]" : " [STANDBY]";
                serviceStatusText.setText(status);

                // Update communication health
                String healthStatus = cashlessService.getCommMonitor().getHealthStatus();
                healthText.setText(healthStatus);

                // Color code health status
                if (healthStatus.contains("STALLED")) {
                    healthText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
                } else if (healthStatus.contains("SLOW")) {
                    healthText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark));
                } else {
                    healthText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark));
                }
            } else {
                serviceStatusText.setText("Service: NOT AVAILABLE");
                healthText.setText("Communication: UNAVAILABLE");
                healthText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
            }
        });
    }

    // Called when VMC sends vend request
    public void onVendRequestReceived(int amount, int itemNumber) {
        eventLogger.logTransaction("Vend request received - Amount: " + amount + ", Item: " + itemNumber);

        this.currentAmount = amount;
        this.currentItemNumber = itemNumber;

        // Start payment process
        setPaymentState(PaymentState.WAITING_FOR_CARD);

        // Begin card reading process
        paymentProcessor.startCardReading(amount);
    }

    // Called when card is detected
    public void onCardDetected(String cardType, String pan) {
        eventLogger.logTransaction("Card detected - Type: " + cardType + ", PAN: " + pan);

        setPaymentState(PaymentState.COMMUNICATING_WITH_SERVER);

        // Process payment with server
        paymentProcessor.processPayment(currentAmount, pan, cardType);
    }

    // Called when payment is approved by server
    public void onPaymentApproved(String authCode) {
        eventLogger.logTransaction("Payment approved - Auth: " + authCode);

        setPaymentState(PaymentState.PAYMENT_APPROVED);

        // Send approval to vending machine
        cashlessService.approveVendRequest(currentAmount);

        // Return to idle after delay
        uiHandler.postDelayed(() -> {
            setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
        }, 3000);
    }

    // Called when payment is declined by server
    public void onPaymentDeclined(String declineReason) {
        eventLogger.logTransaction("Payment declined - Reason: " + declineReason);

        setPaymentState(PaymentState.PAYMENT_DECLINED);

        // Send denial to vending machine
        cashlessService.denyVendRequest();

        // Return to idle after delay
        uiHandler.postDelayed(() -> {
            setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
        }, 3000);
    }

    // Called when card reading fails
    public void onCardReadError(String error) {
        eventLogger.logError("Card read error: " + error);

        setPaymentState(PaymentState.ERROR);

        // Send denial to vending machine
        cashlessService.denyVendRequest();

        // Return to idle after delay
        uiHandler.postDelayed(() -> {
            setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
        }, 3000);
    }

    private void setPaymentState(PaymentState state) {
        this.currentState = state;
        updateUIForState();
    }

    private void updateUIForState() {
        runOnUiThread(() -> {
            switch (currentState) {
                case WAITING_FOR_VEND_REQUEST:
                    statusText.setText("READY");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark));
                    amountText.setText("Waiting for vend request...");
                    instructionText.setText("Ready to accept payments");
                    cancelButton.setEnabled(false);
                    break;

                case WAITING_FOR_CARD:
                    statusText.setText("INSERT CARD");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_blue_dark));
                    amountText.setText("Amount: $" + (currentAmount / 100.0));
                    instructionText.setText("Please insert/tap/swipe your card");
                    cancelButton.setEnabled(true);
                    break;

                case PROCESSING_PAYMENT:
                    statusText.setText("PROCESSING");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark));
                    amountText.setText("Amount: $" + (currentAmount / 100.0));
                    instructionText.setText("Processing payment...");
                    cancelButton.setEnabled(false);
                    break;

                case COMMUNICATING_WITH_SERVER:
                    statusText.setText("CONTACTING SERVER");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark));
                    amountText.setText("Amount: $" + (currentAmount / 100.0));
                    instructionText.setText("Communicating with payment server...");
                    cancelButton.setEnabled(false);
                    break;

                case PAYMENT_APPROVED:
                    statusText.setText("APPROVED");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark));
                    amountText.setText("Amount: $" + (currentAmount / 100.0));
                    instructionText.setText("Payment approved - dispensing product");
                    cancelButton.setEnabled(false);
                    break;

                case PAYMENT_DECLINED:
                    statusText.setText("DECLINED");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
                    amountText.setText("Amount: $" + (currentAmount / 100.0));
                    instructionText.setText("Payment declined - please try another card");
                    cancelButton.setEnabled(false);
                    break;

                case ERROR:
                    statusText.setText("ERROR");
                    statusText.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));
                    amountText.setText("Transaction error");
                    instructionText.setText("Please try again or contact support");
                    cancelButton.setEnabled(true);
                    break;
            }
        });
    }

    private void cancelPayment() {
        eventLogger.logTransaction("Payment cancelled by user");

        if (currentState == PaymentState.WAITING_FOR_CARD ||
                currentState == PaymentState.PROCESSING_PAYMENT) {

            paymentProcessor.cancelPayment();
            cashlessService.cancelSession();
            setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (uiHandler != null && statusUpdater != null) {
            uiHandler.removeCallbacks(statusUpdater);
        }

        // Clear activity references
        if (cashlessService != null) {
            cashlessService.setMainActivity(null);
        }
        if (paymentProcessor != null) {
            paymentProcessor.setMainActivity(null);
        }
    }
}