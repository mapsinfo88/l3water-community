package com.l3water.equip;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class EquipApplication {
  public static void main(String[] args) {
    SpringApplication.run(EquipApplication.class, args);
  }
}
