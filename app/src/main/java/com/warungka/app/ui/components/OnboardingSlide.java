package com.warungka.app.ui.components;

public class OnboardingSlide {
    private final String drawableName;
    private final String assetFallbackPath;
    private final String title;
    private final String description;

    public OnboardingSlide(String drawableName, String assetFallbackPath, String title, String description) {
        this.drawableName = drawableName;
        this.assetFallbackPath = assetFallbackPath;
        this.title = title;
        this.description = description;
    }

    public String getDrawableName() {
        return drawableName;
    }

    public String getAssetFallbackPath() {
        return assetFallbackPath;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }
}
