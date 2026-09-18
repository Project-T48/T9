package com.projectt48.T9.model;

import java.io.Serializable;

public class RegisterString implements Serializable {
    private static final long serialVersionUID = 1L; // Recommandé pour la sérialisation stable

    private String name;
    private String fontAwesomeV6;
    private String idRegister;

    public RegisterString(String idRegister, String name, String fontAwesomeV6) {
        this.idRegister = idRegister;
        this.name = name;
        this.fontAwesomeV6 = fontAwesomeV6;
    }

    public String getIdRegister() {
        return idRegister;
    }

    public void setIdRegister(String idRegister) {
        this.idRegister = idRegister;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFontAwesomeV6() {
        return fontAwesomeV6;
    }

    public void setFontAwesomeV6(String fontAwesomeV6) {
        this.fontAwesomeV6 = fontAwesomeV6;
    }
}