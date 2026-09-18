package com.projectt48.T9.model;

import org.jetbrains.annotations.NotNull;

import java.io.Serializable;
import java.util.ArrayList;

public class Register implements Serializable {
    private @NotNull String idRegister = "";
    private @NotNull ArrayList<String> listIdConf = new ArrayList<>();


    public @NotNull String getIdRegister() {
        return idRegister;
    }

    public void setIdRegister(@NotNull String idRegister) {
        this.idRegister = idRegister;
    }

    public @NotNull ArrayList<String> getListIdConf() {
        return listIdConf;
    }

    public void setListIdConf(@NotNull ArrayList<String> listIdConf) {
        this.listIdConf = listIdConf;
    }

    public void addListIdRegister(@NotNull String idRegister) {
        if (!this.listIdConf.contains(idRegister)) this.listIdConf.add(idRegister);
    }

    public void removeListIdDomain(@NotNull String idRegister) {
        this.listIdConf.remove(idRegister);
    }
}
