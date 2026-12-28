package com.projectt48.T9.server;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Un vrai Tomcat, sur un port libre, dont l'application web démarre ou non. */
class TomcatServerTest {

    @TempDir
    Path work;

    private Tomcat tomcat;

    @AfterEach
    void stop() throws Exception {
        if (tomcat == null) return;
        tomcat.stop();
        tomcat.destroy();
    }

    public static final class Failing implements ServletContextListener {
        @Override
        public void contextInitialized(ServletContextEvent event) {
            throw new IllegalStateException("refused");
        }
    }

    private void start(Class<? extends ServletContextListener> listener) throws Exception {
        tomcat = new Tomcat();
        tomcat.setBaseDir(work.toString());
        tomcat.setPort(0);
        ServerNetwork.listen(tomcat.getConnector(), InetAddress.ofLiteral("127.0.0.1"));
        final Context context = tomcat.addContext("", work.toString());
        if (listener != null) context.addApplicationListener(listener.getName());
        tomcat.start();
    }

    @Test
    void anApplicationThatFailedIsNotStarted() throws Exception {
        // Tomcat, lui, démarre sans se plaindre
        start(Failing.class);
        assertTrue(tomcat.getServer().getState().isAvailable());
        assertThrows(IllegalStateException.class, () -> TomcatServer.requireStarted(tomcat));
    }

    @Test
    void anApplicationThatRunsIsStarted() throws Exception {
        start(null);
        assertDoesNotThrow(() -> TomcatServer.requireStarted(tomcat));
    }
}
