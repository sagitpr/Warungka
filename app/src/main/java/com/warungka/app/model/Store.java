package com.warungka.app.model;

import java.io.Serializable;

public class Store implements Serializable {
    private final String id;
    private final String name;
    private final String category;
    private final double distanceKm;
    private final double rating;
    private int followers;
    private final boolean trending;
    private boolean followed;
    private final String activeVoucher;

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
    public String getCategory() { return category; }
    public double getDistanceKm() { return distanceKm; }
    public double getRating() { return rating; }
    public int getFollowers() { return followers; }
    public void setFollowers(int followers) { this.followers = followers; }
    public boolean isTrending() { return trending; }
    public boolean isFollowed() { return followed; }
    public void setFollowed(boolean followed) { this.followed = followed; }
    public String getActiveVoucher() { return activeVoucher; }
}
