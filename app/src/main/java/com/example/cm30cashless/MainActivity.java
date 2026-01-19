package com.example.cm30cashless;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import com.example.cm30cashless.service.CashlessService;
import com.example.cm30cashless.service.PaymentProcessor;
import com.example.cm30cashless.event.EventLogger;
import com.google.android.material.card.MaterialCardView;

public class MainActivity extends AppCompatActivity {
    private CashlessApplication app;
    private CashlessService cashlessService;
    private PaymentProcessor paymentProcessor;
    private EventLogger eventLogger;

    // UI
    private TextView statusText, amountText, instructionText;
    private TextView healthText, serviceStatusText;
    private Button cancelButton;
    private MaterialCardView amountCard;
    private TextView tvCardReader, tvItemInfo;
    private LinearLayout cardReaderStatus;
    private ProgressBar progressIndicator;

    private Handler uiHandler;
    private Runnable statusUpdater;

    // Payment states
    private enum PaymentState {
        WAITING_FOR_VEND_REQUEST,
        WAITING_FOR_CARD,
        COMMUNICATING_WITH_SERVER,
        PAYMENT_APPROVED,
        PAYMENT_DECLINED,
        ERROR
    }
    private PaymentState currentState = PaymentState.WAITING_FOR_VEND_REQUEST;
    private int currentAmount = 0;
    private int currentItemNumber = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initializeUI();
        initializeApp();
        startStatusUpdates();
    }

    private void initializeUI() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        statusText = findViewById(R.id.status_text);
        amountText = findViewById(R.id.amount_text);
        instructionText = findViewById(R.id.instruction_text);
        healthText = findViewById(R.id.health_text);
        serviceStatusText = findViewById(R.id.service_status);
        cancelButton = findViewById(R.id.cancel_button);
        amountCard = findViewById(R.id.amount_card);
        tvCardReader = findViewById(R.id.tv_card_reader);
        tvItemInfo = findViewById(R.id.tv_item_info);
        cardReaderStatus = findViewById(R.id.card_reader_status);
        progressIndicator = findViewById(R.id.progress_indicator);

        cancelButton.setOnClickListener(v -> cancelPayment());

        uiHandler = new Handler(Looper.getMainLooper());
    }

    private void initializeApp() {
        app = (CashlessApplication) getApplication();
        cashlessService = app.getCashlessService();
        paymentProcessor = app.getPaymentProcessor();
        eventLogger = app.getEventLogger();

        cashlessService.setMainActivity(this);
        paymentProcessor.setMainActivity(this);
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
                healthText.setText(cashlessService.getCommMonitor().getHealthStatus());
                serviceStatusText.setText(cashlessService.isActive() ? "Service: ACTIVE [READY]" : "Service: STANDBY");
            }
        });
    }

    // Vend request received from VMC
    public void onVendRequestReceived(int amount, int itemNumber) {
        eventLogger.logTransaction("Vend request received - Amount: " + amount + ", Item: " + itemNumber);
        currentAmount = amount;
        currentItemNumber = itemNumber;

        runOnUiThread(() -> {
            amountText.setText(String.format("%.2f", amount / 100.0));
            tvItemInfo.setText("Item: " + itemNumber);
            tvItemInfo.setVisibility(android.view.View.VISIBLE);

            cardReaderStatus.setVisibility(android.view.View.VISIBLE);
            tvCardReader.setText("READY");
            tvCardReader.setTextColor(ContextCompat.getColor(this, R.color.green));
        });

        setPaymentState(PaymentState.WAITING_FOR_CARD);
        paymentProcessor.startCardReading(amount);
    }

    public void onCardDetected(String cardType, String pan) {
        eventLogger.logTransaction("Card detected - Type: " + cardType + ", PAN: " + pan);
        setPaymentState(PaymentState.COMMUNICATING_WITH_SERVER);
        paymentProcessor.processPayment(currentAmount, pan, cardType);
    }

    public void onPaymentApproved(String authCode) {
        eventLogger.logTransaction("Payment approved - Auth: " + authCode);
        setPaymentState(PaymentState.PAYMENT_APPROVED);
        cashlessService.approveVendRequest(currentAmount);

        uiHandler.postDelayed(() -> resetPayment(), 3000);
    }

    public void onPaymentDeclined(String reason) {
        eventLogger.logTransaction("Payment declined - Reason: " + reason);
        setPaymentState(PaymentState.PAYMENT_DECLINED);
        cashlessService.denyVendRequest();

        uiHandler.postDelayed(() -> resetPayment(), 3000);
    }

    public void onCardReadError(String error) {
        eventLogger.logError("Card read error: " + error);
        setPaymentState(PaymentState.ERROR);
        cashlessService.denyVendRequest();

        uiHandler.postDelayed(() -> resetPayment(), 3000);
    }

    private void setPaymentState(PaymentState state) {
        currentState = state;
        updateUIForState();
    }

    private void updateUIForState() {
        runOnUiThread(() -> {
            switch (currentState) {
                case WAITING_FOR_VEND_REQUEST:
                    statusText.setText("READY");
                    instructionText.setText("Waiting for vend request...");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.pos_primary));
                    cancelButton.setEnabled(false);
                    progressIndicator.setVisibility(android.view.View.GONE);
                    break;

                case WAITING_FOR_CARD:
                    statusText.setText("INSERT CARD");
                    instructionText.setText("Please insert, tap, or swipe your card");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_blue_dark));
                    cancelButton.setEnabled(true);
                    progressIndicator.setVisibility(android.view.View.GONE);
                    break;

                case COMMUNICATING_WITH_SERVER:
                    statusText.setText("PROCESSING...");
                    instructionText.setText("Communicating with payment server");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, android.R.color.holo_orange_dark));
                    cancelButton.setEnabled(false);
                    progressIndicator.setVisibility(android.view.View.VISIBLE);
                    break;

                case PAYMENT_APPROVED:
                    statusText.setText("APPROVED");
                    instructionText.setText("Payment approved - dispensing product");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green));
                    cancelButton.setEnabled(false);
                    progressIndicator.setVisibility(android.view.View.GONE);
                    break;

                case PAYMENT_DECLINED:
                    statusText.setText("DECLINED");
                    instructionText.setText("Payment declined - please try another card");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.red));
                    cancelButton.setEnabled(false);
                    progressIndicator.setVisibility(android.view.View.GONE);
                    break;

                case ERROR:
                    statusText.setText("ERROR");
                    instructionText.setText("Please try again or contact support");
                    amountCard.setCardBackgroundColor(ContextCompat.getColor(this, R.color.red));
                    cancelButton.setEnabled(true);
                    progressIndicator.setVisibility(android.view.View.GONE);
                    break;
            }
        });
    }

    private void resetPayment() {
        setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
        runOnUiThread(() -> {
            amountText.setText("0.00");
            tvItemInfo.setVisibility(android.view.View.GONE);
            cardReaderStatus.setVisibility(android.view.View.GONE);
        });
    }

    private void cancelPayment() {
        eventLogger.logTransaction("Payment cancelled by user");
        paymentProcessor.cancelPayment();
        cashlessService.cancelSession();
        resetPayment();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (uiHandler != null && statusUpdater != null) uiHandler.removeCallbacks(statusUpdater);
        if (cashlessService != null) cashlessService.setMainActivity(null);
        if (paymentProcessor != null) paymentProcessor.setMainActivity(null);
    }
}
