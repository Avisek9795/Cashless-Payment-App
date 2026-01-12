package com.example.cm30cashless.service;

import android.content.Context;
import android.os.Bundle;
import android.os.RemoteException;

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

    private boolean isConnect = false;
    private boolean waitingForCard = false;

    public PaymentProcessor(Context context) {
        this.eventLogger = EventLogger.getInstance();
        mPosPayKernel = posPayKernel.getInstance();
        mPosPayKernel.initPaySDK(context, mConnectCallback);
    }

    public void setMainActivity(MainActivity activity) {
        this.mainActivity = activity;
    }

    /** PaySDK Connect Callback */
    private final posPayKernel.ConnectCallback mConnectCallback = new posPayKernel.ConnectCallback() {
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

    /** Start waiting for card */
    public void startCardReading(int amount) {
        if (!isConnect || readCardOpt == null) {
            eventLogger.logError("SDK not ready");
            return;
        }

        waitingForCard = true;
        eventLogger.logTransaction("Waiting for card... Amount=" + amount);

        int cardTypeMask =
                AidlConstantsV2.CardType.MAGNETIC.getValue()
                        | AidlConstantsV2.CardType.IC.getValue()
                        | AidlConstantsV2.CardType.NFC.getValue();

        try {
            readCardOpt.checkCard(cardTypeMask, mCheckCardCallback, 60); // 60 sec timeout
        } catch (RemoteException e) {
            eventLogger.logError(e.getMessage());
        }
    }

    /** Card callback */
    private final CheckCardCallbackV2 mCheckCardCallback = new CheckCardCallbackV2.Stub() {
        @Override
        public void findMagCard(Bundle bundle) throws RemoteException {
            if (!waitingForCard) return;
            waitingForCard = false;

            String track2 = bundle.getString("TRACK2");
            String pan = extractPan(track2);
            eventLogger.logTransaction("MAG CARD READ PAN=" + pan);
            notifyCardDetected("MAGNETIC", pan);
        }

        @Override
        public void findICCard(String atr) throws RemoteException {
            if (!waitingForCard) return;
            waitingForCard = false;

            eventLogger.logTransaction("IC CARD INSERTED ATR=" + atr);
            notifyCardDetected("CHIP", "IC_CARD");
        }

        @Override
        public void findRFCard(String uuid) throws RemoteException {
            if (!waitingForCard) return;
            waitingForCard = false;

            eventLogger.logTransaction("NFC CARD TAPPED UUID=" + uuid);
            notifyCardDetected("CONTACTLESS", "NFC_CARD");
        }

        @Override
        public void onError(int code, String message) throws RemoteException {
            // Timeout or card not present → still waiting
            if (code == -2821 || code == -2820) {
                eventLogger.logTransaction("Still waiting for card...");
                return;
            }

            // Fatal error
            waitingForCard = false;
            eventLogger.logError("Card error " + code + ": " + message);
            if (mainActivity != null) {
                mainActivity.onPaymentDeclined(message);
            }
        }

        @Override public void findICCardEx(Bundle bundle) {}
        @Override public void findRFCardEx(Bundle bundle) {}
        @Override public void onErrorEx(Bundle bundle) {}
    };

    /** Notify UI about card */
    private void notifyCardDetected(String cardType, String pan) {
        if (mainActivity != null) {
            mainActivity.onCardDetected(cardType, pan);
        }
    }

    /** Simulate payment processing */
    public void processPayment(int amount, String pan, String cardType) {
        eventLogger.logTransaction("Processing payment - Amount: " + amount + ", PAN: " + pan + ", Type: " + cardType);

        new Thread(() -> {
            try {
                Thread.sleep(3000); // simulate network delay
                if (mainActivity != null) {
                    if (Math.random() > 0.2) { // 80% approval
                        mainActivity.onPaymentApproved(generateAuthCode());
                    } else {
                        mainActivity.onPaymentDeclined("Insufficient funds");
                    }
                }
            } catch (InterruptedException e) {
                eventLogger.logError("Payment simulation interrupted: " + e.getMessage());
            }
        }).start();
    }

    /** Generate random 6-digit auth code */
    private String generateAuthCode() {
        return String.format("%06d", (int) (Math.random() * 1000000));
    }

    /** Cancel payment */
    public void cancelPayment() {
        waitingForCard = false;
        eventLogger.logTransaction("Payment cancelled");
        if (mainActivity != null) {
            mainActivity.onPaymentDeclined("Cancelled by user");
        }
    }

    /** Extract PAN from Track2 data */
    private String extractPan(String track2) {
        if (track2 == null) return "";
        int idx = track2.indexOf('=');
        return idx > 0 ? track2.substring(0, idx) : "";
    }
}
