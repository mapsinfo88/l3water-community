package com.l3water.authportal;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class AuthportalApplication {
  public static void main(String[] args) {
    SpringApplication.run(AuthportalApplication.class, args);
  }
}
