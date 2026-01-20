package com.example.cm30cashless.service;

import android.content.Context;
import android.os.Bundle;
import android.os.RemoteException;

import com.ciontek.hardware.aidl.AidlConstantsV2;
import com.ciontek.hardware.aidl.readcard.CheckCardCallbackV2;
import com.ciontek.hardware.aidl.readcard.ReadCardOptV2;
import com.ciontek.hardware.aidl.emv.EMVOptV2;
import com.example.cm30cashless.MainActivity;
import com.example.cm30cashless.event.EventLogger;

import java.io.IOException;
import java.util.List;

import okhttp3.*;
import com.google.gson.Gson;

import pos.paylib.posPayKernel;

public class PaymentProcessor {
    private static final String TAG = "PaymentProcessor";

    private EventLogger eventLogger;
    private MainActivity mainActivity;
    private EMVOptV2 emvOpt;
    private posPayKernel mPosPayKernel;
    private ReadCardOptV2 readCardOpt;

    private boolean isConnect = false;
    private boolean waitingForCard = false;

    // Paysley server info (replace with actual keys)
    private final String merchantId = "565500001140074";
    private final String apiKey = "py_test_fTPAA5vSDHCU5MxnuBhK";
    private final String paysleyUrl = "https://test.paysley.io/v2/payment-requests/";

    private final OkHttpClient httpClient = new OkHttpClient();
    private final Gson gson = new Gson();

    public PaymentProcessor(Context context) {
        this.eventLogger = EventLogger.getInstance();
        mPosPayKernel = posPayKernel.getInstance();

        // Initialize PaySDK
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
            emvOpt = mPosPayKernel.mEmvOpt;

            if (emvOpt != null) {
                eventLogger.logSystem("EMV SDK available for card reading");
            } else {
                eventLogger.logError("EMV SDK not available!");
            }
        }

        @Override
        public void onDisconnectPaySDK() {
            eventLogger.logSystem("PaySDK disconnected");
            isConnect = false;
            readCardOpt = null;
            emvOpt = null;
        }
    };

    /** Start waiting for card */
    public void startCardReading(int amount) {
        if (!isConnect || readCardOpt == null) {
            eventLogger.logError("SDK not ready");
            if (mainActivity != null) mainActivity.onCardReadError("SDK not ready");
            return;
        }

        waitingForCard = true;
        eventLogger.logTransaction("Waiting for card... Amount=" + amount);

        int cardTypeMask =
                AidlConstantsV2.CardType.MAGNETIC.getValue()
                        | AidlConstantsV2.CardType.IC.getValue()
                        | AidlConstantsV2.CardType.NFC.getValue();

        try {
            readCardOpt.checkCard(cardTypeMask, mCheckCardCallback, 60);
        } catch (RemoteException e) {
            eventLogger.logError(e.getMessage());
            if (mainActivity != null) mainActivity.onCardReadError(e.getMessage());
        }
    }

    /** Card callback */
    private final CheckCardCallbackV2 mCheckCardCallback = new CheckCardCallbackV2.Stub() {
        @Override
        public void findMagCard(Bundle bundle) {
            if (!waitingForCard) return;
            waitingForCard = false;

            String track2 = bundle.getString("TRACK2");
            String pan = extractPan(track2);
            eventLogger.logTransaction("MAG CARD READ PAN=" + pan);
            notifyCardDetected("MAGNETIC", pan);
        }

        @Override
        public void findICCard(String atr) {
            if (!waitingForCard) return;
            waitingForCard = false;

            eventLogger.logTransaction("IC CARD INSERTED ATR=" + atr);
            notifyCardDetected("CHIP", "IC_CARD");
        }

        @Override
        public void findRFCard(String uuid) {
            if (!waitingForCard) return;
            waitingForCard = false;

            eventLogger.logTransaction("NFC CARD TAPPED UUID=" + uuid);
            notifyCardDetected("CONTACTLESS", "NFC_CARD");
        }

        @Override
        public void onError(int code, String message) {
            if (code == -2821 || code == -2820) return; // still waiting
            waitingForCard = false;
            eventLogger.logError("Card error " + code + ": " + message);
            if (mainActivity != null) mainActivity.onPaymentDeclined(message);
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

    /** Process payment through Paysley server */
    public void processPayment(int amount, String pan, String cardType) {
        if (pan == null || pan.isEmpty()) {
            if (mainActivity != null) mainActivity.onPaymentDeclined("Invalid card data");
            return;
        }

        eventLogger.logTransaction("Sending transaction to Paysley - Amount: " + amount);

        TransactionRequest reqObj = new TransactionRequest(merchantId, amount, pan, cardType);
        String json = gson.toJson(reqObj);

        Request request = new Request.Builder()
                .url(paysleyUrl)
                .post(RequestBody.create(json, MediaType.get("application/json")))
                .addHeader("Authorization", "Bearer " + apiKey)
                .build();

        httpClient.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                eventLogger.logError("Paysley transaction failed: " + e.getMessage());
                if (mainActivity != null) mainActivity.onPaymentDeclined("Paysley error: " + e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                if (!response.isSuccessful()) {
                    eventLogger.logError("Paysley rejected transaction: " + response.code());
                    if (mainActivity != null) mainActivity.onPaymentDeclined("Paysley rejected transaction");
                    return;
                }

                String respBody = response.body().string();
                TransactionResponse respObj = gson.fromJson(respBody, TransactionResponse.class);

                if ("APPROVED".equalsIgnoreCase(respObj.status)) {
                    if (mainActivity != null) mainActivity.onPaymentApproved(respObj.authCode);
                } else {
                    if (mainActivity != null) mainActivity.onPaymentDeclined(respObj.status);
                }
            }
        });
    }

    /** Cancel payment */
    public void cancelPayment() {
        waitingForCard = false;
        eventLogger.logTransaction("Payment cancelled");
        if (mainActivity != null) mainActivity.onPaymentDeclined("Cancelled by user");
    }

    /** Extract PAN from Track2 data */
    private String extractPan(String track2) {
        if (track2 == null) return "";
        int idx = track2.indexOf('=');
        return idx > 0 ? track2.substring(0, idx) : "";
    }

    /** Transaction request / response objects */
    private static class TransactionRequest {
        String merchantId;
        int amount;
        String pan;
        String cardType;

        TransactionRequest(String merchantId, int amount, String pan, String cardType) {
            this.merchantId = merchantId;
            this.amount = amount;
            this.pan = pan;
            this.cardType = cardType;
        }
    }

    private static class TransactionResponse {
        String transactionId;
        String status;
        String authCode;
    }
}
