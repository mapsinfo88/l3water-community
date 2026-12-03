package com.l3water.kpi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = {"l3.jwt.secret=kpi-test-secret-0123456789abcdef"})
@ActiveProfiles("test")
class KpiApplicationTests {

  @MockBean
  private JdbcTemplate jdbc;

  @Test
  void contextLoads() {
  }
}
