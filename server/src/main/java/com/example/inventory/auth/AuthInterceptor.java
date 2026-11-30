package com.example.inventory.auth;

import com.example.inventory.common.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtService jwtService;

    public AuthInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        if (path.equals("/api/auth/login") || path.equals("/api/health")) {
            return true;
        }
        String token = JwtService.bearer(request.getHeader(HttpHeaders.AUTHORIZATION));
        Jws<Claims> parsed = jwtService.verify(token);
        String role = parsed.getPayload().get("role", String.class);
        request.setAttribute("username", parsed.getPayload().getSubject());
        request.setAttribute("role", role);
        if (handler instanceof HandlerMethod method && requiresAdmin(method) && !"ADMIN".equals(role)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "仅管理员可执行此操作");
        }
        return true;
    }

    private boolean requiresAdmin(HandlerMethod method) {
        return method.hasMethodAnnotation(AdminOnly.class)
                || method.getBeanType().isAnnotationPresent(AdminOnly.class);
    }
}
