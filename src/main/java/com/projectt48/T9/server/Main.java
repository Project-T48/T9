package com.projectt48.T9.server;

import com.projectt48.T9.configstore.ProcessSupervisor;
import com.projectt48.T9.service.T9ConfigStore;

/**
 * Le programme à lancer, à la main comme en service : il lance {@link StartedEmbed} sous supervision. Voir
 * {@code src/main/dist/service/} pour WinSW et systemd.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        System.exit(new ProcessSupervisor(StartedEmbed.class.getName(), T9ConfigStore.PROPERTY_SUPERVISED)
                .installShutdownHook()
                .run(args));
    }
}
