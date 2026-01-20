package com.example.cm30cashless;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import com.airbnb.lottie.LottieAnimationView;
import com.example.cm30cashless.event.EventLogger;
import com.example.cm30cashless.service.CashlessService;
import com.example.cm30cashless.service.PaymentProcessor;

public class MainActivity extends AppCompatActivity {
    private CashlessApplication app;
    private CashlessService cashlessService;
    private PaymentProcessor paymentProcessor;
    private EventLogger eventLogger;

    // UI
    private TextView tvCenterStatus, amountText, tvItemInfo;
    private LottieAnimationView lottieCardWait, lottieChip, lottieSpinner, lottieThreeDots;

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
        setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
    }

    private void initializeUI() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        tvCenterStatus = findViewById(R.id.tvCenterStatus);
        amountText = findViewById(R.id.amount_text);
        tvItemInfo = findViewById(R.id.tvItemInfo);

        lottieCardWait = findViewById(R.id.lottieCardWait);
        lottieChip = findViewById(R.id.lottieChip);
        lottieSpinner = findViewById(R.id.lottieSpinner);
        lottieThreeDots = findViewById(R.id.lottieThreeDots);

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
                // You can add terminal health or connectivity info if needed
            }
        });
    }

    // Vend request received from VMC
    public void onVendRequestReceived(int amount, int itemNumber) {
        eventLogger.logTransaction("Vend request received - Amount: " + amount + ", Item: " + itemNumber);
        currentAmount = amount;
        currentItemNumber = itemNumber;

        runOnUiThread(() -> {
            amountText.setText(String.format("$%.2f", amount / 100.0));

            tvItemInfo.setText("Item: " + itemNumber);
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
        uiHandler.postDelayed(this::resetPayment, 3000);
    }

    public void onPaymentDeclined(String reason) {
        eventLogger.logTransaction("Payment declined - Reason: " + reason);
        setPaymentState(PaymentState.PAYMENT_DECLINED);

        cashlessService.denyVendRequest();
        uiHandler.postDelayed(this::resetPayment, 3000);
    }

    public void onCardReadError(String error) {
        eventLogger.logError("Card read error: " + error);
        setPaymentState(PaymentState.ERROR);

        cashlessService.denyVendRequest();
        uiHandler.postDelayed(this::resetPayment, 3000);
    }

    private void setPaymentState(PaymentState state) {
        currentState = state;
        updateUIForState();
    }

    private void updateUIForState() {
        runOnUiThread(() -> {
            // Stop all animations first
            lottieCardWait.pauseAnimation();
            lottieChip.pauseAnimation();
            lottieSpinner.pauseAnimation();
            lottieThreeDots.pauseAnimation();
            lottieThreeDots.setVisibility(LottieAnimationView.GONE); // hide by default

            switch (currentState) {
                case WAITING_FOR_VEND_REQUEST:
                    tvCenterStatus.setText("READY");

                    lottieCardWait.setProgress(0f);
                    lottieCardWait.playAnimation();

                    lottieThreeDots.setVisibility(LottieAnimationView.GONE); // hide dots
                    break;

                case WAITING_FOR_CARD:
                    tvCenterStatus.setText("INSERT CARD");

                    lottieCardWait.playAnimation();
                    lottieChip.playAnimation();

                    lottieThreeDots.setVisibility(LottieAnimationView.VISIBLE); // show dots
                    lottieThreeDots.playAnimation();
                    break;

                case COMMUNICATING_WITH_SERVER:
                    tvCenterStatus.setText("PROCESSING...");

                    lottieSpinner.playAnimation();
                    lottieThreeDots.setVisibility(LottieAnimationView.VISIBLE); // show dots
                    lottieThreeDots.playAnimation();
                    break;

                case PAYMENT_APPROVED:
                    tvCenterStatus.setText("APPROVED");

                    lottieCardWait.setProgress(0f);
                    lottieCardWait.playAnimation();

                    lottieThreeDots.setVisibility(LottieAnimationView.GONE); // hide dots
                    break;

                case PAYMENT_DECLINED:
                    tvCenterStatus.setText("DECLINED");

                    lottieCardWait.setProgress(0f);
                    lottieCardWait.playAnimation();

                    lottieThreeDots.setVisibility(LottieAnimationView.GONE); // hide dots
                    break;

                case ERROR:
                    tvCenterStatus.setText("ERROR");

                    lottieCardWait.setProgress(0f);
                    lottieCardWait.playAnimation();

                    lottieThreeDots.setVisibility(LottieAnimationView.GONE); // hide dots
                    break;
            }
        });
    }

    private void resetPayment() {
        currentAmount = 0;
        currentItemNumber = 0;
        amountText.setText("$0.00");
        tvItemInfo.setText("");
        tvItemInfo.setVisibility(TextView.GONE);

        setPaymentState(PaymentState.WAITING_FOR_VEND_REQUEST);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (uiHandler != null && statusUpdater != null) uiHandler.removeCallbacks(statusUpdater);
        if (cashlessService != null) cashlessService.setMainActivity(null);
        if (paymentProcessor != null) paymentProcessor.setMainActivity(null);
    }
}
