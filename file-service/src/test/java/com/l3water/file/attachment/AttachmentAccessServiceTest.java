package com.l3water.file.attachment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AttachmentAccessServiceTest {

    private final AttachmentQueryPort product = mock(AttachmentQueryPort.class);
    private final EventAttachmentPathPort event = mock(EventAttachmentPathPort.class);
    private final AttachmentAccessService access = new AttachmentAccessService(product, event);

    @Test
    void productAttachmentRequiresGisPermission() {
        when(product.findByPath("/fileUpload/a.png")).thenReturn(Optional.of(Map.of("id", 1)));
        assertThat(access.canRead("/fileUpload/a.png", claims("GIS分析"))).isTrue();
        assertThat(access.canRead("/fileUpload/a.png", claims("调度管理"))).isFalse();
    }

    @Test
    void eventAttachmentAcceptsDispatchOrBusinessPermission() {
        when(event.existsByFullPath("/fileUpload/2026/11/25/R1/a.jpg")).thenReturn(true);
        assertThat(access.canRead("/fileUpload/2026/11/25/R1/a.jpg", claims("调度管理"))).isTrue();
        assertThat(access.canRead("/fileUpload/2026/11/25/R1/a.jpg", claims("业务办理"))).isTrue();
        assertThat(access.canRead("/fileUpload/2026/11/25/R1/a.jpg", claims("GIS分析"))).isFalse();
    }

    @Test
    void unregisteredPathIsDeniedEvenForAdministrator() {
        assertThat(access.canRead("/fileUpload/unknown.txt", claims("*:*:*"))).isFalse();
    }

    @Test
    void administratorCanReadRegisteredPath() {
        when(product.findByPath("/fileUpload/a.png")).thenReturn(Optional.of(Map.of("id", 1)));
        assertThat(access.canRead("/fileUpload/a.png", claims("*:*:*"))).isTrue();
    }

    private static Map<String, Object> claims(String permissions) {
        return Map.of("sub", "tester", "perms", permissions);
    }
}
