package com.projectt48.T9.model;

import java.io.Serializable;

public class ExtraFeature implements Serializable {
    private String featureName;
    private String featureValue;

    public ExtraFeature(String featureName, String featureValue) {
        this.featureName = featureName;
        this.featureValue = featureValue;
    }

    public ExtraFeature() {
    }

    public String getFeatureName() {
        return featureName;
    }

    public void setFeatureName(String featureName) {
        this.featureName = featureName;
    }

    public String getFeatureValue() {
        return featureValue;
    }

    public void setFeatureValue(String featureValue) {
        this.featureValue = featureValue;
    }
}
