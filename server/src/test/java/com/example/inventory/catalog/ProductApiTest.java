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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductApiTest extends ApiTestSupport {

    @Override
    protected String prefix() {
        return "uatp_";
    }

    @BeforeEach
    void cleanProducts() {
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT03%'");
    }

    @AfterAll
    void cleanAllProducts() {
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT03%'");
    }

    private Map<String, Object> payload(String code, String name) {
        return Map.of("code", code, "name", name, "spec", "500ml/箱",
                "unit", "箱", "referencePrice", 12.50, "safetyStock", 20);
    }

    private ResponseEntity<List> search(String token, String keyword) {
        String encoded = URLEncoder.encode(keyword, StandardCharsets.UTF_8);
        java.net.URI uri = java.net.URI.create(url("/api/products?keyword=" + encoded));
        return rest.exchange(uri, HttpMethod.GET, with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    /** 搜索是全库视图，只断言本测试编码前缀的商品，避免依赖「库里没有别的数据」。 */
    private List<Map<String, Object>> ownRows(ResponseEntity<List> response) {
        assertThat(response.getBody()).isNotNull();
        return rows(response).stream()
                .filter(row -> String.valueOf(row.get("code")).startsWith("UAT03"))
                .toList();
    }

    @Test
    void adminCreatesProductAndSearchesByName() {
        ResponseEntity<Map> created = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(adminToken(), payload("UAT03-A", "昆仑山矿泉水")), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(created.getBody()).containsKey("id");

        ResponseEntity<List> found = search(adminToken(), "矿泉水");
        assertThat(found.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ownRows(found)).hasSize(1);
        Map<String, Object> row = ownRows(found).get(0);
        assertThat(row.get("code")).isEqualTo("UAT03-A");
        assertThat(row.get("name")).isEqualTo("昆仑山矿泉水");
        assertThat(row.get("spec")).isEqualTo("500ml/箱");
        assertThat(row.get("unit")).isEqualTo("箱");
        assertThat(String.valueOf(row.get("referencePrice"))).contains("12.5");
        assertThat(row.get("safetyStock")).isEqualTo(20);
    }

    @Test
    void adminUpdatesProductAndSearchReflectsChange() {
        ResponseEntity<Map> created = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(adminToken(), payload("UAT03-B", "旧名称")), Map.class);
        long id = ((Number) created.getBody().get("id")).longValue();
        Map<String, Object> update = Map.of("name", "新名称", "spec", "1L/箱", "unit", "箱",
                "referencePrice", 18.00, "safetyStock", 30);
        ResponseEntity<Map> updated = rest.exchange(url("/api/products/" + id), HttpMethod.PUT,
                with(adminToken(), update), Map.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<List> found = search(adminToken(), "新名称");
        assertThat(ownRows(found)).hasSize(1);
        Map<String, Object> row = ownRows(found).get(0);
        assertThat(row.get("safetyStock")).isEqualTo(30);
        assertThat(String.valueOf(row.get("referencePrice"))).contains("18");
        assertThat(ownRows(search(adminToken(), "旧名称"))).isEmpty();
    }

    @Test
    void duplicateCodeIsRejected() {
        String token = adminToken();
        assertThat(rest.exchange(url("/api/products"), HttpMethod.POST,
                with(token, payload("UAT03-DUP", "甲")), Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> dup = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(token, payload("UAT03-DUP", "乙")), Map.class);
        assertThat(dup.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void adminDeletesUnreferencedProduct() {
        String token = adminToken();
        ResponseEntity<Map> created = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(token, payload("UAT03-DEL", "待删除")), Map.class);
        long id = ((Number) created.getBody().get("id")).longValue();
        ResponseEntity<Map> deleted = rest.exchange(url("/api/products/" + id), HttpMethod.DELETE,
                with(token, null), Map.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ownRows(search(token, "待删除"))).isEmpty();
    }

    @Test
    void operatorCanReadButCannotMaintain() {
        String admin = adminToken();
        rest.exchange(url("/api/products"), HttpMethod.POST,
                with(admin, payload("UAT03-RO", "只读商品")), Map.class);
        String operator = operatorToken();
        assertThat(search(operator, "只读商品").getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<Map> create = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(operator, payload("UAT03-X", "越权新增")), Map.class);
        assertThat(create.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void productFieldsAreValidated() {
        ResponseEntity<Map> missingCode = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(adminToken(), Map.of("name", "无编码")), Map.class);
        assertThat(missingCode.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
