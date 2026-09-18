package com.projectt48.T9.model;

import com.projectt48.T9.enums.SyncState;

import java.io.Serializable;

public class InternalDataDns implements Serializable {
    public SyncState syncState = SyncState.PENDING;
    public long lastModified = 0, lastSyncAt = 0;
    public String lastError = null;

    public SyncState getSyncState() {
        return syncState;
    }

    public void setSyncState(SyncState syncState) {
        this.syncState = syncState;
    }

    public long getLastModified() {
        return lastModified;
    }

    public void setLastModified(long lastModified) {
        this.lastModified = lastModified;
    }

    public long getLastSyncAt() {
        return lastSyncAt;
    }

    public void setLastSyncAt(long lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }
}
