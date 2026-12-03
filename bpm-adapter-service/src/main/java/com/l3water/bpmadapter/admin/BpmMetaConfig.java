package com.l3water.bpmadapter.admin;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.l3water.metadata.form.FieldSchemaProvider;
import com.l3water.metadata.form.YamlFieldSchemaProvider;

@Configuration
public class BpmMetaConfig {

    @Bean
    public FieldSchemaProvider fieldSchemaProvider() {
        return new YamlFieldSchemaProvider();
    }
}
