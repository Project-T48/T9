package com.projectt48.T9.model;

import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.records.RecordType;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;

import java.io.Serializable;
import java.util.ArrayList;

public class DnsEntry implements Serializable {

    /** Le nom sous lequel {@link ExtraFeature} garde le passage par le proxy du registrar. */
    public static final String PROXIED = "proxied";

    public @Nullable ArrayList<RecordType> recordTypeList = new ArrayList<>();
    public @Nullable ArrayList<ExtraFeature> extraFeatures = new ArrayList<>();
    public @NotNull String subDomainName = "";
    public @NotNull String idSubDomain = "";
    public @NotNull IpSupport ipSupport = com.projectt48.T9.enums.IpSupport.IPV4_AND_IPV6;
    public boolean domainVerified = true;
    public long dateCreated = 0;
    public InternalDataDns internalData = new InternalDataDns();
    private int ttl = 0;

    public InternalDataDns getInternalData() {
        return internalData;
    }

    public void setInternalData(InternalDataDns internalData) {
        this.internalData = internalData;
    }

    public long getDateCreated() {
        return dateCreated;
    }

    public void setDateCreated(long dateCreated) {
        this.dateCreated = dateCreated;
    }

    @Nullable
    public ArrayList<RecordType> getRecordTypeList() {
        return recordTypeList;
    }

    public void setRecordTypeList(@Nullable ArrayList<RecordType> recordTypeList) {
        this.recordTypeList = recordTypeList;
    }

    public void addRecordType(@Nullable RecordType recordType) {
        if (this.recordTypeList == null) this.recordTypeList = new ArrayList<>();
        this.recordTypeList.add(recordType);
    }


    @Nullable
    public ArrayList<ExtraFeature> getExtraFeatures() {
        return extraFeatures;
    }

    public void setExtraFeatures(@Nullable ArrayList<ExtraFeature> extraFeatures) {
        this.extraFeatures = extraFeatures;
    }

    public void addExtraFeatures(@Nullable ExtraFeature extraFeatures) {
        if (this.extraFeatures == null) this.extraFeatures = new ArrayList<>();
        this.extraFeatures.add(extraFeatures);
    }

    /** Les visiteurs passent par le registrar, qui masque l'adresse de l'entrée. */
    public boolean isProxied() {
        return extraFeatures != null && extraFeatures.stream()
                .anyMatch(feature -> PROXIED.equals(feature.getFeatureName()) && Boolean.parseBoolean(feature.getFeatureValue()));
    }

    public void setProxied(boolean proxied) {
        if (extraFeatures == null) extraFeatures = new ArrayList<>();
        extraFeatures.removeIf(feature -> PROXIED.equals(feature.getFeatureName()));
        extraFeatures.add(new ExtraFeature(PROXIED, Boolean.toString(proxied)));
    }

    public String getSubDomainName() {
        return subDomainName;
    }

    public void setSubDomainName(String subDomainName) {
        this.subDomainName = subDomainName;
    }

    public String getIdSubDomain() {
        return idSubDomain;
    }

    public void setIdSubDomain(String idSubDomain) {
        this.idSubDomain = idSubDomain;
    }

    public IpSupport getIpSupport() {
        return ipSupport;
    }

    public void setIpSupport(IpSupport ipSupport) {
        this.ipSupport = ipSupport;
    }


    public boolean isDomainVerified() {
        return domainVerified;
    }

    public void setDomainVerified(boolean domainVerified) {
        this.domainVerified = domainVerified;
    }

    public int getTtl() {
        return ttl;
    }

    public void setTtl(int ttl) {
        this.ttl = ttl;
    }
}
