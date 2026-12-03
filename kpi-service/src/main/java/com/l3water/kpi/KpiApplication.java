package com.l3water.kpi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class KpiApplication {
  public static void main(String[] args) {
    SpringApplication.run(KpiApplication.class, args);
  }
}
