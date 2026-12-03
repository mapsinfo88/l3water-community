package com.l3water.monitor.config;

import com.l3water.security.authz.JdbcModuleAccessStore;
import com.l3water.security.authz.ModuleAccessStore;
import com.l3water.security.authz.WriteAuthorizer;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AuthzConfig {

    @Bean
    public WriteAuthorizer writeAuthorizer(
            @Qualifier("monitorAuthDataSource") ObjectProvider<DataSource> dataSourceProvider,
            @Value("${authz.cache.ttl-ms:60000}") long authzCacheTtlMs) {
        DataSource sjspipe = dataSourceProvider.getIfAvailable();
        ModuleAccessStore store = sjspipe == null
                ? ModuleAccessStore.unavailable("本服务未装配 sjspipe 数据源 monitorAuthDataSource（缺 L3_MONITOR_AUTH_DB_URL），查不到组授权")
                : new JdbcModuleAccessStore(sjspipe, authzCacheTtlMs <= 0 ? 60000L : authzCacheTtlMs);
        return new WriteAuthorizer(store);
    }
}
