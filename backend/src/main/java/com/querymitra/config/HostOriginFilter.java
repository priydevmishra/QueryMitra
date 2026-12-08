package com.querymitra.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects requests that don't come from this computer's own browser tab.
 *
 * <ul>
 *   <li>Host check: stops DNS rebinding, where an evil domain is pointed at 127.0.0.1.
 *   <li>Origin check: stops another website open in your browser from calling the API.
 * </ul>
 */
@Component
public class HostOriginFilter extends OncePerRequestFilter {

    private final List<String> allowedHosts;

    public HostOriginFilter(@Value("${querymitra.allowed-hosts}") List<String> allowedHosts) {
        this.allowedHosts = allowedHosts.stream().map(String::toLowerCase).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String host = request.getHeader("Host");
        String origin = request.getHeader("Origin");

        if (host == null || !allowedHosts.contains(host.toLowerCase())) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Host not allowed");
            return;
        }
        if (origin != null && !isAllowedOrigin(origin)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Origin not allowed");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isAllowedOrigin(String origin) {
        String o = origin.toLowerCase();
        return allowedHosts.stream().anyMatch(h -> o.equals("http://" + h));
    }
}
