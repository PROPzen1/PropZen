package com.propzen.search.internal.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The per-IP search limit, with a tiny limit instead of 120 a minute.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "propzen.search.searches-per-ip=3")
class SearchRateLimitIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private StringRedisTemplate redis;

    @Test
    void tooManySearchesFromOneAddressAreRefusedForAWhile() {
        Set<String> keys = redis.keys("search:ratelimit:*");
        if (!keys.isEmpty()) {
            redis.delete(keys);
        }
        for (int i = 0; i < 3; i++) {
            assertThat(search()).hasStatus(200);
        }
        var fourth = search();
        assertThat(fourth).hasStatus(429);
        assertThat(fourth).bodyJson().extractingPath("$.code").isEqualTo("too_many_requests");
        assertThat(fourth).headers().containsHeader("Retry-After");
    }

    private org.springframework.test.web.servlet.assertj.MvcTestResult search() {
        return mvc.post().uri("/api/v1/listings/search").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cityId\": 1, \"purpose\": \"rent\"}").exchange();
    }
}
