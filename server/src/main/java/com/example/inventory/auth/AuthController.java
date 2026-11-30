package com.example.inventory.auth;

import com.example.inventory.auth.dto.LoginRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;

    public AuthController(AuthService authService, JwtService jwtService) {
        this.authService = authService;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.getUsername(), request.getPassword());
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        return authService.currentUser(
                (String) request.getAttribute("username"),
                (String) request.getAttribute("role"));
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletRequest request) {
        jwtService.revoke(JwtService.bearer(request.getHeader(HttpHeaders.AUTHORIZATION)));
        return Map.of("message", "已退出登录");
    }
}
