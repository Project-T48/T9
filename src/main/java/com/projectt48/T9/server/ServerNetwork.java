package com.projectt48.T9.server;

import org.apache.catalina.Engine;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.valves.RemoteIpValve;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** À qui le serveur embarqué répond, et qui il croit. */
final class ServerNetwork {

    private static final System.Logger LOGGER = System.getLogger(ServerNetwork.class.getName());

    private ServerNetwork() {
    }

    /**
     * Sans adresse, Tomcat répondait sur toutes celles de la machine. Et devant un port déjà pris, il continuait :
     * T9 tournait sans console, son moteur en marche, peut-être à côté d'un autre T9.
     */
    static void listen(Connector connector, InetAddress address) {
        connector.setProperty("address", address.getHostAddress());
        connector.setThrowOnFailure(true);
    }

    /**
     * Croit ces serveurs, et eux seuls, sur ce que le visiteur a demandé : son adresse, HTTPS et le port.
     *
     * <p>Sans cela, T9 placé derrière un serveur HTTPS se croit en HTTP : ni HSTS, ni cookie de session
     * {@code Secure}, et une adresse fausse donnée aux clés d'accès et à la connexion par un autre service. D'un
     * autre que ces serveurs, les mêmes en-têtes sont ignorés : n'importe quel visiteur peut les écrire.
     */
    static void trust(Engine engine, List<InetAddress> proxies) {
        if (proxies.isEmpty()) return;
        final RemoteIpValve valve = new RemoteIpValve();
        // remplace la liste de Tomcat, qui croit tous les réseaux privés
        valve.setInternalProxies(proxies.stream()
                .map(proxy -> Pattern.quote(proxy.getHostAddress()))
                .collect(Collectors.joining("|")));
        valve.setProtocolHeader("X-Forwarded-Proto");
        valve.setPortHeader("X-Forwarded-Port");
        engine.getPipeline().addValve(valve);
    }

    /**
     * L'adresse demandée si la machine la porte, sinon la boucle locale : le moteur tourne, et la console reste
     * joignable depuis la machine elle-même. Au démarrage de la machine, le réseau peut arriver après T9 : il
     * est attendu.
     */
    static InetAddress usable(InetAddress wanted, Duration patience) {
        final long end = System.nanoTime() + patience.toNanos();
        while (!carried(wanted)) {
            if (System.nanoTime() >= end) {
                final InetAddress loopback = InetAddress.getLoopbackAddress();
                LOGGER.log(System.Logger.Level.ERROR, "This machine does not have the address " + wanted.getHostAddress()
                        + ": listening on " + loopback.getHostAddress() + " instead.");
                return loopback;
            }
            try {
                Thread.sleep(Math.min(1000, patience.toMillis()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return InetAddress.getLoopbackAddress();
            }
        }
        return wanted;
    }

    private static boolean carried(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress()) return true;
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException e) {
            return false;
        }
    }

    /** Où ouvrir T9, et pour qui. */
    static String describe(InetAddress address, int port) {
        if (address.isAnyLocalAddress()) return "http://localhost:" + port + ", open to every machine that can reach this one.";
        final String host = address instanceof Inet6Address ? "[" + address.getHostAddress() + "]" : address.getHostAddress();
        return "http://" + host + ":" + port + (address.isLoopbackAddress()
                ? ", from this machine only. To open it to others: console, Server, or the arguments <port> <address>."
                : ", open to the machines that can reach this address.");
    }
}
