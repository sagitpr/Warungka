package com.warungka.app.model;

import java.io.Serializable;

public class UserAddress implements Serializable {
    private final String id;
    private final String label;
    private final String recipientName;
    private final String phone;
    private final String fullAddress;
    private final double latitude;
    private final double longitude;
    private boolean isPrimary;

    public UserAddress(String id, String label, String recipientName, String phone,
                       String fullAddress, double latitude, double longitude, boolean isPrimary) {
        this.id = id;
        this.label = label;
        this.recipientName = recipientName;
        this.phone = phone;
        this.fullAddress = fullAddress;
        this.latitude = latitude;
        this.longitude = longitude;
        this.isPrimary = isPrimary;
    }

    public String getId() { return id; }
    public String getLabel() { return label; }
    public String getRecipientName() { return recipientName; }
    public String getPhone() { return phone; }
    public String getFullAddress() { return fullAddress; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
}
