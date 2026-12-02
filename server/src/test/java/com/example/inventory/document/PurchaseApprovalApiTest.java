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
class PurchaseApprovalApiTest extends ApiTestSupport {

    private long supplierId;
    private long warehouseId;
    private long productId;

    @Override
    protected String prefix() {
        return "uat7_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT07%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT07%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat7\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat7\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT07%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT07%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT07%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT07-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT07-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT07-WH', 'UAT07-库', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT07-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT07-P1', 'UAT07-商品甲', '', '', 0, 0)");
        productId = idOf("SELECT id FROM product WHERE code='UAT07-P1'");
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

    private long newDraft(String token, int quantity) {
        Map<String, Object> body = Map.of(
                "type", "PURCHASE", "partyId", supplierId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity, "unitPrice", 5.00)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(token, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private ResponseEntity<Map> approve(String token, long id) {
        return rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(token, Map.of()), Map.class);
    }

    private ResponseEntity<List> balances(String token) {
        return rest.exchange(url("/api/stock/balances?productId=" + productId), HttpMethod.GET,
                with(token, null), List.class);
    }

    private ResponseEntity<List> ledgers(String token, String docNo) {
        return rest.exchange(url("/api/stock/ledgers?docNo=" + docNo), HttpMethod.GET,
                with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> first(ResponseEntity<List> response) {
        return (Map<String, Object>) response.getBody().get(0);
    }

    private int quantity(ResponseEntity<List> response) {
        if (response.getBody() == null || response.getBody().isEmpty()) {
            return 0;
        }
        return ((Number) first(response).get("quantity")).intValue();
    }

    private String docNoOf(String token, long id) {
        ResponseEntity<Map> detail = rest.exchange(url("/api/documents/" + id), HttpMethod.GET,
                with(token, null), Map.class);
        return (String) detail.getBody().get("docNo");
    }

    @Test
    void approveIncreasesStockAndWritesOneInboundLedger() {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 12);
        String docNo = docNoOf(admin, id);
        assertThat(quantity(balances(admin))).isZero();

        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(quantity(balances(admin))).isEqualTo(12);
        ResponseEntity<List> ledger = ledgers(admin, docNo);
        assertThat(ledger.getBody()).hasSize(1);
        Map<String, Object> row = first(ledger);
        assertThat(row.get("changeType")).isEqualTo("IN");
        assertThat(((Number) row.get("quantity")).intValue()).isEqualTo(12);
        assertThat(((Number) row.get("beforeQty")).intValue()).isZero();
        assertThat(((Number) row.get("afterQty")).intValue()).isEqualTo(12);
        assertThat(row.get("docNo")).isEqualTo(docNo);
        assertThat(row.get("approvedBy")).isEqualTo(adminUsername());
    }

    @Test
    void pendingListOnlyShowsDrafts() {
        String admin = adminToken();
        long first = newDraft(operatorToken(), 3);
        long second = newDraft(operatorToken(), 4);
        assertThat(pending(admin).getBody()).hasSize(2);
        approve(admin, first);
        List<?> remaining = pending(admin).getBody();
        assertThat(remaining).hasSize(1);
        assertThat(((Number) ((Map<?, ?>) remaining.get(0)).get("id")).longValue()).isEqualTo(second);
    }

    private ResponseEntity<List> pending(String token) {
        return rest.exchange(url("/api/documents?type=PURCHASE&status=DRAFT"), HttpMethod.GET,
                with(token, null), List.class);
    }

    @Test
    void approvedDocumentCannotBeEditedOrDeleted() {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 5);
        approve(admin, id);
        Map<String, Object> body = Map.of(
                "type", "PURCHASE", "partyId", supplierId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", 9, "unitPrice", 5.00)));
        assertThat(rest.exchange(url("/api/documents/" + id), HttpMethod.PUT,
                with(admin, body), Map.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(rest.exchange(url("/api/documents/" + id), HttpMethod.DELETE,
                with(admin, null), Map.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void secondApproveIsRejectedAndStockNotDoubled() {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 7);
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(quantity(balances(admin))).isEqualTo(7);
        assertThat(ledgers(admin, docNoOf(admin, id)).getBody()).hasSize(1);
    }

    @Test
    void concurrentApproveOnlyOneTakesEffect() throws Exception {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 6);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(() -> approve(admin, id).getStatusCode().value());
            }
            List<Future<Integer>> results = pool.invokeAll(calls);
            List<Integer> codes = List.of(results.get(0).get(), results.get(1).get());
            assertThat(codes).containsExactlyInAnyOrder(200, 409);
            assertThat(quantity(balances(admin))).isEqualTo(6);
            assertThat(ledgers(admin, docNoOf(admin, id)).getBody()).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void operatorCannotApprove() {
        long id = newDraft(operatorToken(), 2);
        assertThat(approve(operatorToken(), id).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(quantity(balances(adminToken()))).isZero();
    }

    @Test
    void failedApprovalRollsBackStockAndLedger() {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 8);
        String docNo = docNoOf(admin, id);
        // 造一条指向不存在商品的脏明细：审核时校验失败，事务整体回滚。
        jdbc.update("INSERT INTO doc_item(doc_id, product_id, quantity, unit_price, subtotal) "
                + "VALUES(?, 999999999, 1, 1.00, 1.00)", id);

        assertThat(approve(admin, id).getStatusCode().isError()).isTrue();
        assertThat(quantity(balances(admin))).isZero();
        assertThat(ledgers(admin, docNo).getBody()).isEmpty();
        assertThat(docNoOf(admin, id)).isEqualTo(docNo);
        ResponseEntity<Map> detail = rest.exchange(url("/api/documents/" + id), HttpMethod.GET,
                with(admin, null), Map.class);
        assertThat(detail.getBody().get("status")).isEqualTo("DRAFT");
    }

    @Test
    void referencedProductCannotBeDeletedAfterApproval() {
        String admin = adminToken();
        long id = newDraft(operatorToken(), 3);
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);
        // 06 建立单据明细、07 建立库存流水后，档案删除前引用检查必须真实生效。
        ResponseEntity<Map> deleted = rest.exchange(url("/api/products/" + productId), HttpMethod.DELETE,
                with(admin, null), Map.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private String adminUsername() {
        return prefix() + "admin";
    }
}
