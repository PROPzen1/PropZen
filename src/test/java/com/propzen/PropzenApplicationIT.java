package com.propzen;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Starts the whole application against the local test database and Redis,
 * runs the migrations, and checks the health endpoint reports UP.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PropzenApplicationIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void startsAndReportsHealthy() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status").isEqualTo("UP");
    }
}
