package com.devpulse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Starts the WHOLE application (every bean, every property) and checks that it wires
 * together. Catches mistakes like a misspelled property or a missing bean that the
 * focused tests above can't see. Nothing here calls GitHub.
 */
@SpringBootTest
class DevPulseApplicationTests {

    @Test
    void applicationStarts() {
        // Passes if the application context loads without errors.
    }
}
