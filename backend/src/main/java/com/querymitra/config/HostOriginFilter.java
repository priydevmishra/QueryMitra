package com.querymitra.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects requests that don't come from QueryMitra's own page.
 *
 * <ul>
 *   <li>Host check: stops DNS rebinding, where an evil domain is pointed at 127.0.0.1.
 *   <li>Origin check: stops another website open in your browser from calling the API.
 * </ul>
 *
 * <p>Allowed origins are this server's own hosts (http:// or https://) plus the exact list in
 * QM_ALLOWED_ORIGINS. That list is empty on your own computer. For a public deployment with the
 * UI on another site (like Vercel), it holds that site's address, and this filter answers the
 * browser's CORS checks for it. There is never a wildcard.
 */
@Component
public class HostOriginFilter extends OncePerRequestFilter {

    static final List<String> LOCAL_HOSTS = List.of("localhost:8080", "127.0.0.1:8080");
    static final String ALLOWED_HEADERS = "Content-Type, Accept, X-QM-Device";

    private final List<String> allowedHosts;
    private final List<String> allowedOrigins;

    public HostOriginFilter(@Value("${querymitra.allowed-hosts}") List<String> allowedHosts,
                            @Value("${querymitra.allowed-origins:}") List<String> allowedOrigins) {
        // An empty setting (QM_ALLOWED_HOSTS= in .env) means the local defaults, not "nothing".
        List<String> hosts = clean(allowedHosts);
        this.allowedHosts = hosts.isEmpty() ? LOCAL_HOSTS : hosts;
        this.allowedOrigins = clean(allowedOrigins).stream().map(o -> o.replaceAll("/+$", "")).toList();
    }

    private static List<String> clean(List<String> values) {
        return values.stream().map(String::strip).filter(v -> !v.isEmpty()).map(v -> v.toLowerCase(Locale.ROOT)).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String host = request.getHeader("Host");
        String origin = request.getHeader("Origin");

        if (host == null || !allowedHosts.contains(host.toLowerCase(Locale.ROOT))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Host not allowed");
            return;
        }
        if (origin == null || isOwnOrigin(origin)) {
            chain.doFilter(request, response);
            return;
        }
        if (!allowedOrigins.contains(origin.toLowerCase(Locale.ROOT))) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Origin not allowed");
            return;
        }

        // An allowed other site (the UI on Vercel): tell the browser it may read our answers.
        response.setHeader("Access-Control-Allow-Origin", origin);
        response.setHeader("Vary", "Origin");
        boolean preflight = "OPTIONS".equalsIgnoreCase(request.getMethod())
                && request.getHeader("Access-Control-Request-Method") != null;
        if (preflight) {
            response.setHeader("Access-Control-Allow-Methods", "GET, POST");
            response.setHeader("Access-Control-Allow-Headers", ALLOWED_HEADERS);
            response.setHeader("Access-Control-Max-Age", "600");
            response.setStatus(HttpServletResponse.SC_NO_CONTENT);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isOwnOrigin(String origin) {
        String o = origin.toLowerCase(Locale.ROOT);
        return allowedHosts.stream().anyMatch(h -> o.equals("http://" + h) || o.equals("https://" + h));
    }
}
