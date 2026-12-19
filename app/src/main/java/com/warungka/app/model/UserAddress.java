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
    private String province = "";
    private String city = "";
    private String district = "";
    private String subdistrict = "";
    private String postalCode = "";
    private String landmark = "";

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
    public String getProvince() { return province; }
    public void setProvince(String province) { this.province = province != null ? province : ""; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city != null ? city : ""; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district != null ? district : ""; }
    public String getSubdistrict() { return subdistrict; }
    public void setSubdistrict(String subdistrict) { this.subdistrict = subdistrict != null ? subdistrict : ""; }
    public String getPostalCode() { return postalCode; }
    public void setPostalCode(String postalCode) { this.postalCode = postalCode != null ? postalCode : ""; }
    public String getLandmark() { return landmark; }
    public void setLandmark(String landmark) { this.landmark = landmark != null ? landmark : ""; }
}
