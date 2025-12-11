package com.example.cm30cashless.event;

import android.hardware.cashless.ICashlessEventMonitor;
import android.os.RemoteException;
import android.util.Log;
import com.example.cm30cashless.MainActivity;
import com.example.cm30cashless.service.CashlessService;
import com.example.cm30cashless.service.CommunicationMonitor;
import com.example.cm30cashless.service.MDBNetworkMonitor;
import com.example.cm30cashless.model.DeviceInfo;

public class CashlessEventMonitor extends ICashlessEventMonitor.Stub {
    private static final String TAG = "CashlessEventMonitor";

    private CashlessService cashlessService;
    private EventLogger eventLogger;
    private CommunicationMonitor commMonitor;
    private MDBNetworkMonitor mdbMonitor;

    public CashlessEventMonitor(CashlessService service, CommunicationMonitor commMonitor, MDBNetworkMonitor mdbMonitor) {
        this.cashlessService = service;
        this.commMonitor = commMonitor;
        this.mdbMonitor = mdbMonitor;
        this.eventLogger = EventLogger.getInstance();
    }

    @Override
    public void onInitialComplete(byte[] cashlessInfo, byte[] vmcInfo) {
        eventLogger.logSystem("=== onInitialComplete ===");
        commMonitor.recordInitialization();
        mdbMonitor.recordInitialization();

        try {
            // Parse and log cashless device information
            if (cashlessInfo != null && cashlessInfo.length >= 51) {
                parseCashlessInfo(cashlessInfo);
            }

            // Parse and log VMC information
            if (vmcInfo != null && vmcInfo.length >= 33) {
                parseVmcInfo(vmcInfo);
            }

            eventLogger.logSystem("Initialization complete - devices ready");

        } catch (Exception e) {
            eventLogger.logError("Error in onInitialComplete: " + e.getMessage());
        }
    }

    @Override
    public void onReset() {
        eventLogger.logSystem("=== onReset ===");
        commMonitor.recordReset();
        mdbMonitor.recordReset();

        try {
            // Respond to reset as required by specification
            cashlessService.sendReset();
            eventLogger.logSystem("Reset response sent");
        } catch (Exception e) {
            eventLogger.logError("Reset handling failed: " + e.getMessage());
        }
    }

    @Override
    public void onSetupMaxMinPrices(byte[] data) {
        eventLogger.logSystem("=== onSetupMaxMinPrices ===");

        if (data != null && data.length >= 4) {
            int maxPrice = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
            int minPrice = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);

            eventLogger.logConfiguration(String.format("Price range - Max: %d, Min: %d", maxPrice, minPrice));
        }
    }

    @Override
    public void onVendRequest(byte[] data) {
        eventLogger.logTransaction("=== onVendRequest ===");
        commMonitor.recordVendRequest();
        mdbMonitor.recordVendRequest();

        try {
            if (data != null && data.length >= 4) {
                int itemPrice = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
                int itemNumber = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);

                eventLogger.logTransaction(String.format("Vend Request - Price: %d, Item: %d",
                        itemPrice, itemNumber));

                // Notify main activity to start payment process
                MainActivity mainActivity = cashlessService.getMainActivity();
                if (mainActivity != null) {
                    mainActivity.onVendRequestReceived(itemPrice, itemNumber);
                } else {
                    eventLogger.logError("Main activity not available for vend request");
                    // Fallback: auto-approve for testing
                    cashlessService.approveVendRequest(itemPrice);
                }

            } else {
                eventLogger.logError("Invalid vend request data length: " + (data != null ? data.length : "null"));
            }
        } catch (Exception e) {
            eventLogger.logError("Vend request handling failed: " + e.getMessage());
        }
    }

    @Override
    public void onVendCancel() {
        eventLogger.logTransaction("=== onVendCancel ===");
        commMonitor.recordVendCancel();
        mdbMonitor.recordVendCancel();

        try {
            cashlessService.denyVendRequest();
        } catch (Exception e) {
            eventLogger.logError("Vend cancel handling failed: " + e.getMessage());
        }
    }

    @Override
    public void onVendSuccess(byte[] data) {
        eventLogger.logTransaction("=== onVendSuccess ===");
        commMonitor.recordVendSuccess();
        mdbMonitor.recordVendSuccess();

        if (data != null && data.length >= 2) {
            int itemNumber = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
            eventLogger.logTransaction("Vend successful for item: " + itemNumber);
        }
    }

    @Override
    public void onVendFailure(byte[] data) {
        eventLogger.logTransaction("=== onVendFailure ===");
        commMonitor.recordVendFailure();
        mdbMonitor.recordVendFailure();

        try {
            // Send ACK to indicate refund success
            cashlessService.sendReset(); // Using sendJustReset as ACK equivalent
            eventLogger.logTransaction("Vend failure acknowledged");
        } catch (Exception e) {
            eventLogger.logError("Vend failure handling failed: " + e.getMessage());
        }
    }

    @Override
    public void onSessionComplete() {
        eventLogger.logTransaction("=== onSessionComplete ===");
        commMonitor.recordSessionComplete();
        mdbMonitor.recordSessionComplete();
    }

    @Override
    public void onCashSale(byte[] data) {
        eventLogger.logTransaction("=== onCashSale ===");
        // Handle cash sale events if needed
    }

    // Implement other required methods with empty implementations for now
    @Override public void onNegativeVendRequest(byte[] data) {}
    @Override public void onSelectionDenied(byte[] data) {}
    @Override public void onCouponReply(byte[] data) {}
    @Override public void onReaderDisable() {}
    @Override public void onReaderEnable() {}
    @Override public void onReaderCancel() {}
    @Override public void onReaderDataEntryResponse(byte[] dataEntry) {}
    @Override public void onRevalueRequest(byte[] data) {}

    @Override
    public void onRevalueLimitRequest() throws RemoteException {

    }

    @Override public void onSyncTimeDate(byte[] timeDate) {}
    @Override public void onDiagnostics(byte[] data) {}

    private void parseCashlessInfo(byte[] cashlessInfo) {
        try {
            DeviceInfo deviceInfo = new DeviceInfo();

            deviceInfo.featureLevel = cashlessInfo[0] & 0xFF;
            deviceInfo.currencyCode = ((cashlessInfo[1] & 0xFF) << 8) | (cashlessInfo[2] & 0xFF);
            deviceInfo.scaleFactor = cashlessInfo[3] & 0xFF;
            deviceInfo.decimalPlaces = cashlessInfo[4] & 0xFF;
            deviceInfo.maxNonResponseTime = cashlessInfo[5] & 0xFF;
            deviceInfo.miscOptions = cashlessInfo[6] & 0xFF;

            eventLogger.logConfiguration("Cashless Device Info:");
            eventLogger.logConfiguration("  Feature Level: " + deviceInfo.featureLevel);
            eventLogger.logConfiguration("  Currency Code: " + String.format("%04X", deviceInfo.currencyCode));
            eventLogger.logConfiguration("  Scale Factor: " + deviceInfo.scaleFactor);
            eventLogger.logConfiguration("  Decimal Places: " + deviceInfo.decimalPlaces);
            eventLogger.logConfiguration("  Max Non-Response Time: " + deviceInfo.maxNonResponseTime + "s");
            eventLogger.logConfiguration("  Misc Options: " + String.format("%02X", deviceInfo.miscOptions));

        } catch (Exception e) {
            eventLogger.logError("Error parsing cashless info: " + e.getMessage());
        }
    }

    private void parseVmcInfo(byte[] vmcInfo) {
        try {
            int vmcFeatureLevel = vmcInfo[0] & 0xFF;
            int displayColumns = vmcInfo[1] & 0xFF;
            int displayRows = vmcInfo[2] & 0xFF;

            eventLogger.logConfiguration("VMC Info:");
            eventLogger.logConfiguration("  Feature Level: " + vmcFeatureLevel);
            eventLogger.logConfiguration("  Display: " + displayColumns + "x" + displayRows);

        } catch (Exception e) {
            eventLogger.logError("Error parsing VMC info: " + e.getMessage());
        }
    }
}