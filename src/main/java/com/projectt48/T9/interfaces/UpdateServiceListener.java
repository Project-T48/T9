package com.projectt48.T9.interfaces;

import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.records.Countdown;

public interface UpdateServiceListener {
    void onStatusChanged(SyncState newStatus);

    void onCountdownTick(Countdown snapshot);

    void onCycleStarted();

    void onItemProcessed(String idDomain, DnsEntry item);

    void onCycleFinished();
}