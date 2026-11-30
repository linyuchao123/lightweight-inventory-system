package com.example.inventory.support;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 黑盒 HTTP 测试的共享支撑：每个子类用独立用户名前缀准备管理员/操作员 fixture，
 * 断言与业务数据获取一律经后端 HTTP API；数据库只用于准备与清理隔离数据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "uat-shared-pass";

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected TestRestTemplate rest;

    @LocalServerPort
    protected int port;

    protected abstract String prefix();

    @BeforeAll
    void seedAccounts() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", prefix() + "%");
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                prefix() + "admin", encoder.encode(PASSWORD), "ADMIN", 1);
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                prefix() + "operator", encoder.encode(PASSWORD), "OPERATOR", 1);
    }

    @AfterAll
    void removeAccounts() {
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", prefix() + "%");
    }

    protected String url(String path) {
        return "http://localhost:" + port + path;
    }

    protected String tokenFor(String role) {
        String username = prefix() + ("ADMIN".equals(role) ? "admin" : "operator");
        ResponseEntity<Map> response = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", username, "password", PASSWORD), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("token");
    }

    protected String adminToken() {
        return tokenFor("ADMIN");
    }

    protected String operatorToken() {
        return tokenFor("OPERATOR");
    }

    protected HttpEntity<Object> with(String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
