package com.example.inventory.auth;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 01 的黑盒验收测试：唯一测试接缝为后端对外 HTTP API。
 * 测试自建带前缀的隔离账号，既不依赖启动时预置的演示账号，也不会清除它们。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthApiTest {

    private static final String ADMIN_USERNAME = "authtest_admin";
    private static final String OPERATOR_USERNAME = "authtest_operator";
    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    private static final String OPERATOR_PASSWORD = UUID.randomUUID().toString();

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeAll
    void seedAuthAccounts() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        jdbc.update("DELETE FROM sys_user WHERE username IN (?, ?)", ADMIN_USERNAME, OPERATOR_USERNAME);
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                ADMIN_USERNAME, encoder.encode(ADMIN_PASSWORD), "ADMIN", 1);
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                OPERATOR_USERNAME, encoder.encode(OPERATOR_PASSWORD), "OPERATOR", 1);
    }

    @AfterAll
    void removeTestAccounts() {
        jdbc.update("DELETE FROM sys_user WHERE username IN (?, ?)", ADMIN_USERNAME, OPERATOR_USERNAME);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private ResponseEntity<Map> login(String username, String password) {
        return rest.postForEntity(url("/api/auth/login"),
                Map.of("username", username, "password", password), Map.class);
    }

    private HttpEntity<Void> withToken(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return new HttpEntity<>(headers);
    }

    @Test
    void adminCanLoginAndReceiveToken() {
        ResponseEntity<Map> response = login(ADMIN_USERNAME, ADMIN_PASSWORD);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsKey("token");
        assertThat(response.getBody().get("role")).isEqualTo("ADMIN");
    }

    @Test
    void operatorCanLoginAndReceiveToken() {
        ResponseEntity<Map> response = login(OPERATOR_USERNAME, OPERATOR_PASSWORD);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsKey("token");
        assertThat(response.getBody().get("role")).isEqualTo("OPERATOR");
    }

    @Test
    void wrongPasswordIsRejectedWithoutToken() {
        ResponseEntity<Map> response = login(ADMIN_USERNAME, "not-the-password-" + UUID.randomUUID());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).doesNotContainKey("token");
    }

    @Test
    void protectedEndpointRejectsMissingToken() {
        ResponseEntity<Map> response = rest.getForEntity(url("/api/auth/me"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rolesExposeDifferentMenus() {
        Map adminBody = login(ADMIN_USERNAME, ADMIN_PASSWORD).getBody();
        Map operatorBody = login(OPERATOR_USERNAME, OPERATOR_PASSWORD).getBody();
        assertThat(adminBody).isNotNull();
        assertThat(operatorBody).isNotNull();

        ResponseEntity<Map> adminMe = rest.exchange(url("/api/auth/me"), HttpMethod.GET,
                withToken((String) adminBody.get("token")), Map.class);
        ResponseEntity<Map> operatorMe = rest.exchange(url("/api/auth/me"), HttpMethod.GET,
                withToken((String) operatorBody.get("token")), Map.class);

        assertThat(adminMe.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(operatorMe.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminMe.getBody().get("menus")).isNotEqualTo(operatorMe.getBody().get("menus"));
        assertThat(adminMe.getBody().get("menus").toString())
                .contains("orders", "alerts", "dashboard", "approval");
        assertThat(operatorMe.getBody().get("menus").toString())
                .doesNotContain("dashboard", "approval", "catalog", "users");
    }

    @Test
    void logoutMakesTokenUnusable() {
        Map body = login(ADMIN_USERNAME, ADMIN_PASSWORD).getBody();
        assertThat(body).isNotNull();
        String token = (String) body.get("token");

        ResponseEntity<Map> logout = rest.exchange(url("/api/auth/logout"), HttpMethod.POST,
                withToken(token), Map.class);
        assertThat(logout.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<Map> after = rest.exchange(url("/api/auth/me"), HttpMethod.GET,
                withToken(token), Map.class);
        assertThat(after.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void invalidTokenIsRejected() {
        ResponseEntity<Map> response = rest.exchange(url("/api/auth/me"), HttpMethod.GET,
                withToken("not-a-real-token"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loginRequiresBothFields() {
        ResponseEntity<Map> response = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", ADMIN_USERNAME), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
