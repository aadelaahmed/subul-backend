package app.subul.web.ratelimit;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Answers {@code 429 Too Many Requests} (problem+json, with {@code Retry-After}) when one client address
 * signs in too often (audit P2-5). Only {@code POST /api/v1/auth/*} is limited.
 * <p>
 * The address: Render serves the app through Cloudflare, which sets {@code CF-Connecting-IP} to the
 * address that connected to it and overwrites any value the client sent. {@code X-Forwarded-For} is
 * not used: Render only appends to it, so its first entry, the one Spring reads, can be made up by the
 * client. Without the header (local runs, tests) the socket address is used.
 */
final class AuthRateLimitFilter extends OncePerRequestFilter {

    static final String CLIENT_IP_HEADER = "CF-Connecting-IP";
    static final String DETAIL_PREFIX = "Too many sign-in attempts";

    private final TokenBuckets buckets;

    AuthRateLimitFilter(TokenBuckets buckets) {
        this.buckets = buckets;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !request.getRequestURI().startsWith("/api/v1/auth/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long waitSeconds = buckets.take(clientAddress(request));
        if (waitSeconds == 0) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(waitSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // Same shape as every other error (RFC 9457); no request data is echoed back.
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"detail\":\"" + DETAIL_PREFIX + " from this address. Try again in " + waitSeconds
                + " seconds.\"}");
    }

    /** The client's address: Cloudflare's header when it looks like an IP address, else the socket's. */
    static String clientAddress(HttpServletRequest request) {
        String header = request.getHeader(CLIENT_IP_HEADER);
        if (header != null) {
            String value = header.strip();
            if (!value.isEmpty() && value.length() <= 45 && value.chars().allMatch(AuthRateLimitFilter::ipChar)) {
                return value;
            }
        }
        return request.getRemoteAddr();
    }

    private static boolean ipChar(int c) {
        return Character.digit(c, 16) >= 0 || c == '.' || c == ':';
    }
}
