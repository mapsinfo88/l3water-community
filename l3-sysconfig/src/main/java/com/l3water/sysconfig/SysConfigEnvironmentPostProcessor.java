package com.l3water.sysconfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

public class SysConfigEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String SOURCE_NAME = "l3SysConfig";

    private static final String[][] DB_ENV_CANDIDATES = {
            {"L3_SYS_CONFIG_DB_URL", "L3_SYS_CONFIG_DB_USER", "L3_SYS_CONFIG_DB_PWD"},
            {"L3_SYSTEM_DB_URL", "L3_SYSTEM_DB_USER", "L3_SYSTEM_DB_PWD"},
            {"L3_AUTH_DB_URL", "L3_AUTH_DB_USER", "L3_AUTH_DB_PWD"},
    };

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if ("false".equalsIgnoreCase(environment.getProperty("l3.sysconfig.enabled", "true"))) {
            return;
        }
        Map<String, Object> loaded;
        try {
            loaded = load(environment);
        } catch (Throwable e) {

            System.err.println("[l3-sysconfig] 跳过系统参数注入（保留 yml 默认值）：" + e);
            return;
        }
        if (loaded.isEmpty()) {
            return;
        }
        MutablePropertySources sources = environment.getPropertySources();

        sources.addFirst(new MapPropertySource(SOURCE_NAME, loaded));
        System.err.println("[l3-sysconfig] 已注入 " + loaded.size() + " 项系统参数（覆盖 yml 默认值）");
    }

    private Map<String, Object> load(ConfigurableEnvironment env) throws Exception {
        String url = null;
        String user = null;
        String pwd = null;
        for (String[] cand : DB_ENV_CANDIDATES) {
            String v = System.getenv(cand[0]);
            if (v != null && !v.isBlank()) {
                url = v;
                user = System.getenv(cand[1]);
                pwd = System.getenv(cand[2]);
                break;
            }
        }

        if (url == null || url.isBlank()) {
            url = env.getProperty("spring.datasource.url");
            user = env.getProperty("spring.datasource.username");
            pwd = env.getProperty("spring.datasource.password");
        }
        if (url == null || url.isBlank()) {
            return Map.of();
        }

        Map<String, Object> out = new LinkedHashMap<>();
        DriverManager.setLoginTimeout(3);
        try (Connection conn = DriverManager.getConnection(url, user == null ? "" : user, pwd == null ? "" : pwd);
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "select config_key, config_value, "
                             + "coalesce(nullif(prop_key, ''), config_key) as effective_key from sys_config")) {
            while (rs.next()) {
                String key = rs.getString("effective_key");
                String value = rs.getString("config_value");
                if (key != null && !key.isBlank() && value != null) {
                    out.put(key.trim(), value);
                }
            }
        }
        return out;
    }

    @Override
    public int getOrder() {

        return Ordered.LOWEST_PRECEDENCE;
    }
}
