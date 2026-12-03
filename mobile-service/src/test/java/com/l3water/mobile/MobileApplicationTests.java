package com.l3water.mobile;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"l3.jwt.secret=integration-test-secret-0123456789abcdef"})
class MobileApplicationTests {

    @Test
    void contextLoads() {

    }
}
