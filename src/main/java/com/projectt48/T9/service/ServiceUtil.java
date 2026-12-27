package com.projectt48.T9.service;

import com.projectt48.T9.enums.ProviderIpV4;
import com.projectt48.T9.enums.ProviderIpV6;
import com.projectt48.T9.records.IpProviderSetting;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

import static com.projectt48.T9.service.SettingService.getConfigurationSetting;

public class ServiceUtil {

    /** L'adresse publique d'un compte, IPv4 ou non. Remplacée par les tests, qui n'appellent personne. */
    static BiFunction<String, Boolean, String> publicAddress = (idUser, ipv4) -> new ServiceUtil().fetchPublicIp(idUser, ipv4);

    /** Quatre octets de 0 à 255 : l'ancienne expression acceptait 999.999.999.999. */
    private static final Pattern IPV4_PATTERN = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    /** Les seuls caractères possibles d'une adresse IPv6 littérale ; la forme est vérifiée ensuite. */
    private static final Pattern IPV6_CHARACTERS = Pattern.compile("^[0-9a-fA-F:.]+$");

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
                    // Validation du format avant validation finale : un fournisseur peut renvoyer du HTML
                    if (isValidIpFormat(cleanedIp, ipv4)) {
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
     * Une adresse IPv4 en notation décimale pointée, ou une adresse IPv6 littérale.
     *
     * <p>L'IPv6 est vérifiée par l'analyseur du JDK, qui ne fait aucune résolution DNS pour une chaîne
     * contenant « : ». Une adresse IPv4 transposée ({@code ::ffff:1.2.3.4}) est refusée : ce n'est pas
     * une adresse IPv6 publique.
     */
    static boolean isValidIpFormat(String ip, boolean checkIpv4) {
        if (ip == null || ip.isEmpty()) return false;
        if (checkIpv4) return IPV4_PATTERN.matcher(ip).matches();
        if (!ip.contains(":") || !IPV6_CHARACTERS.matcher(ip).matches()) return false;
        try {
            return InetAddress.getByName(ip) instanceof Inet6Address;
        } catch (UnknownHostException invalid) {
            return false;
        }
    }
}
