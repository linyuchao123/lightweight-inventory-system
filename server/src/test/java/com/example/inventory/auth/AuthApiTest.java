package com.example.inventory.auth;

import org.junit.jupiter.api.AfterAll;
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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 01 的黑盒验收测试：唯一测试接缝为后端对外 HTTP API。
 * 测试用运行时随机口令覆盖配置文件里的本机演示默认口令，避免依赖固定凭据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthApiTest {

    @Autowired
    private JdbcTemplate jdbc;

    @AfterAll
    void removeTestAccounts() {
        jdbc.update("DELETE FROM sys_user");
    }

    private static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    private static final String OPERATOR_PASSWORD = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void credentials(DynamicPropertyRegistry registry) {
        registry.add("app.bootstrap.admin-password", () -> ADMIN_PASSWORD);
        registry.add("app.bootstrap.operator-password", () -> OPERATOR_PASSWORD);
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
        ResponseEntity<Map> response = login("admin", ADMIN_PASSWORD);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsKey("token");
        assertThat(response.getBody().get("role")).isEqualTo("ADMIN");
    }

    @Test
    void operatorCanLoginAndReceiveToken() {
        ResponseEntity<Map> response = login("operator", OPERATOR_PASSWORD);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsKey("token");
        assertThat(response.getBody().get("role")).isEqualTo("OPERATOR");
    }

    @Test
    void wrongPasswordIsRejectedWithoutToken() {
        ResponseEntity<Map> response = login("admin", "not-the-password-" + UUID.randomUUID());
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
        Map adminBody = login("admin", ADMIN_PASSWORD).getBody();
        Map operatorBody = login("operator", OPERATOR_PASSWORD).getBody();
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
        Map body = login("admin", ADMIN_PASSWORD).getBody();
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
                Map.of("username", "admin"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
