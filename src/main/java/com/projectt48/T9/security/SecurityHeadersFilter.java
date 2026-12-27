package com.projectt48.T9.security;

import com.projectt48.T10.api.Captcha;
import com.projectt48.T10.enums.CaptchaProvider;
import com.projectt48.T10.records.AppConfig;
import com.projectt48.T9.context.AccountBootstrap;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.function.Supplier;

/**
 * En-têtes de sécurité. Enregistré par {@code web.xml} seulement : l'annotation {@code @WebFilter} qu'il
 * portait aussi l'enregistrait une seconde fois.
 *
 * <p>Aucun autre site ne peut appeler T9 depuis un navigateur : sans en-tête CORS, celui-ci refuse.
 */
public class SecurityHeadersFilter implements Filter {

    /** Le captcha de T10 devant les pages de T9. Remplacé par les tests. */
    static Supplier<CaptchaProvider> captcha = () -> Captcha.resolveConfig(AccountBootstrap.realmId())
            .map(AppConfig::getCaptchaProvider).orElse(CaptchaProvider.NONE);

    /**
     * La politique de contenu : seuls vaadinUi, pour son thème et ses icônes, et le captcha choisi chargent
     * quelque chose d'un autre site.
     *
     * <p>{@code 'unsafe-inline'} et {@code 'unsafe-eval'} restent dans {@code script-src} : Vaadin Flow
     * exécute du JavaScript construit à la volée ({@code executeJs}) et ne fonctionne pas sans.
     *
     * <p>T10 met le captcha devant la page de connexion. Son script bloqué, plus personne n'entrait dans T9, pas
     * même l'administrateur qui venait de l'activer.
     */
    static String contentPolicy(CaptchaProvider captcha) {
        final String scripts = switch (captcha) {
            case NONE -> "";
            case TURNSTILE -> " https://challenges.cloudflare.com";
            case ALTCHA -> " https://cdn.jsdelivr.net/npm/";
        };
        final String others = switch (captcha) {
            case NONE -> "";
            case TURNSTILE -> "frame-src 'self' https://challenges.cloudflare.com; ";
            case ALTCHA -> "worker-src 'self' blob:; ";
        };
        return "default-src 'self' ws: wss: https://styles.project-t48.com; "
                + "script-src 'self' 'unsafe-inline' 'unsafe-eval'" + scripts + "; "
                + others
                + "img-src 'self' data:; "
                + "font-src 'self' data: https://styles.project-t48.com https://cdnjs.cloudflare.com; "
                + "style-src 'self' 'unsafe-inline' https://styles.project-t48.com https://cdnjs.cloudflare.com; "
                + "object-src 'none'; base-uri 'self'; frame-ancestors 'self';";
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (request instanceof HttpServletRequest httpRequest && response instanceof HttpServletResponse httpResponse) {
            httpResponse.setHeader("Content-Security-Policy", contentPolicy(isPage(httpRequest) ? captchaInUse() : CaptchaProvider.NONE));
            // SAMEORIGIN et non DENY, pour ne pas casser Vaadin
            httpResponse.setHeader("X-Frame-Options", "SAMEORIGIN");
            httpResponse.setHeader("X-Content-Type-Options", "nosniff");
            httpResponse.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
            // HSTS sur HTTPS seulement : envoyé en clair, il serait ignoré, et sur un poste de développement
            // en HTTP il n'a pas de sens
            if (httpRequest.isSecure()) {
                httpResponse.setHeader("Strict-Transport-Security", "max-age=31536000");
            }
        }

        chain.doFilter(request, response);
    }

    /** Seule la politique de la page compte pour le navigateur : T10 lit sa base à chaque question. */
    private static boolean isPage(HttpServletRequest request) {
        final String accept = request.getHeader("Accept");
        return "GET".equals(request.getMethod()) && accept != null && accept.contains("text/html");
    }

    private static CaptchaProvider captchaInUse() {
        try {
            return captcha.get();
        } catch (RuntimeException unavailable) {
            // T10 ne répond pas : la page s'affiche quand même, avec la politique la plus stricte
            return CaptchaProvider.NONE;
        }
    }
}
