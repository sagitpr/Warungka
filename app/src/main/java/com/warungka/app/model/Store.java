package com.warungka.app.model;

import java.io.Serializable;

public class Store implements Serializable {
    private final String id;
    private String name;
    private String category;
    private double distanceKm;
    private double rating;
    private int followers;
    private final boolean trending;
    private boolean followed;
    private String activeVoucher;
    private String description = "";
    private String address = "Jl. Cihideung, Tasikmalaya";
    private double latitude = -7.3274;
    private double longitude = 108.2207;
    private boolean open = true;
    private String openHours = "08:00 - 20:00";
    private double deliveryRadiusKm = 5.0;
    private double baseShippingIdr = 8000.0;
    private double freeShippingMinIdr = 100000.0;
    private boolean allowPickup = true;
    private boolean allowDelivery = true;
    private String avatarUri = "";
    private String bannerUri = "";
    private int totalVisitors = 0;

    public Store(String id, String name, String category, double distanceKm, double rating,
                 int followers, boolean trending, boolean followed, String activeVoucher) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.distanceKm = distanceKm;
        this.rating = rating;
        this.followers = followers;
        this.trending = trending;
        this.followed = followed;
        this.activeVoucher = activeVoucher;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) { this.distanceKm = distanceKm; }
    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }
    public int getFollowers() { return followers; }
    public void setFollowers(int followers) { this.followers = followers; }
    public boolean isTrending() { return trending; }
    public boolean isFollowed() { return followed; }
    public void setFollowed(boolean followed) { this.followed = followed; }
    public String getActiveVoucher() { return activeVoucher; }
    public void setActiveVoucher(String activeVoucher) { this.activeVoucher = activeVoucher; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }
    public String getOpenHours() { return openHours; }
    public void setOpenHours(String openHours) { this.openHours = openHours; }
    public double getDeliveryRadiusKm() { return deliveryRadiusKm; }
    public void setDeliveryRadiusKm(double deliveryRadiusKm) { this.deliveryRadiusKm = Math.max(0.0, deliveryRadiusKm); }
    public double getBaseShippingIdr() { return baseShippingIdr; }
    public void setBaseShippingIdr(double baseShippingIdr) { this.baseShippingIdr = Math.max(0.0, baseShippingIdr); }
    public double getFreeShippingMinIdr() { return freeShippingMinIdr; }
    public void setFreeShippingMinIdr(double freeShippingMinIdr) { this.freeShippingMinIdr = Math.max(0.0, freeShippingMinIdr); }
    public boolean isAllowPickup() { return allowPickup; }
    public void setAllowPickup(boolean allowPickup) { this.allowPickup = allowPickup; }
    public boolean isAllowDelivery() { return allowDelivery; }
    public void setAllowDelivery(boolean allowDelivery) { this.allowDelivery = allowDelivery; }
    public String getAvatarUri() { return avatarUri; }
    public void setAvatarUri(String avatarUri) { this.avatarUri = avatarUri; }
    public String getBannerUri() { return bannerUri; }
    public void setBannerUri(String bannerUri) { this.bannerUri = bannerUri; }
    public int getTotalVisitors() { return totalVisitors; }
    public void setTotalVisitors(int totalVisitors) { this.totalVisitors = totalVisitors; }
}
