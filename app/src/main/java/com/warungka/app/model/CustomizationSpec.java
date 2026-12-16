package com.warungka.app.model;

import java.io.Serializable;

public class CustomizationSpec implements Serializable {
    private String id;
    private String name;
    private String optionValue;
    private double additionalPrice;

    public CustomizationSpec() {
    }

    public CustomizationSpec(String id, String name, String optionValue, double additionalPrice) {
        this.id = id;
        this.name = name;
        this.optionValue = optionValue;
        this.additionalPrice = additionalPrice;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getOptionValue() {
        return optionValue;
    }

    public void setOptionValue(String optionValue) {
        this.optionValue = optionValue;
    }

    public double getAdditionalPrice() {
        return additionalPrice;
    }

    public void setAdditionalPrice(double additionalPrice) {
        this.additionalPrice = additionalPrice;
    }
}
