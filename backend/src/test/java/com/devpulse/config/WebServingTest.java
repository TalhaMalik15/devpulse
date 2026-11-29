package com.devpulse.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The backend serving the dashboard: page, assets, caching and security headers.
 *
 * Uses a stand-in page from src/test/resources/static, because the real built dashboard is
 * generated output and isn't committed. Starts the whole app, with an in-memory database and the
 * scheduled sync off, so nothing here touches PostgreSQL or GitHub.
 */
@SpringBootTest(properties = "devpulse.sync.enabled=false")
@AutoConfigureTestDatabase
@AutoConfigureMockMvc
class WebServingTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rootServesTheDashboardPageAndIsNeverCached() throws Exception {
        // "/" is forwarded to index.html by Spring Boot; the headers are set on this response.
        mockMvc.perform(get("/").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")));
    }

    @Test
    void indexPageIsServedWithNoCache() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("devpulse-test-page")))
                .andExpect(header().string("Cache-Control", "no-cache"));
    }

    @Test
    void hashedAssetsAreCachedForAYear() throws Exception {
        mockMvc.perform(get("/assets/test-app.js"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
                .andExpect(header().string("Cache-Control", containsString("immutable")));
    }

    @Test
    void everyResponseCarriesSecurityHeaders() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", SecurityHeadersFilter.CONTENT_SECURITY_POLICY))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test
    void apiResponsesAreNotMarkedNoCacheLikeThePage() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(header().doesNotExist("Cache-Control"));
    }

    @Test
    void unknownPathsAreNotFound() throws Exception {
        mockMvc.perform(get("/does-not-exist"))
                .andExpect(status().isNotFound());
    }
}
