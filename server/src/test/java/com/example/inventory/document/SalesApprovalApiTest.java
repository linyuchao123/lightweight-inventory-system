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

/** F7 验收：销售审核与防超卖。库存一律通过采购审核（HTTP API）建立，保持黑盒接缝。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SalesApprovalApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseId;
    private long productOne;

    @Override
    protected String prefix() {
        return "uat9_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT09%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT09%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat9\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat9\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT09%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT09%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT09%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT09-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT09-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT09-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT09-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT09-WH', 'UAT09-库', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT09-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT09-P1', 'UAT09-商品甲', '', '', 0, 0)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT09-P1'");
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

    /** 通过采购单审核建立初始库存，全程走 HTTP API，保持黑盒接缝。 */
    private void stockIn(int quantity) {
        String admin = adminToken();
        Map<String, Object> body = Map.of(
                "type", "PURCHASE", "partyId", supplierId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productOne, "quantity", quantity, "unitPrice", 1.00)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(admin, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        long id = ((Number) created.getBody().get("id")).longValue();
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private long newSalesDraft(int quantity) {
        Map<String, Object> body = Map.of(
                "type", "SALES", "partyId", customerId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productOne, "quantity", quantity, "unitPrice", 2.00)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(operatorToken(), body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private ResponseEntity<Map> approve(String token, long id) {
        return rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(token, Map.of()), Map.class);
    }

    private ResponseEntity<List> balances(String token) {
        return rest.exchange(url("/api/stock/balances?productId=" + productOne), HttpMethod.GET,
                with(token, null), List.class);
    }

    private ResponseEntity<List> ledgers(String token, String docNo) {
        return rest.exchange(url("/api/stock/ledgers?docNo=" + docNo), HttpMethod.GET,
                with(token, null), List.class);
    }

    private ResponseEntity<Map> detail(long id) {
        return rest.exchange(url("/api/documents/" + id), HttpMethod.GET,
                with(adminToken(), null), Map.class);
    }

    private String docNoOf(long id) {
        return (String) detail(id).getBody().get("docNo");
    }

    private String statusOf(long id) {
        return (String) detail(id).getBody().get("status");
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

    @Test
    void sufficientStockApprovalDeductsBalanceAndWritesOutboundLedger() {
        String admin = adminToken();
        stockIn(20);
        long id = newSalesDraft(7);
        String docNo = docNoOf(id);
        assertThat(quantity(balances(admin))).isEqualTo(20);

        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(quantity(balances(admin))).isEqualTo(13);
        ResponseEntity<List> ledger = ledgers(admin, docNo);
        assertThat(ledger.getBody()).hasSize(1);
        Map<String, Object> row = first(ledger);
        assertThat(row.get("changeType")).isEqualTo("OUT");
        assertThat(((Number) row.get("quantity")).intValue()).isEqualTo(7);
        assertThat(((Number) row.get("beforeQty")).intValue()).isEqualTo(20);
        assertThat(((Number) row.get("afterQty")).intValue()).isEqualTo(13);
        assertThat(row.get("docNo")).isEqualTo(docNo);
    }

    @Test
    void insufficientStockRejectsApprovalWithoutChangingAnything() {
        String admin = adminToken();
        stockIn(5);
        long id = newSalesDraft(9);
        String docNo = docNoOf(id);

        ResponseEntity<Map> response = approve(admin, id);
        assertThat(response.getStatusCode().isError()).isTrue();
        assertThat(String.valueOf(response.getBody().get("message"))).contains("库存不足");
        assertThat(quantity(balances(admin))).isEqualTo(5);
        assertThat(ledgers(admin, docNo).getBody()).isEmpty();
        assertThat(statusOf(id)).isEqualTo("DRAFT");
    }

    @Test
    void exactStockSucceedsButOneShortIsRejected() {
        String admin = adminToken();
        stockIn(6);
        long exact = newSalesDraft(6);
        assertThat(approve(admin, exact).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(quantity(balances(admin))).isZero();

        long oneShort = newSalesDraft(1);
        assertThat(approve(admin, oneShort).getStatusCode().isError()).isTrue();
        assertThat(quantity(balances(admin))).isZero();
        assertThat(statusOf(oneShort)).isEqualTo("DRAFT");
    }

    @Test
    void concurrentSalesDraftsNeverOversell() throws Exception {
        String admin = adminToken();
        stockIn(10);
        long first = newSalesDraft(6);
        long second = newSalesDraft(6);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> calls = new ArrayList<>();
            calls.add(() -> approve(admin, first).getStatusCode().value());
            calls.add(() -> approve(admin, second).getStatusCode().value());
            List<Future<Integer>> results = pool.invokeAll(calls);
            int codeOne = results.get(0).get();
            int codeTwo = results.get(1).get();
            assertThat(List.of(codeOne, codeTwo)).containsExactlyInAnyOrder(200, 409);
            assertThat(quantity(balances(admin))).isEqualTo(4).isGreaterThanOrEqualTo(0);

            long succeeded = codeOne == 200 ? first : second;
            long failed = codeOne == 200 ? second : first;
            assertThat(ledgers(admin, docNoOf(succeeded)).getBody()).hasSize(1);
            assertThat(ledgers(admin, docNoOf(failed)).getBody()).isEmpty();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentApproveOfSameDraftOnlyOnce() throws Exception {
        String admin = adminToken();
        stockIn(10);
        long id = newSalesDraft(4);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(() -> approve(admin, id).getStatusCode().value());
            }
            List<Future<Integer>> results = pool.invokeAll(calls);
            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(200, 409);
            assertThat(quantity(balances(admin))).isEqualTo(6);
            assertThat(ledgers(admin, docNoOf(id)).getBody()).hasSize(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void approvedSalesDocumentIsFinal() {
        String admin = adminToken();
        stockIn(10);
        long id = newSalesDraft(2);
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = Map.of(
                "type", "SALES", "partyId", customerId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productOne, "quantity", 5, "unitPrice", 2.00)));
        assertThat(rest.exchange(url("/api/documents/" + id), HttpMethod.PUT,
                with(admin, body), Map.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(rest.exchange(url("/api/documents/" + id), HttpMethod.DELETE,
                with(admin, null), Map.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(quantity(balances(admin))).isEqualTo(8);
    }

    @Test
    void failedApprovalRollsBackBalanceAndLedger() {
        String admin = adminToken();
        stockIn(8);
        long id = newSalesDraft(3);
        String docNo = docNoOf(id);
        // 造一条指向不存在商品的脏明细：审核时校验失败，事务整体回滚。
        jdbc.update("INSERT INTO doc_item(doc_id, product_id, quantity, unit_price, subtotal) "
                + "VALUES(?, 999999999, 1, 1.00, 1.00)", id);

        assertThat(approve(admin, id).getStatusCode().isError()).isTrue();
        assertThat(quantity(balances(admin))).isEqualTo(8);
        assertThat(ledgers(admin, docNo).getBody()).isEmpty();
        assertThat(statusOf(id)).isEqualTo("DRAFT");
    }

    @Test
    void operatorCannotApproveSales() {
        stockIn(10);
        long id = newSalesDraft(2);
        assertThat(approve(operatorToken(), id).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(quantity(balances(adminToken()))).isEqualTo(10);
        assertThat(ledgers(adminToken(), docNoOf(id)).getBody()).isEmpty();
    }
}
