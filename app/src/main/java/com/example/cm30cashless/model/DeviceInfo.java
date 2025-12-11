package com.example.cm30cashless.model;

public class DeviceInfo {
    public int featureLevel;
    public int currencyCode;
    public int scaleFactor;
    public int decimalPlaces;
    public int maxNonResponseTime;
    public int miscOptions;
    public int maxPrice;
    public int minPrice;

    // Getters
    public int getFeatureLevel() { return featureLevel; }
    public String getCurrencyCode() { return String.format("%04X", currencyCode); }
    public int getScaleFactor() { return scaleFactor; }
    public int getDecimalPlaces() { return decimalPlaces; }
    public int getMaxNonResponseTime() { return maxNonResponseTime; }
    public String getMiscOptions() { return String.format("%02X", miscOptions); }
}