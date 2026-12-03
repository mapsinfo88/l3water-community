package com.l3water.monitor.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.security.authz.AuthzGuard;
import com.l3water.security.authz.WriteAuthorizer;
import com.l3water.security.jwt.JwtVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class BearerAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(BearerAuthFilter.class);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final JwtVerifier verifier;

    private final WriteAuthorizer authorizer;

    public BearerAuthFilter(JwtVerifier verifier, WriteAuthorizer authorizer) {
        this.verifier = verifier;
        this.authorizer = authorizer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getServletPath();
        if (path != null && path.startsWith("/actuator")) {
            chain.doFilter(request, response);
            return;
        }

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String token = JwtVerifier.bearerOf(request.getHeader("Authorization"));
        Map<String, Object> claims = verifier.verify(token);
        if (claims == null) {
            writeUnauthorized(response);
            return;
        }
        request.setAttribute("l3.user", claims.get("sub"));
        request.setAttribute("l3.userName", claims.get("name"));
        String denied = denyReason(request, path, claims);
        if (denied != null) {

            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            byte[] body = MAPPER.writeValueAsBytes(CodeEnvelope.failed(denied).toMap());
            response.getOutputStream().write(body);
            response.getOutputStream().flush();
            return;
        }
        chain.doFilter(request, response);
    }

    private String denyReason(HttpServletRequest request, String path, Map<String, Object> claims) {
        String userId = AuthzGuard.userIdOf(claims);
        WriteAuthorizer.Decision decision = authorizer.check(request.getMethod(), path, userId);
        if (decision.allowed()) {
            return null;
        }
        log.warn("写鉴权拒绝：{} {} user={} -> {}", request.getMethod(), path, userId, decision);
        return AuthzGuard.messageOf(decision);
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        byte[] body = MAPPER.writeValueAsBytes(CodeEnvelope.failed("未登录或会话已失效").toMap());
        response.getOutputStream().write(body);
        response.getOutputStream().flush();
    }
}
