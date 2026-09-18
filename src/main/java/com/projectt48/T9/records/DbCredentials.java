package com.projectt48.T9.records;

import java.io.Serializable;

public record DbCredentials(String filePasswordHex, String userPassword) implements Serializable {
}