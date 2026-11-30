package com.example.inventory.user;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 02 的黑盒验收测试：断言与业务数据获取全部经后端 HTTP API。
 * 仅用 JdbcTemplate 准备/清理带 uatx 前缀的隔离 fixture，不查询业务表作为断言依据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class UserApiTest {

    private static final String ADMIN_NAME = "uatx_admin";
    private static final String OPERATOR_NAME = "uatx_operator";
    private static final String NEW_NAME = "uatx_new";
    private static final String PASSWORD = "uatx-pass";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestRestTemplate rest;

    @LocalServerPort
    private int port;

    @BeforeAll
    void seedAccounts() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        jdbc.update("DELETE FROM sys_user WHERE username LIKE 'uatx%'");
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                ADMIN_NAME, encoder.encode(PASSWORD), "ADMIN", 1);
        jdbc.update("INSERT INTO sys_user(username, password_hash, role, enabled) VALUES (?, ?, ?, ?)",
                OPERATOR_NAME, encoder.encode(PASSWORD), "OPERATOR", 1);
    }

    @BeforeEach
    void removeCreatedAccounts() {
        jdbc.update("DELETE FROM sys_user WHERE username LIKE 'uatx_new%'");
    }

    @AfterAll
    void cleanup() {
        jdbc.update("DELETE FROM sys_user WHERE username LIKE 'uatx%'");
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private String adminToken() {
        ResponseEntity<Map> response = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", ADMIN_NAME, "password", PASSWORD), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("token");
    }

    private HttpEntity<Object> with(String token, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private long createOperator(String token, String username) {
        ResponseEntity<Map> created = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(token, Map.of("username", username, "password", PASSWORD, "role", "OPERATOR")), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    @Test
    void adminCanListAccountsWithRoleAndStatus() {
        ResponseEntity<List> response = rest.exchange(url("/api/users"), HttpMethod.GET,
                with(adminToken(), null), List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotEmpty();
        String first = response.getBody().get(0).toString();
        assertThat(first).contains("username", "role", "enabled");
        assertThat(first).doesNotContain("password_hash", "passwordHash");
    }

    @Test
    void adminCreatesAccountAndItCanLoginWithMatchingRole() {
        createOperator(adminToken(), NEW_NAME);
        ResponseEntity<Map> login = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", NEW_NAME, "password", PASSWORD), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(login.getBody().get("role")).isEqualTo("OPERATOR");
        assertThat(login.getBody().get("menus").toString()).doesNotContain("dashboard");
    }

    @Test
    void disabledAccountCannotLoginWithClearMessage() {
        String token = adminToken();
        long id = createOperator(token, NEW_NAME);
        ResponseEntity<Map> patched = rest.exchange(url("/api/users/" + id + "/enabled"), HttpMethod.PATCH,
                with(token, Map.of("enabled", false)), Map.class);
        assertThat(patched.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<Map> login = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", NEW_NAME, "password", PASSWORD), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(login.getBody().get("message").toString()).contains("停用");
    }

    @Test
    void enablingAccountIsNotOffered() {
        String token = adminToken();
        long id = createOperator(token, NEW_NAME);
        ResponseEntity<Map> enable = rest.exchange(url("/api/users/" + id + "/enabled"), HttpMethod.PATCH,
                with(token, Map.of("enabled", true)), Map.class);
        assertThat(enable.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void operatorIsForbiddenFromUserManagement() {
        ResponseEntity<Map> operatorLogin = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", OPERATOR_NAME, "password", PASSWORD), Map.class);
        String token = (String) operatorLogin.getBody().get("token");

        ResponseEntity<String> list = rest.exchange(url("/api/users"), HttpMethod.GET,
                with(token, null), String.class);
        assertThat(list.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Map> create = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(token, Map.of("username", "uatx_blocked", "password", PASSWORD, "role", "OPERATOR")), Map.class);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Map> patch = rest.exchange(url("/api/users/1/enabled"), HttpMethod.PATCH,
                with(token, Map.of("enabled", false)), Map.class);
        assertThat(patch.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void duplicateUsernameIsRejected() {
        String token = adminToken();
        createOperator(token, NEW_NAME);
        ResponseEntity<Map> duplicate = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(token, Map.of("username", NEW_NAME, "password", PASSWORD, "role", "OPERATOR")), Map.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void createUserValidatesInput() {
        String token = adminToken();
        ResponseEntity<Map> missingPassword = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(token, Map.of("username", "uatx_bad1", "role", "OPERATOR")), Map.class);
        assertThat(missingPassword.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<Map> badRole = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(token, Map.of("username", "uatx_bad2", "password", PASSWORD, "role", "GUEST")), Map.class);
        assertThat(badRole.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownUserIdIsRejected() {
        ResponseEntity<Map> response = rest.exchange(url("/api/users/999999/enabled"), HttpMethod.PATCH,
                with(adminToken(), Map.of("enabled", false)), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
