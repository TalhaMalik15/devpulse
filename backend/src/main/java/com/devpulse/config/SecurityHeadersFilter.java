package com.devpulse.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Adds browser security headers to every response, now that the backend also serves the dashboard.
 *
 * The most important one is the Content-Security-Policy (CSP): it tells the browser to run only
 * scripts, styles and requests from DevPulse's own origin. Even if an attacker managed to get a
 * script tag onto the page, the browser would refuse to run it. The dashboard was built to work
 * under this policy (no inline scripts, no third-party resources), and a test checks it.
 */
@Component
public class SecurityHeadersFilter extends OncePerRequestFilter {

    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",           // only our own bundled JavaScript
            "style-src 'self'",            // only our own stylesheet
            "img-src 'self' data:",
            "connect-src 'self'",          // the page may call only our own API
            "object-src 'none'",           // no plugins
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");     // no other site may embed DevPulse in a frame

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");      // never guess a file's type
        response.setHeader("X-Frame-Options", "DENY");                 // older browsers' frame-ancestors
        response.setHeader("Referrer-Policy", "no-referrer");          // don't leak our URLs to linked sites
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");

        // The page itself must always be rechecked, so a new deploy shows up immediately. Its hashed
        // assets can be cached for a year instead (WebConfig): a new build gives them new names.
        String path = request.getRequestURI();
        if (path.equals("/") || path.equals("/index.html")) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        }

        chain.doFilter(request, response);
    }
}
