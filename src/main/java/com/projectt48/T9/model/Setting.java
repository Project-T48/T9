package com.projectt48.T9.model;

import com.projectt48.T9.enums.UpdateFrequency;
import com.projectt48.T9.enums.IpSupport;
import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;

import java.io.Serializable;

public class Setting implements Serializable {
    private boolean permitCreateEntry = false, firstRunRunning = false;
    private IpSupport ipTypeVerify = IpSupport.IPV4_AND_IPV6;
    // une fois par jour, une adresse changée le matin restait fausse jusqu'au lendemain
    private UpdateFrequency updateFrequency = UpdateFrequency.EVERY_15_MINUTES;
    private ProviderIpV4 ipV4 = ProviderIpV4.provider_A;
    private ProviderIpV6 IpV6 = ProviderIpV6.provider_A;

    public boolean isPermitCreateEntry() {
        return permitCreateEntry;
    }

    public void setPermitCreateEntry(boolean permitCreateEntry) {
        this.permitCreateEntry = permitCreateEntry;
    }

    public boolean isFirstRunRunning() {
        return firstRunRunning;
    }

    public void setFirstRunRunning(boolean firstRunRunning) {
        this.firstRunRunning = firstRunRunning;
    }

    public IpSupport getIpTypeVerify() {
        return ipTypeVerify;
    }

    public void setIpTypeVerify(IpSupport ipTypeVerify) {
        this.ipTypeVerify = ipTypeVerify;
    }

    public UpdateFrequency getUpdateFrequency() {
        return updateFrequency;
    }

    public void setUpdateFrequency(UpdateFrequency updateFrequency) {
        this.updateFrequency = updateFrequency;
    }


    public ProviderIpV4 getIpV4() {
        return ipV4;
    }

    public void setIpV4(ProviderIpV4 ipV4) {
        this.ipV4 = ipV4;
    }

    public ProviderIpV6 getIpV6() {
        return IpV6;
    }

    public void setIpV6(ProviderIpV6 ipV6) {
        IpV6 = ipV6;
    }

}
