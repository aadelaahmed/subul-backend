package app.subul.web.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthRateLimitFilterTest {

    private final AuthRateLimitFilter filter =
            new AuthRateLimitFilter(new TokenBuckets(2, 2, new TokenBucketsTest.TestClock()));

    private MockHttpServletResponse send(String method, String path, String cfAddress, String socketAddress)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(socketAddress);
        if (cfAddress != null) {
            request.addHeader(AuthRateLimitFilter.CLIENT_IP_HEADER, cfAddress);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        if (chain.getRequest() == null) {
            assertThat(response.getStatus()).isEqualTo(429);  // stopped here
        }
        return response;
    }

    @Test
    void theThirdSignInFromOneAddressIsRefusedWithRetryAfterAndProblemJson() throws Exception {
        assertThat(send("POST", "/api/v1/auth/google", "203.0.113.7", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/auth/google", "203.0.113.7", "10.0.0.2").getStatus()).isEqualTo(200);

        MockHttpServletResponse refused = send("POST", "/api/v1/auth/apple", "203.0.113.7", "10.0.0.3");

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getHeader("Retry-After")).isEqualTo("30");
        assertThat(refused.getContentType()).startsWith("application/problem+json");
        assertThat(refused.getContentAsString())
                .contains("\"status\":429")
                .contains(AuthRateLimitFilter.DETAIL_PREFIX)
                .contains("Try again in 30 seconds");
    }

    @Test
    void theCloudflareAddressDecidesNotTheProxySocket() throws Exception {
        // Two phones behind the same Render proxy socket address are still two clients.
        send("POST", "/api/v1/auth/google", "198.51.100.1", "10.0.0.9");
        send("POST", "/api/v1/auth/google", "198.51.100.1", "10.0.0.9");

        assertThat(send("POST", "/api/v1/auth/google", "198.51.100.2", "10.0.0.9").getStatus()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/auth/google", "198.51.100.1", "10.0.0.9").getStatus()).isEqualTo(429);
    }

    @Test
    void withoutTheHeaderTheSocketAddressIsUsed() throws Exception {
        send("POST", "/api/v1/auth/dev", null, "127.0.0.1");
        send("POST", "/api/v1/auth/dev", null, "127.0.0.1");

        assertThat(send("POST", "/api/v1/auth/dev", null, "127.0.0.1").getStatus()).isEqualTo(429);
        assertThat(send("POST", "/api/v1/auth/dev", null, "127.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void aHeaderThatIsNotAnAddressIsIgnored() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/google");
        request.setRemoteAddr("10.1.1.1");

        request.addHeader(AuthRateLimitFilter.CLIENT_IP_HEADER, "<script>");
        assertThat(AuthRateLimitFilter.clientAddress(request)).isEqualTo("10.1.1.1");

        MockHttpServletRequest ipv6 = new MockHttpServletRequest("POST", "/api/v1/auth/google");
        ipv6.addHeader(AuthRateLimitFilter.CLIENT_IP_HEADER, " 2001:db8::1 ");
        assertThat(AuthRateLimitFilter.clientAddress(ipv6)).isEqualTo("2001:db8::1");
    }

    @Test
    void onlySignInPostsAreCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(send("GET", "/api/v1/babs", "203.0.113.50", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(send("POST", "/api/v1/submissions", "203.0.113.50", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(send("GET", "/api/v1/auth/google", "203.0.113.50", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(send("POST", "/api/v1/auth/google", "203.0.113.50", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void settingsBelowOneAreRefusedAtStartup() {
        assertThatThrownBy(() -> new AuthRateLimitProperties(true, 0, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthRateLimitProperties(true, 20, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new AuthRateLimitProperties(false, 1, 1).enabled()).isFalse();
    }
}
