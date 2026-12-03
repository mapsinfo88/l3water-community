package com.l3water.file.attachment;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import com.l3water.security.authz.AuthzRules;

@Service
public class AttachmentAccessService {

    private final AttachmentQueryPort productAttachments;
    private final EventAttachmentPathPort eventAttachments;

    public AttachmentAccessService(AttachmentQueryPort productAttachments,
            EventAttachmentPathPort eventAttachments) {
        this.productAttachments = productAttachments;
        this.eventAttachments = eventAttachments;
    }

    public boolean registered(String path) {
        return productAttachments.findByPath(path).isPresent()
                || eventAttachments.existsByFullPath(path);
    }

    @SuppressWarnings("unchecked")
    public boolean canRead(String path, HttpServletRequest request) {
        return canRead(path, (Map<String, Object>) request.getAttribute("l3.claims"));
    }

    public boolean canRead(String path, Map<String, Object> claims) {
        String unit = unitOf(path);
        if (unit == null || claims == null) {
            return false;
        }
        Object raw = claims.get("perms");
        Set<String> granted = new HashSet<>();
        if (raw instanceof String value && !value.isBlank()) {
            Arrays.stream(value.split(","))
                    .map(AttachmentAccessService::normalize)
                    .filter(permission -> !permission.isEmpty())
                    .forEach(granted::add);
        }
        if (granted.contains("*:*:*")) {
            return true;
        }
        for (String accepted : AuthzRules.topNamesOf(unit)) {
            if (granted.contains(accepted)) {
                return true;
            }
        }
        return false;
    }

    private String unitOf(String path) {
        if (productAttachments.findByPath(path).isPresent()) {
            return "GIS";
        }
        return eventAttachments.existsByFullPath(path) ? "EVENT_REPORT" : null;
    }

    private static String normalize(String permission) {
        return AuthzRules.normalizeName(permission);
    }
}
