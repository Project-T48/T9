package com.projectt48.T9.projectfiles;

import com.projectt48.T9.enums.LogChannel;
import com.projectt48.logFacility.LogAPI;

/** What differs from one project to the next. Every other class of this folder is the same everywhere. */
final class ThisProject {

    /** Its folder, under {@code project-t48}. */
    static final String NAME = "T9";

    /** The variable, or the system property, that names another folder. */
    static final String VARIABLE = "T9_DATA_DIR";

    private ThisProject() {
    }

    /** Where these classes say what they could not do, without stopping for it. */
    static void warn(String message) {
        LogAPI.warnFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), message);
    }
}
