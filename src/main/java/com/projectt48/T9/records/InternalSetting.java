package com.projectt48.T9.records;

import java.io.Serializable;

public record InternalSetting(int portServer, boolean createService,
                              boolean runServiceInStartupApp) implements Serializable {
}
