package com.devpulse.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the HTTP layer end to end: request in, status code and JSON out.
 * MockMvc simulates requests without opening a real network port.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RepositoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthReturnsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void listReturnsJsonArraySortedByStars() throws Exception {
        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("react"))
                .andExpect(jsonPath("$[0].lastUpdatedAt").value("2026-10-16T09:12:00Z"));
    }

    @Test
    void getOneReturnsRepo() throws Exception {
        mockMvc.perform(get("/api/repositories/spring-projects/spring-boot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stars").value(76000));
    }

    @Test
    void getOneReturns404ForUnknownRepo() throws Exception {
        mockMvc.perform(get("/api/repositories/nobody/nothing"))
                .andExpect(status().isNotFound());
    }
}
