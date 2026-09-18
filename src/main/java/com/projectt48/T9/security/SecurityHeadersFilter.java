package com.projectt48.T9.security;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Set;

/**
 * En-têtes de sécurité et CORS. Enregistré par {@code web.xml} seulement : l'annotation {@code @WebFilter}
 * qu'il portait aussi l'enregistrait une seconde fois.
 */
public class SecurityHeadersFilter implements Filter {

    /**
     * La politique de contenu.
     *
     * <p>{@code 'unsafe-inline'} et {@code 'unsafe-eval'} restent dans {@code script-src} : Vaadin Flow
     * exécute du JavaScript construit à la volée ({@code executeJs}) et ne fonctionne pas sans. Le
     * script {@code http://code.jquery.com} est retiré — contenu mixte en clair, et rien dans T9 ne le
     * charge — et les objets, la base des URL et l'intégration en cadre sont fermés.
     */
    public static final String CSP_POLICY =
            "default-src 'self' ws: wss: " +
                    "https://data.project-t48.com " +
                    "https://styles.project-t48.com " +
                    "https://script.project-t48.com " +
                    "https://media.project-t48.com; " +
                    "script-src 'self' 'unsafe-inline' 'unsafe-eval' https://script.project-t48.com; " +
                    "img-src 'self' data: https://media.project-t48.com; " +
                    "font-src 'self' data: https://styles.project-t48.com https://cdnjs.cloudflare.com; " +
                    "style-src 'self' 'unsafe-inline' https://styles.project-t48.com https://cdnjs.cloudflare.com; " +
                    "object-src 'none'; base-uri 'self'; frame-ancestors 'self';";

    /**
     * Les seules origines autorisées à appeler T9 depuis un navigateur, T9 lui-même mis à part.
     *
     * <p>Le filtre renvoyait l'en-tête {@code Origin} de n'importe quelle requête, avec
     * {@code Access-Control-Allow-Credentials: true} : n'importe quel site ouvert dans le navigateur
     * d'un développeur connecté pouvait appeler la console avec sa session et lire les réponses.
     */
    static final Set<String> ALLOWED_ORIGINS = Set.of("https://data.project-t48.com");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        if (request instanceof HttpServletRequest httpRequest && response instanceof HttpServletResponse httpResponse) {

            // 1. Activation de la Content Security Policy
            httpResponse.setHeader("Content-Security-Policy", CSP_POLICY);

            // 2. Sécurité des Frames (Modifié à SAMEORIGIN pour éviter de casser Vaadin)
            httpResponse.setHeader("X-Frame-Options", "SAMEORIGIN");
            httpResponse.setHeader("X-Content-Type-Options", "nosniff");
            httpResponse.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
            // HSTS sur HTTPS seulement : envoyé en clair, il serait ignoré, et sur un poste de développement
            // en HTTP il n'a pas de sens
            if (httpRequest.isSecure()) {
                httpResponse.setHeader("Strict-Transport-Security", "max-age=31536000");
            }

            // 3. CORS : seulement pour une origine connue, jamais par simple renvoi de l'en-tête reçu
            final String origin = httpRequest.getHeader("Origin");
            httpResponse.addHeader("Vary", "Origin");
            if (origin != null && ALLOWED_ORIGINS.contains(origin)) {
                httpResponse.setHeader("Access-Control-Allow-Origin", origin);
                httpResponse.setHeader("Access-Control-Allow-Headers", "Origin, X-Requested-With, Content-Type, Accept, Authorization, X-CSRF-Token");
                httpResponse.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS, HEAD, PUT, POST");
                httpResponse.setHeader("Access-Control-Allow-Credentials", "true");

                // 4. Interception Preflight (OPTIONS) d'une origine autorisée
                if (httpRequest.getMethod().equalsIgnoreCase("OPTIONS")) {
                    httpResponse.setStatus(HttpServletResponse.SC_OK);
                    return;
                }
            }
        }

        chain.doFilter(request, response);
    }

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void destroy() {
    }
}
