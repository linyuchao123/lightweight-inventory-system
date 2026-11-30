package com.example.inventory.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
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
        request.setAttribute("username", parsed.getPayload().getSubject());
        request.setAttribute("role", parsed.getPayload().get("role", String.class));
        return true;
    }
}
