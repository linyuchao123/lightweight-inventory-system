package com.example.inventory.document;

import com.example.inventory.support.ApiTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PurchaseDraftApiTest extends ApiTestSupport {

    private long supplierId;
    private long customerId;
    private long warehouseId;
    private long productOne;
    private long productTwo;

    @Override
    protected String prefix() {
        return "uat6_";
    }

    /**
     * 只清理本测试账号与 UAT06 前缀产生的隔离数据，不碰用户 UAT 演示数据。
     * 交易类测试共用这些表，因此不能用全表 DELETE。
     */
    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT06%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT06%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat6\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat6\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT06%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT06%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT06%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();

        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT06-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT06-供应商'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT06-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT06-客户'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT06-WH', 'UAT06-库', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT06-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT06-P1', 'UAT06-商品甲', '', '', 0, 0)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT06-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT06-P2', 'UAT06-商品乙', '', '', 0, 0)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT06-P2'");
    }

    @AfterAll
    void cleanFixtures() {
        cleanIsolatedData();
    }

    private long idOf(String sql) {
        Long id = jdbc.queryForObject(sql, Long.class);
        assertThat(id).isNotNull();
        return id;
    }

    private Map<String, Object> item(long productId, int quantity, double unitPrice) {
        return Map.of("productId", productId, "quantity", quantity, "unitPrice", unitPrice);
    }

    private Map<String, Object> payload(String type, long partyId, List<Map<String, Object>> items) {
        return Map.of("type", type, "partyId", partyId, "warehouseId", warehouseId, "items", items);
    }

    private Map<String, Object> payload(String type, long partyId, List<Map<String, Object>> items, String requestId) {
        return Map.of("type", type, "partyId", partyId, "warehouseId", warehouseId,
                "items", items, "requestId", requestId);
    }

    private ResponseEntity<Map> create(String token, Map<String, Object> body) {
        return rest.exchange(url("/api/documents"), HttpMethod.POST, with(token, body), Map.class);
    }

    private ResponseEntity<Map> detail(String token, long id) {
        return rest.exchange(url("/api/documents/" + id), HttpMethod.GET, with(token, null), Map.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> itemsOf(ResponseEntity<Map> response) {
        return (List<Map<String, Object>>) response.getBody().get("items");
    }

    /**
     * 管理员的列表是全库数据，可能包含用户 UAT 留下的演示单据。
     * 断言只统计本测试账号（uat6_ 前缀）创建的单据，避免依赖「库里没有别的数据」；
     * 传入 expectedCreator 时用精确匹配，保留「操作员只看自己创建的单据」的权限检查强度。
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> ownDocuments(ResponseEntity<List> response, String expectedCreator) {
        String creator = expectedCreator == null ? null : prefix() + expectedCreator;
        return ((List<Map<String, Object>>) (List<?>) response.getBody()).stream()
                .filter(row -> String.valueOf(row.get("createdBy")).startsWith(prefix()))
                .filter(row -> creator == null || creator.equals(row.get("createdBy")))
                .toList();
    }

    private double amount(Object value) {
        return ((Number) value).doubleValue();
    }

    @Test
    void createsPurchaseDraftWithDocNoComputedSubtotalsAndTotal() {
        String token = adminToken();
        ResponseEntity<Map> created = create(token, payload("PURCHASE", supplierId,
                List.of(item(productOne, 10, 12.50), item(productTwo, 3, 20.00))));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = created.getBody();
        assertThat(body).isNotNull();
        assertThat((String) body.get("docNo")).matches("PO\\d{8}\\d{4}");
        assertThat(body.get("status")).isEqualTo("DRAFT");
        assertThat(amount(body.get("totalAmount"))).isEqualTo(185.00);

        long id = ((Number) body.get("id")).longValue();
        List<Map<String, Object>> items = itemsOf(detail(token, id));
        assertThat(items).hasSize(2);
        assertThat(amount(items.get(0).get("subtotal"))).isEqualTo(125.00);
        assertThat(amount(items.get(1).get("subtotal"))).isEqualTo(60.00);
    }

    @Test
    void concurrentCreationDoesNotDuplicateDocNo() throws Exception {
        String token = adminToken();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Map<String, Object>>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(() -> {
                    ResponseEntity<Map> response = create(token, payload("PURCHASE", supplierId,
                            List.of(item(productOne, 1, 1.00))));
                    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
                    return response.getBody();
                });
            }
            List<Future<Map<String, Object>>> futures = pool.invokeAll(calls);
            String first = (String) futures.get(0).get().get("docNo");
            String second = (String) futures.get(1).get().get("docNo");
            assertThat(first).isNotEqualTo(second);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void duplicateRequestIdDoesNotCreateSecondDocument() {
        String token = adminToken();
        Map<String, Object> body = payload("PURCHASE", supplierId,
                List.of(item(productOne, 5, 2.00)), "UAT06-REQ-1");
        long firstId = ((Number) create(token, body).getBody().get("id")).longValue();
        long secondId = ((Number) create(token, body).getBody().get("id")).longValue();
        assertThat(secondId).isEqualTo(firstId);

        ResponseEntity<List> list = rest.exchange(url("/api/documents?type=PURCHASE"), HttpMethod.GET,
                with(token, null), List.class);
        assertThat(ownDocuments(list, "admin")).hasSize(1);
    }

    @Test
    void draftCanBeEditedWithChangedQuantitiesAndLines() {
        String token = adminToken();
        long id = ((Number) create(token, payload("PURCHASE", supplierId,
                List.of(item(productOne, 10, 12.50), item(productTwo, 3, 20.00))))
                .getBody().get("id")).longValue();

        ResponseEntity<Map> updated = rest.exchange(url("/api/documents/" + id), HttpMethod.PUT,
                with(token, payload("PURCHASE", supplierId, List.of(item(productOne, 4, 15.00)))), Map.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(amount(updated.getBody().get("totalAmount"))).isEqualTo(60.00);
        assertThat(itemsOf(detail(token, id))).hasSize(1);
    }

    @Test
    void draftCanBeDeleted() {
        String token = adminToken();
        long id = ((Number) create(token, payload("PURCHASE", supplierId,
                List.of(item(productOne, 2, 3.00)))).getBody().get("id")).longValue();
        ResponseEntity<Map> deleted = rest.exchange(url("/api/documents/" + id), HttpMethod.DELETE,
                with(token, null), Map.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(detail(token, id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void invalidQuantityOrPriceIsRejected() {
        String token = adminToken();
        assertThat(create(token, payload("PURCHASE", supplierId,
                List.of(item(productOne, 0, 5.00)))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(create(token, payload("PURCHASE", supplierId,
                List.of(item(productOne, 1, -1.00)))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(create(token, payload("PURCHASE", supplierId, List.of())).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void partyTypeMismatchIsRejected() {
        String token = adminToken();
        assertThat(create(token, payload("PURCHASE", customerId,
                List.of(item(productOne, 1, 5.00)))).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void operatorSeesOnlyOwnDrafts() {
        String operator = operatorToken();
        String admin = adminToken();
        create(operator, payload("PURCHASE", supplierId, List.of(item(productOne, 1, 1.00))));
        create(admin, payload("PURCHASE", supplierId, List.of(item(productOne, 2, 2.00))));

        ResponseEntity<List> operatorList = rest.exchange(url("/api/documents?type=PURCHASE"), HttpMethod.GET,
                with(operator, null), List.class);
        // 操作员列表里不能出现管理员创建的单据（精确创建人匹配，检验权限边界）
        assertThat(ownDocuments(operatorList, "operator")).hasSize(1);
        assertThat(ownDocuments(operatorList, "admin")).isEmpty();
        ResponseEntity<List> adminList = rest.exchange(url("/api/documents?type=PURCHASE"), HttpMethod.GET,
                with(admin, null), List.class);
        assertThat(ownDocuments(adminList, null)).hasSize(2);
    }
}
