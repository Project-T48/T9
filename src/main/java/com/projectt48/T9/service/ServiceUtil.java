package com.projectt48.T9.service;

import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.functions.IpLiteral;
import com.projectt48.T9.records.IpProviderSetting;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;

import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class ServiceUtil {

    /** L'adresse publique d'un compte, IPv4 ou non. Remplacée par les tests, qui n'appellent personne. */
    static BiFunction<String, Boolean, String> publicAddress = (idUser, ipv4) -> new ServiceUtil().fetchPublicIp(idUser, ipv4);

    /**
     * Un client par délai de connexion, partagé par tout le processus. Chaque instance créait le sien,
     * jamais fermé — deux par utilisateur à chaque cycle du moteur.
     */
    private static final ConcurrentHashMap<Integer, HttpClient> CLIENTS = new ConcurrentHashMap<>();

    private static HttpClient client() {
        return CLIENTS.computeIfAbsent(ipProviders().timeoutSeconds(),
                seconds -> HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(seconds)).build());
    }

    public String fetchPublicIp(String idUser, boolean ipv4) {
        String[] targets;
        if (ipv4) {
            ProviderIpV4 v4 = getConfigurationSetting(idUser).getIpV4();
            targets = new String[]{v4.getUrlMain(), v4.getUrlBackup1(), v4.getUrlBackup2()};
        } else {
            ProviderIpV6 v6 = getConfigurationSetting(idUser).getIpV6();
            targets = new String[]{v6.getUrlMain(), v6.getUrlBackup1(), v6.getUrlBackup2()};
        }

        // Boucle de failover
        for (String urlStr : targets) {
            if (urlStr == null || urlStr.isBlank()) continue;

            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(urlStr))
                        .timeout(Duration.ofSeconds(ipProviders().timeoutSeconds()))
                        .header("User-Agent", ipProviders().userAgent())
                        .GET()
                        .build();

                HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() == 200 && response.body() != null) {
                    String cleanedIp = response.body().trim();
                    // un fournisseur peut renvoyer du HTML, ou se tromper
                    if (isPublicAddress(cleanedIp, ipv4)) {
                        HistoryService.addressSeen(ipv4, cleanedIp);
                        return cleanedIp;
                    }
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception _) {
                // Reste silencieux pour passer proprement au provider de backup
            }
        }
        return null;
    }

    /** Délai et User-Agent des fournisseurs d'IP : section ipProviders, à chaud. */
    private static IpProviderSetting ipProviders() {
        return T9ConfigStore.store().active(T9ConfigStore.IP_PROVIDERS);
    }

    /**
     * Une adresse publique du type demandé. Une adresse de réseau local, ou une page d'erreur, serait écrite chez
     * le registrar pour toutes les entrées du compte : mieux vaut interroger le fournisseur suivant.
     *
     * <p>Une IPv4 transposée en IPv6 ({@code ::ffff:1.2.3.4}) est refusée : Java en fait une adresse IPv4.
     */
    static boolean isPublicAddress(String ip, boolean ipv4) {
        // elle est envoyée telle qu'elle est écrite : ni crochets, ni zone, ni zéros en tête
        if (ip == null || !ip.matches(ipv4 ? "(0|[1-9]\\d{0,2})(\\.(0|[1-9]\\d{0,2})){3}" : "[0-9a-fA-F:.]+")) return false;
        return IpLiteral.of(ip)
                .filter(address -> ipv4 ? address instanceof Inet4Address : address instanceof Inet6Address)
                .filter(IpLiteral::isPublic)
                .isPresent();
    }
}
