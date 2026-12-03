package com.l3water.file.attachment;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryEventAttachmentPath {

    @Bean
    public EventAttachmentPathPort eventAttachmentPathPort() {
        return new Impl();
    }

    static class Impl implements EventAttachmentPathPort {
        private final Set<String> paths = ConcurrentHashMap.newKeySet();

        void register(String path) {
            paths.add(path);
        }

        @Override
        public boolean existsByFullPath(String fullPath) {
            return paths.contains(fullPath);
        }
    }
}
