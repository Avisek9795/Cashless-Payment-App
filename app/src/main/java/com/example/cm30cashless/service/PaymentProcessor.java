package com.example.cm30cashless.service;

import android.content.Context;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import com.ciontek.hardware.aidl.AidlConstantsV2;
import com.ciontek.hardware.aidl.readcard.CheckCardCallbackV2;
import com.ciontek.hardware.aidl.readcard.ReadCardOptV2;
import com.example.cm30cashless.MainActivity;
import com.example.cm30cashless.event.EventLogger;

import pos.paylib.posPayKernel;

public class PaymentProcessor {
    private static final String TAG = "PaymentProcessor";

    private EventLogger eventLogger;
    private MainActivity mainActivity;
    private posPayKernel mPosPayKernel;
    private ReadCardOptV2 readCardOpt;
    private boolean isConnect  = false;
    private boolean isReadingCard = false;

    // Payment server configuration
    private static final String PAYMENT_SERVER_URL = "https://your-payment-server.com/api/process";
    private static final String MERCHANT_ID = "YOUR_MERCHANT_ID";
    private static final String TERMINAL_ID = "YOUR_TERMINAL_ID";

    public PaymentProcessor(Context context) {
        this.eventLogger = EventLogger.getInstance();

        mPosPayKernel = posPayKernel.getInstance();
        mPosPayKernel.initPaySDK(context, mConnectCallback);
    }

    public void setMainActivity(MainActivity activity) {
        this.mainActivity = activity;
    }

    /** ConnectCallback for PaySDK */
    private posPayKernel.ConnectCallback mConnectCallback = new posPayKernel.ConnectCallback() {
        @Override
        public void onConnectPaySDK() {
            eventLogger.logSystem("PaySDK connected successfully");
            isConnect = true;
            readCardOpt = mPosPayKernel.mReadcardOpt;
        }

        @Override
        public void onDisconnectPaySDK() {
            eventLogger.logSystem("PaySDK disconnected");
            isConnect = false;
            readCardOpt = null;
        }
    };

    /** Start reading a real card */
    public void startCardReading(int amount) {
        if (!isConnect || readCardOpt == null) {
            eventLogger.logError("SDK not ready for card reading");
            return;
        }

        eventLogger.logTransaction("Waiting for card... Amount=" + amount);
        isReadingCard = true;

        int cardTypeMask =
                AidlConstantsV2.CardType.MAGNETIC.getValue()
                        | AidlConstantsV2.CardType.IC.getValue()
                        | AidlConstantsV2.CardType.NFC.getValue();

        try {
            readCardOpt.checkCard(cardTypeMask, mCheckCardCallback, 60);
        } catch (RemoteException e) {
            eventLogger.logError("checkCard failed: " + e.getMessage());
        }
    }


    private final CheckCardCallbackV2 mCheckCardCallback = new CheckCardCallbackV2.Stub() {

        @Override
        public void findMagCard(Bundle bundle) throws RemoteException {
            if (!isReadingCard) return;

            String track2 = bundle.getString("TRACK2");
            eventLogger.logTransaction("MAG CARD READ, TRACK2=" + track2);

            String pan = extractPanFromTrack2(track2);
            approveTransaction(0, pan, "MAGNETIC");
        }

        private String extractPanFromTrack2(String track2) {
            if (track2 == null) return "";
            int index = track2.indexOf("=");
            if (index > 0) {
                return track2.substring(0, index);
            }
            return "";
        }

        @Override
        public void findICCard(String atr) throws RemoteException {
            if (!isReadingCard) return;

            eventLogger.logTransaction("IC CARD INSERTED, ATR=" + atr);
            approveTransaction(0, "IC_CARD", "CHIP");
        }

        @Override
        public void findRFCard(String uuid) throws RemoteException {
            if (!isReadingCard) return;

            eventLogger.logTransaction("NFC CARD TAPPED, UUID=" + uuid);
            approveTransaction(0, "NFC_CARD", "CONTACTLESS");
        }

        @Override
        public void onError(int code, String message) throws RemoteException {
            eventLogger.logError("Card error code=" + code + " msg=" + message);
            isReadingCard = false;

            if (mainActivity != null) {
                mainActivity.onPaymentDeclined(message);
            }
        }

        @Override public void findICCardEx(Bundle bundle) {}
        @Override public void findRFCardEx(Bundle bundle) {}
        @Override public void onErrorEx(Bundle bundle) {}
    };

    /** Approve transaction automatically after card detected */
    private void approveTransaction(int amount, String pan, String cardType) {
        isReadingCard = false;

        eventLogger.logTransaction("Processing payment - Amount: " + amount + ", PAN: " + pan + ", Type: " + cardType);

        if (mainActivity != null) {
//            String authCode = generateAuthCode();
            mainActivity.onCardDetected(cardType,pan);
        }
    }

    public void processPayment(int amount, String pan, String cardType) {
        eventLogger.logTransaction("Processing payment - Amount: " + amount + ", PAN: " + pan + ", Type: " + cardType);

        // In Phase 1, we'll simulate server communication
        // In Phase 2, we'll send actual ISO8583 messages

        simulateServerCommunication(amount, pan, cardType);
    }

    private void simulateServerCommunication(int amount, String pan, String cardType) {
        eventLogger.logTransaction("Simulating server communication...");

        new Thread(() -> {
            try {
                // Simulate network delay
                Thread.sleep(3000);

                if (mainActivity != null) {
                    // Simulate approval 80% of the time for testing
                    if (Math.random() > 0.2) {
                        String authCode = generateAuthCode();
                        mainActivity.onPaymentApproved(authCode);
                    } else {
                        String declineReason = "Insufficient funds";
                        mainActivity.onPaymentDeclined(declineReason);
                    }
                }
            } catch (InterruptedException e) {
                eventLogger.logError("Server communication simulation interrupted: " + e.getMessage());
            }
        }).start();
    }

    /** Generate random 6-digit auth code */
    private String generateAuthCode() {
        return String.format("%06d", (int) (Math.random() * 1000000));
    }

    /** Cancel payment */
    public void cancelPayment() {
        eventLogger.logTransaction("Payment cancelled");
        isReadingCard = false;

        if (mainActivity != null) {
            mainActivity.onPaymentDeclined("Cancelled by user");
        }
    }

    // Phase 2 methods (stubs for now)
    public void initializeEMV() {
        eventLogger.logSystem("Initializing EMV capabilities...");
        // Will be implemented in Phase 2 with EMV-SDK
    }

    public void initializePCI() {
        eventLogger.logSystem("Initializing PCI capabilities...");
        // Will be implemented in Phase 2 with PCI-SDK
    }

    public byte[] buildISOMessage(int amount, String pan, String track2Data) {
        eventLogger.logTransaction("Building ISO8583 message...");
        // Will be implemented in Phase 2
        return new byte[0];
    }

    public boolean parseISOResponse(byte[] isoResponse) {
        eventLogger.logTransaction("Parsing ISO8583 response...");
        // Will be implemented in Phase 2
        return true;
    }
}
