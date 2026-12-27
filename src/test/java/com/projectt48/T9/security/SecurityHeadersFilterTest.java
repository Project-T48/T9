package com.projectt48.T9.security;

import com.projectt48.T10.enums.CaptchaProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que T9 dit au navigateur : quels sites il peut appeler, et qui peut l'appeler. */
class SecurityHeadersFilterTest {

    private static final String POLICY = "Content-Security-Policy";
    private static final Map<String, String> PAGE = Map.of("Accept", "text/html,*/*");

    private final Supplier<CaptchaProvider> real = SecurityHeadersFilter.captcha;

    @AfterEach
    void backToT10() {
        SecurityHeadersFilter.captcha = real;
    }

    @Test
    void onlyTheSitesOfVaadinUiAreAllowed() throws Exception {
        SecurityHeadersFilter.captcha = () -> CaptchaProvider.NONE;

        final String policy = answer("GET", false, PAGE).get(POLICY);

        for (String gone : new String[]{"data.project", "script.project", "media.project", "jsdelivr", "challenges"}) {
            assertFalse(policy.contains(gone), gone + " dans " + policy);
        }
        assertTrue(policy.contains("script-src 'self' 'unsafe-inline' 'unsafe-eval'; "), policy);
        assertTrue(policy.contains("https://styles.project-t48.com"), policy);
    }

    @Test
    void theCaptchaInUseCanLoadItsScript() throws Exception {
        SecurityHeadersFilter.captcha = () -> CaptchaProvider.ALTCHA;
        assertTrue(answer("GET", false, PAGE).get(POLICY).contains("'unsafe-eval' https://cdn.jsdelivr.net/npm/; "));
        assertFalse(answer("GET", false, Map.of("Accept", "*/*")).get(POLICY).contains("jsdelivr"), "pour la page seulement");

        SecurityHeadersFilter.captcha = () -> CaptchaProvider.TURNSTILE;
        final String policy = answer("GET", false, PAGE).get(POLICY);
        assertTrue(policy.contains("'unsafe-eval' https://challenges.cloudflare.com; frame-src 'self' https://challenges.cloudflare.com; "), policy);
        assertFalse(policy.contains("jsdelivr"), policy);
    }

    @Test
    void aSilentT10DoesNotStopThePage() throws Exception {
        SecurityHeadersFilter.captcha = () -> {
            throw new IllegalStateException("base muette");
        };
        assertEquals(SecurityHeadersFilter.contentPolicy(CaptchaProvider.NONE), answer("GET", false, PAGE).get(POLICY));
    }

    @Test
    void noOtherSiteMayCallT9() throws Exception {
        for (String method : new String[]{"GET", "OPTIONS"}) {
            final Map<String, String> headers = answer(method, false, Map.of("Origin", "https://data.project-t48.com"));
            assertTrue(headers.keySet().stream().noneMatch(name -> name.startsWith("Access-Control-")), headers.toString());
        }
    }

    @Test
    void httpsIsOnlyRememberedWhenItIsUsed() throws Exception {
        assertNull(answer("GET", false, Map.of()).get("Strict-Transport-Security"));
        assertEquals("max-age=31536000", answer("GET", true, Map.of()).get("Strict-Transport-Security"));
        assertEquals("SAMEORIGIN", answer("GET", false, Map.of()).get("X-Frame-Options"));
    }

    /** Les en-têtes posés sur une réponse ; la demande continue toujours son chemin. */
    private static Map<String, String> answer(String method, boolean secure, Map<String, String> sent) throws Exception {
        final Map<String, String> headers = new TreeMap<>();
        final AtomicBoolean passedOn = new AtomicBoolean();
        new SecurityHeadersFilter().doFilter(
                fake(HttpServletRequest.class, (proxy, called, args) -> switch (called.getName()) {
                    case "getMethod" -> method;
                    case "isSecure" -> secure;
                    case "getHeader" -> sent.get((String) args[0]);
                    default -> throw new UnsupportedOperationException(called.getName());
                }),
                fake(HttpServletResponse.class, (proxy, called, args) -> {
                    if (!called.getName().endsWith("Header")) throw new UnsupportedOperationException(called.getName());
                    headers.put((String) args[0], (String) args[1]);
                    return null;
                }),
                (request, response) -> passedOn.set(true));
        assertTrue(passedOn.get());
        return headers;
    }

    private static <T> T fake(Class<T> type, InvocationHandler answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, answers));
    }
}
