package com.l3water.dispatch.config;

import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@Configuration
@Conditional(AlarmDbUrlPresentCondition.class)
public class AlarmDataSourceConfig {

    @Bean
    public DataSource alarmDataSource() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("com.mysql.cj.jdbc.Driver");
        ds.setUrl(env("L3_ALARM_DB_URL"));
        ds.setUsername(env("L3_ALARM_DB_USER"));
        ds.setPassword(env("L3_ALARM_DB_PWD"));
        return ds;
    }

    @Bean
    public JdbcTemplate alarmJdbcTemplate(DataSource alarmDataSource) {
        return new JdbcTemplate(alarmDataSource);
    }

    private static String env(String key) {
        return System.getenv(key);
    }
}
