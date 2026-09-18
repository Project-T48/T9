package com.projectt48.T9.model;


import jakarta.validation.constraints.NotNull;

import java.io.Serializable;

public class CloudflareConf implements Serializable {
    private @NotNull String zoneId = "", tokenAuth = "", idRegister = "";

    public @NotNull String getZoneId() {
        return zoneId;
    }

    public void setZoneId(@NotNull String zoneId) {
        this.zoneId = zoneId;
    }

    public @NotNull String getTokenAuth() {
        return tokenAuth;
    }

    public void setTokenAuth(@NotNull String tokenAuth) {
        this.tokenAuth = tokenAuth;
    }

    public @NotNull String getIdRegister() {
        return idRegister;
    }

    public void setIdRegister(@NotNull String idRegister) {
        this.idRegister = idRegister;
    }
}
