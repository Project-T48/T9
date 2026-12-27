package com.projectt48.T9.server;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.Context;
import org.apache.catalina.LifecycleException;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Un vrai Tomcat, sur un port libre : à qui il répond, et ce qu'il croit d'un serveur HTTPS placé devant. */
class ServerNetworkTest {

    private static final InetAddress LOOPBACK = InetAddress.ofLiteral("127.0.0.1");

    @TempDir
    Path work;

    private Tomcat tomcat;

    @AfterEach
    void stop() throws Exception {
        if (tomcat == null) return;
        tomcat.stop();
        tomcat.destroy();
    }

    /** Répond ce que T10 lit de la demande pour calculer l'adresse de T9, et ouvre une session. */
    private int start(InetAddress address, List<InetAddress> proxies) throws Exception {
        tomcat = new Tomcat();
        tomcat.setBaseDir(work.toString());
        tomcat.setPort(0);
        ServerNetwork.listen(tomcat.getConnector(), address);
        ServerNetwork.trust(tomcat.getEngine(), proxies);
        final Context context = tomcat.addContext("", work.toString());
        Tomcat.addServlet(context, "seen", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
                request.getSession();
                response.getWriter().print(request.getScheme() + "://" + request.getServerName() + ":" + request.getServerPort()
                        + " " + request.isSecure() + " " + request.getRemoteAddr());
            }
        });
        context.addServletMappingDecoded("/", "seen");
        tomcat.start();
        return tomcat.getConnector().getLocalPort();
    }

    private static HttpResponse<String> ask(int port, String... headers) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/")).headers(headers).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }

    private static final String[] FROM_PROXY = {"X-Forwarded-For", "203.0.113.7", "X-Forwarded-Proto", "https"};

    private static Optional<InetAddress> otherAddress() throws Exception {
        return NetworkInterface.networkInterfaces().flatMap(NetworkInterface::inetAddresses)
                .filter(found -> found.getAddress().length == 4 && !found.isLoopbackAddress()).findFirst();
    }

    private static boolean answers(InetAddress address, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(address, port), 2000);
            return true;
        } catch (IOException refused) {
            return false;
        }
    }

    @Test
    void answersThisMachineOnly() throws Exception {
        final int port = start(LOOPBACK, List.of());
        assertTrue(answers(LOOPBACK, port));
        final Optional<InetAddress> other = otherAddress();
        assumeTrue(other.isPresent(), "aucune carte réseau");
        assertFalse(answers(other.get(), port), "T9 répond encore sur " + other.get());
    }

    @Test
    void answersEveryAddressWhenAsked() throws Exception {
        final int port = start(InetAddress.ofLiteral("0.0.0.0"), List.of());
        assertTrue(answers(LOOPBACK, port));
        final Optional<InetAddress> other = otherAddress();
        if (other.isPresent()) assertTrue(answers(other.get(), port));
    }

    @Test
    void aPortAlreadyTakenStopsTheStart() throws Exception {
        try (ServerSocket taken = new ServerSocket(0, 1, LOOPBACK)) {
            final Tomcat second = new Tomcat();
            second.setBaseDir(work.toString());
            second.setPort(taken.getLocalPort());
            ServerNetwork.listen(second.getConnector(), LOOPBACK);
            assertThrows(LifecycleException.class, second::start);
        }
    }

    @Test
    void believesTheHttpsServerInFront() throws Exception {
        final int port = start(LOOPBACK, List.of(LOOPBACK));
        final HttpResponse<String> response = ask(port, FROM_PROXY);
        assertEquals("https://127.0.0.1:443 true 203.0.113.7", response.body());
        assertTrue(response.headers().firstValue("Set-Cookie").orElseThrow().contains("Secure"));
        assertTrue(ask(port, "X-Forwarded-For", "203.0.113.7", "X-Forwarded-Proto", "https", "X-Forwarded-Port", "8443")
                .body().startsWith("https://127.0.0.1:8443 true"));
    }

    @Test
    void believesNobodyElse() throws Exception {
        final int port = start(LOOPBACK, List.of(InetAddress.ofLiteral("10.0.0.2")));
        final HttpResponse<String> response = ask(port, FROM_PROXY);
        assertEquals("http://127.0.0.1:" + port + " false 127.0.0.1", response.body());
        assertFalse(response.headers().firstValue("Set-Cookie").orElseThrow().contains("Secure"));
    }

    @Test
    void believesNobodyByDefault() throws Exception {
        final int port = start(LOOPBACK, List.of());
        assertEquals("http://127.0.0.1:" + port + " false 127.0.0.1", ask(port, FROM_PROXY).body());
    }

    @Test
    void anAddressTheMachineDoesNotHaveIsReplaced() {
        // 203.0.113.0/24 est réservé aux exemples : aucune machine ne le porte
        assertTrue(ServerNetwork.usable(InetAddress.ofLiteral("203.0.113.9"), Duration.ofMillis(50)).isLoopbackAddress());
        final InetAddress every = InetAddress.ofLiteral("0.0.0.0");
        assertEquals(every, ServerNetwork.usable(every, Duration.ZERO));
        assertEquals(LOOPBACK, ServerNetwork.usable(LOOPBACK, Duration.ZERO));
    }

    @Test
    void saysWhereToOpenIt() {
        assertTrue(ServerNetwork.describe(LOOPBACK, 5080).startsWith("http://127.0.0.1:5080, from this machine only"));
        assertTrue(ServerNetwork.describe(InetAddress.ofLiteral("0.0.0.0"), 5080).startsWith("http://localhost:5080, open to every"));
        assertTrue(ServerNetwork.describe(InetAddress.ofLiteral("2001:db8::1"), 5080).startsWith("http://[2001:db8:0:0:0:0:0:1]:5080"));
    }
}
