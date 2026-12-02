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
class PartyApiTest extends ApiTestSupport {

    @Override
    protected String prefix() {
        return "uatq_";
    }

    @BeforeEach
    void cleanParties() {
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT04%'");
    }

    @AfterAll
    void cleanAllParties() {
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT04%'");
    }

    private Map<String, Object> payload(String type, String name) {
        return Map.of("type", type, "name", name, "contact", "张三", "phone", "13800000000");
    }

    private ResponseEntity<List> list(String token, String type) {
        java.net.URI uri = java.net.URI.create(url("/api/parties?type=" + type));
        return rest.exchange(uri, HttpMethod.GET, with(token, null), List.class);
    }

    /** 库里可能有 UAT 演示档案，断言必须按本测试自建的 UAT04 前缀过滤，不能假设全表只有自己的数据。 */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    private Map<String, Object> findByName(ResponseEntity<List> response, String name) {
        return rows(response).stream()
                .filter(row -> name.equals(row.get("name")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("列表中未找到档案: " + name));
    }

    private boolean hasName(ResponseEntity<List> response, String name) {
        return rows(response).stream().anyMatch(row -> name.equals(row.get("name")));
    }

    @Test
    void adminCreatesSupplierAndCustomerAndListsThemByType() {
        String token = adminToken();
        assertThat(rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("SUPPLIER", "UAT04-供应商甲")), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("CUSTOMER", "UAT04-客户甲")), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<List> suppliers = list(token, "SUPPLIER");
        assertThat(suppliers.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> row = findByName(suppliers, "UAT04-供应商甲");
        assertThat(row.get("contact")).isEqualTo("张三");
        assertThat(row.get("phone")).isEqualTo("13800000000");

        ResponseEntity<List> customers = list(token, "CUSTOMER");
        assertThat(findByName(customers, "UAT04-客户甲")).isNotNull();
    }

    @Test
    void adminUpdatesPartyAndListReflectsChange() {
        String token = adminToken();
        ResponseEntity<Map> created = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("SUPPLIER", "UAT04-旧名称")), Map.class);
        long id = ((Number) created.getBody().get("id")).longValue();
        ResponseEntity<Map> updated = rest.exchange(url("/api/parties/" + id), HttpMethod.PUT,
                with(token, Map.of("name", "UAT04-新名称", "contact", "李四", "phone", "13900000000")), Map.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(findByName(list(token, "SUPPLIER"), "UAT04-新名称").get("contact")).isEqualTo("李四");
    }

    @Test
    void adminDeletesUnreferencedParty() {
        String token = adminToken();
        ResponseEntity<Map> created = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("CUSTOMER", "UAT04-待删除")), Map.class);
        long id = ((Number) created.getBody().get("id")).longValue();
        ResponseEntity<Map> deleted = rest.exchange(url("/api/parties/" + id), HttpMethod.DELETE,
                with(token, null), Map.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hasName(list(token, "CUSTOMER"), "UAT04-待删除")).isFalse();
    }

    @Test
    void operatorCanReadButCannotMaintain() {
        String admin = adminToken();
        rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(admin, payload("SUPPLIER", "UAT04-只读")), Map.class);
        String operator = operatorToken();
        assertThat(list(operator, "SUPPLIER").getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> create = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(operator, payload("SUPPLIER", "UAT04-越权")), Map.class);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        ResponseEntity<Map> delete = rest.exchange(url("/api/parties/1"), HttpMethod.DELETE,
                with(operator, null), Map.class);
        assertThat(delete.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void partyFieldsAreValidated() {
        String token = adminToken();
        ResponseEntity<Map> missingName = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, Map.of("type", "SUPPLIER")), Map.class);
        assertThat(missingName.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ResponseEntity<Map> badType = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("UNKNOWN", "UAT04-非法类型")), Map.class);
        assertThat(badType.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void keywordWithoutTypeSearchesAcrossBothTypes() {
        String token = adminToken();
        rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("SUPPLIER", "UAT04-CROSS-A")), Map.class);
        rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(token, payload("CUSTOMER", "UAT04-CROSS-B")), Map.class);
        java.net.URI uri = java.net.URI.create(url("/api/parties?keyword=UAT04-CROSS"));
        ResponseEntity<List> result = rest.exchange(uri, HttpMethod.GET, with(token, null), List.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).hasSize(2);
    }

    @Test
    void invalidTypeIsRejectedOnList() {
        String token = adminToken();
        java.net.URI uri = java.net.URI.create(url("/api/parties?type=UNKNOWN"));
        ResponseEntity<Map> result = rest.exchange(uri, HttpMethod.GET, with(token, null), Map.class);
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
