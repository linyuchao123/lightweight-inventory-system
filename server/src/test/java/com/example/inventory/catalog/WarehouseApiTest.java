package com.example.inventory.catalog;

import com.example.inventory.support.ApiTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WarehouseApiTest extends ApiTestSupport {

    @Override
    protected String prefix() {
        return "uatw_";
    }

    @BeforeEach
    void cleanWarehouses() {
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT05%'");
    }

    @AfterAll
    void cleanAllWarehouses() {
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT05%'");
    }

    private ResponseEntity<List> list(String token, String query) {
        java.net.URI uri = java.net.URI.create(url("/api/warehouses" + query));
        return rest.exchange(uri, HttpMethod.GET, with(token, null), List.class);
    }

    private Map<String, Object> payload(String code, String name) {
        return Map.of("code", code, "name", name, "location", "一号库区");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> row(ResponseEntity<List> response, int index) {
        return (Map<String, Object>) response.getBody().get(index);
    }

    @Test
    @SuppressWarnings("unchecked")
    void mainWarehouseIsPresetAndMarkedAsDefault() {
        ResponseEntity<List> response = list(adminToken(), "");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotEmpty();
        boolean hasDefault = false;
        for (Object item : response.getBody()) {
            Map<String, Object> warehouse = (Map<String, Object>) item;
            if ("MAIN".equals(warehouse.get("code"))
                    && ((Number) warehouse.get("isDefault")).intValue() == 1) {
                hasDefault = true;
                break;
            }
        }
        assertThat(hasDefault).isTrue();
    }

    @Test
    void adminCreatesWarehouseAndListsIt() {
        String token = adminToken();
        ResponseEntity<Map> created = rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(token, payload("UAT05-WH1", "UAT05-二号库")), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(created.getBody().get("code")).isEqualTo("UAT05-WH1");
        assertThat(created.getBody().get("name")).isEqualTo("UAT05-二号库");
        assertThat(created.getBody().get("location")).isEqualTo("一号库区");
        assertThat(((Number) created.getBody().get("isDefault")).intValue()).isZero();

        ResponseEntity<List> response = list(token, "?keyword=UAT05-二号库");
        assertThat(response.getBody()).hasSize(1);
        assertThat(row(response, 0).get("name")).isEqualTo("UAT05-二号库");
    }

    @Test
    void duplicateWarehouseCodeIsRejected() {
        String token = adminToken();
        rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(token, payload("UAT05-DUP", "UAT05-甲库")), Map.class);
        ResponseEntity<Map> duplicated = rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(token, payload("UAT05-DUP", "UAT05-乙库")), Map.class);
        assertThat(duplicated.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void operatorCanReadButCannotCreate() {
        String operator = operatorToken();
        assertThat(list(operator, "").getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> create = rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(operator, payload("UAT05-FORBIDDEN", "UAT05-越权库")), Map.class);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void warehouseFieldsAreValidated() {
        String token = adminToken();
        ResponseEntity<Map> missingCode = rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(token, Map.of("name", "UAT05-缺编码")), Map.class);
        assertThat(missingCode.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ResponseEntity<Map> missingName = rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(token, Map.of("code", "UAT05-NONAME")), Map.class);
        assertThat(missingName.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
