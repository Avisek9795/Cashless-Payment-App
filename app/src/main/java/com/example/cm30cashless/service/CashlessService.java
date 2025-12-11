package com.example.cm30cashless.service;

import android.content.Context;
import android.hardware.cashless.CashlessManager;
import android.util.Log;
import com.example.cm30cashless.MainActivity;
import com.example.cm30cashless.event.CashlessEventMonitor;
import com.example.cm30cashless.event.EventLogger;
import com.example.cm30cashless.model.DeviceInfo;

public class CashlessService {
    private static final String TAG = "CashlessService";

    private CashlessManager mCashlessManager;
    private CashlessEventMonitor eventMonitor;
    private EventLogger eventLogger;
    private CommunicationMonitor commMonitor;
    private MDBNetworkMonitor mdbMonitor;

    private MainActivity mainActivity;
    private boolean isActive = false;
    private boolean isInitialized = false;
    private DeviceInfo deviceInfo;

    public CashlessService(Context context) {
        eventLogger = EventLogger.getInstance();
        commMonitor = new CommunicationMonitor();
        mdbMonitor = new MDBNetworkMonitor();
        initializeCashless(context);
    }

    private void initializeCashless(Context context) {
        try {
            eventLogger.logSystem("Initializing cashless service");

            mCashlessManager = CashlessManager.getInstance();
            if (mCashlessManager == null) {
                eventLogger.logError("Failed to get CashlessManager instance");
                return;
            }

            // Setup peripheral ID
            setupPeripheralId();

            // Setup configuration
            setupConfiguration();

            // Setup optional features
            setupOptionalFeatures();

            // Setup MDB communication
            setupMDBCommunication();

            // Register event monitor
            eventMonitor = new CashlessEventMonitor(this, commMonitor, mdbMonitor);
            mCashlessManager.registerMonitor(eventMonitor);

            // Start cashless service
            mCashlessManager.start();
            isActive = mCashlessManager.isActive();
            isInitialized = true;

            eventLogger.logSystem("Cashless service initialized successfully");
            eventLogger.logSystem("Service active: " + isActive);

            // Test MDB communication
            testMDBCommunication();

        } catch (Exception e) {
            eventLogger.logError("Cashless initialization failed: " + e.getMessage());
            Log.e(TAG, "Initialization error", e);
        }
    }

    private void setupPeripheralId() {
        try {
            byte[] manufacturerCode = {'c','t','k'};
            byte[] serialNumber = {'c','t','k','-','1','2','3','4','5','6','7','8'};
            byte[] modelNumber = {'c','m','3','0','1','2','3','4','5','6','7','8'};

            int result = mCashlessManager.setPeripheralId(manufacturerCode, serialNumber, modelNumber);
            eventLogger.logConfiguration("setPeripheralId result: " + result);

        } catch (Exception e) {
            eventLogger.logError("setPeripheralId failed: " + e.getMessage());
        }
    }

    private void setupConfiguration() {
        try {
            int result = mCashlessManager.setConfiguration(
                    0x03,       // Feature Level 3
                    0x1840,     // US Dollar
                    0x01,       // Scale Factor 1
                    0x02,       // 2 decimal places
                    0x05,       // 5 second timeout
                    0x0E        // Support MultiVend and CashSale
            );
            eventLogger.logConfiguration("setConfiguration result: " + result);

        } catch (Exception e) {
            eventLogger.logError("setConfiguration failed: " + e.getMessage());
        }
    }

    private void setupOptionalFeatures() {
        try {
            // Enable 'Always Idle' feature
            int result = mCashlessManager.setOptionalFeature(0x20);
            eventLogger.logConfiguration("setOptionalFeature result: " + result);

        } catch (Exception e) {
            eventLogger.logError("setOptionalFeature failed: " + e.getMessage());
        }
    }

    private void setupMDBCommunication() {
        try {
            // Set MDB address (from documentation: CM30 Cashless Address: 10H)
            eventLogger.logSystem("MDB Address: 10H (CM30 Cashless Device)");
            eventLogger.logSystem("MDB timeout: 5 seconds (configurable)");
            eventLogger.logSystem("MDB error recovery: Protocol-level + Application-level");

        } catch (Exception e) {
            eventLogger.logError("MDB communication setup failed: " + e.getMessage());
        }
    }

    public void testMDBCommunication() {
        eventLogger.logSystem("Testing MDB communication...");

        if (isActive && isInitialized) {
            eventLogger.logSystem("MDB Test: Communication ACTIVE - Ready for VMC commands");
        } else {
            eventLogger.logError("MDB Test: Communication INACTIVE");
        }
    }

    public void beginTestSession() {
        if (!isActive) {
            eventLogger.logError("Cannot begin session - service not active");
            return;
        }

        try {
            byte[] sessionData = new byte[9];
            // Funds available - not determined
            sessionData[0] = (byte)0xFF;
            sessionData[1] = (byte)0xFF;
            // Payment media ID - unknown
            sessionData[2] = (byte)0xFF;
            sessionData[3] = (byte)0xFF;
            sessionData[4] = (byte)0xFF;
            sessionData[5] = (byte)0xFF;
            sessionData[6] = 0x00; // Normal payment type
            sessionData[7] = 0x00; // Payment data
            sessionData[8] = 0x00;

            mCashlessManager.sendBeginSession(sessionData);
            eventLogger.logTransaction("Test session started");
            commMonitor.recordSessionStart();

        } catch (Exception e) {
            eventLogger.logError("beginTestSession failed: " + e.getMessage());
        }
    }

    public void cancelSession() {
        if (isActive) {
            try {
                mCashlessManager.sendSessionCancelRequest();
                eventLogger.logTransaction("Session cancelled");
                commMonitor.recordSessionComplete();
            } catch (Exception e) {
                eventLogger.logError("cancelSession failed: " + e.getMessage());
            }
        }
    }

    public void approveVendRequest(int amount) {
        try {
            byte[] approvalData = new byte[2];
            approvalData[0] = (byte)((amount >> 8) & 0xFF);
            approvalData[1] = (byte)(amount & 0xFF);

            mCashlessManager.sendVendApproved(approvalData);
            eventLogger.logTransaction("Vend approved for amount: " + amount);
            commMonitor.recordVendApproval();
            mdbMonitor.recordSuccessfulResponse();

        } catch (Exception e) {
            eventLogger.logError("approveVendRequest failed: " + e.getMessage());
            mdbMonitor.recordFailedResponse();
        }
    }

    public void denyVendRequest() {
        try {
            mCashlessManager.sendVendDenied();
            eventLogger.logTransaction("Vend denied");
            commMonitor.recordVendDenial();
            mdbMonitor.recordSuccessfulResponse();

        } catch (Exception e) {
            eventLogger.logError("denyVendRequest failed: " + e.getMessage());
            mdbMonitor.recordFailedResponse();
        }
    }

    public void sendReset() {
        try {
            mCashlessManager.sendJustReset();
            eventLogger.logSystem("Reset signal sent");
            mdbMonitor.recordSuccessfulResponse();

        } catch (Exception e) {
            eventLogger.logError("sendReset failed: " + e.getMessage());
            mdbMonitor.recordFailedResponse();
        }
    }

    // Getters and Setters
    public void setMainActivity(MainActivity activity) {
        this.mainActivity = activity;
    }

    public MainActivity getMainActivity() {
        return mainActivity;
    }

    public boolean isActive() { return isActive; }
    public boolean isInitialized() { return isInitialized; }
    public CommunicationMonitor getCommMonitor() { return commMonitor; }
    public MDBNetworkMonitor getMdbMonitor() { return mdbMonitor; }
    public DeviceInfo getDeviceInfo() { return deviceInfo; }

    public void destroy() {
        if (mCashlessManager != null) {
            try {
                mCashlessManager.destroy();
                isActive = false;
                eventLogger.logSystem("Cashless service destroyed");
            } catch (Exception e) {
                eventLogger.logError("Destroy failed: " + e.getMessage());
            }
        }
    }
}