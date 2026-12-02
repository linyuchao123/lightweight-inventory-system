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

/** F6 验收：销售出库单草稿。功能由 06 的统一单据模型承载，这里补齐黑盒验收证据。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SalesDraftApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseId;
    private long productOne;
    private long productTwo;

    @Override
    protected String prefix() {
        return "uat8_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT08%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT08%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat8\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat8\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT08%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT08%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT08%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT08-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT08-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT08-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT08-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT08-WH', 'UAT08-库', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT08-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT08-P1', 'UAT08-商品甲', '', '', 0, 0)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT08-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT08-P2', 'UAT08-商品乙', '', '', 0, 0)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT08-P2'");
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

    private long createdId(ResponseEntity<Map> response) {
        return ((Number) response.getBody().get("id")).longValue();
    }

    private Map<String, Object> item(long productId, int quantity, double unitPrice) {
        return Map.of("productId", productId, "quantity", quantity, "unitPrice", unitPrice);
    }

    private Map<String, Object> payload(long partyId, List<Map<String, Object>> items) {
        return Map.of("type", "SALES", "partyId", partyId, "warehouseId", warehouseId, "items", items);
    }

    private ResponseEntity<Map> create(String token, Map<String, Object> body) {
        return rest.exchange(url("/api/documents"), HttpMethod.POST, with(token, body), Map.class);
    }

    private ResponseEntity<Map> detail(String token, long id) {
        return rest.exchange(url("/api/documents/" + id), HttpMethod.GET, with(token, null), Map.class);
    }

    private ResponseEntity<List> balances(String token, long productId) {
        return rest.exchange(url("/api/stock/balances?productId=" + productId), HttpMethod.GET,
                with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> itemsOf(ResponseEntity<Map> response) {
        return (List<Map<String, Object>>) response.getBody().get("items");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> ownRows(ResponseEntity<List> response) {
        return ((List<Map<String, Object>>) (List<?>) response.getBody()).stream()
                .filter(row -> String.valueOf(row.get("createdBy")).startsWith(prefix()))
                .toList();
    }

    private double amount(Object value) {
        return ((Number) value).doubleValue();
    }

    @Test
    void createsSalesDraftWithSoDocNoAndComputedAmount() {
        String token = operatorToken();
        ResponseEntity<Map> created = create(token, payload(customerId,
                List.of(item(productOne, 10, 18.50), item(productTwo, 3, 25.00))));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = created.getBody();
        assertThat((String) body.get("docNo")).matches("SO\\d{8}\\d{4}");
        assertThat(body.get("type")).isEqualTo("SALES");
        assertThat(body.get("status")).isEqualTo("DRAFT");
        // 单据金额按销售单价计算：10×18.50 + 3×25.00 = 260.00，不引入成本价 / 参考价。
        assertThat(amount(body.get("totalAmount"))).isEqualTo(260.00);

        List<Map<String, Object>> items = itemsOf(detail(adminToken(), createdId(created)));
        assertThat(items).hasSize(2);
        assertThat(amount(items.get(0).get("subtotal"))).isEqualTo(185.00);
        assertThat(amount(items.get(1).get("subtotal"))).isEqualTo(75.00);
        assertThat(amount(items.get(0).get("unitPrice"))).isEqualTo(18.50);
    }

    @Test
    void concurrentSalesDraftsDoNotDuplicateDocNo() throws Exception {
        String token = operatorToken();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<String>> calls = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                calls.add(() -> {
                    ResponseEntity<Map> response = create(token, payload(customerId,
                            List.of(item(productOne, 1, 1.00))));
                    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
                    return (String) response.getBody().get("docNo");
                });
            }
            List<Future<String>> futures = pool.invokeAll(calls);
            String first = futures.get(0).get();
            String second = futures.get(1).get();
            assertThat(first).matches("SO\\d{8}\\d{4}");
            assertThat(second).matches("SO\\d{8}\\d{4}");
            assertThat(first).isNotEqualTo(second);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void savingDraftDoesNotChangeStockBalance() {
        String admin = adminToken();
        assertThat(balances(admin, productOne).getBody()).isEmpty();
        ResponseEntity<Map> created = create(operatorToken(), payload(customerId,
                List.of(item(productOne, 80, 9.00))));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balances(admin, productOne).getBody()).isEmpty();
    }

    @Test
    void insufficientStockCanStillBeSavedAsDraft() {
        // 当前余额为 0，仍可保存 80 箱草稿；库存是否足够留到审核阶段判断。
        assertThat(balances(adminToken(), productOne).getBody()).isEmpty();
        ResponseEntity<Map> created = create(operatorToken(), payload(customerId,
                List.of(item(productOne, 80, 9.00))));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(amount(itemsOf(detail(adminToken(), createdId(created))).get(0).get("quantity")))
                .isEqualTo(80.0);
    }

    @Test
    void draftCanBeEditedFrom80To60AndDeletedThenRecreated() {
        String token = operatorToken();
        long id = createdId(create(token, payload(customerId, List.of(item(productOne, 80, 9.00)))));

        ResponseEntity<Map> updated = rest.exchange(url("/api/documents/" + id), HttpMethod.PUT,
                with(token, payload(customerId, List.of(item(productOne, 60, 9.00)))), Map.class);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(amount(updated.getBody().get("totalAmount"))).isEqualTo(540.00);
        assertThat(amount(itemsOf(detail(adminToken(), id)).get(0).get("quantity"))).isEqualTo(60.0);

        assertThat(rest.exchange(url("/api/documents/" + id), HttpMethod.DELETE,
                with(token, null), Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(detail(adminToken(), id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<Map> recreated = create(token, payload(customerId,
                List.of(item(productOne, 60, 9.00))));
        assertThat(recreated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(recreated.getBody().get("status")).isEqualTo("DRAFT");
    }

    @Test
    void invalidQuantityOrPriceIsRejected() {
        String token = operatorToken();
        assertThat(create(token, payload(customerId, List.of(item(productOne, 0, 9.00))))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(create(token, payload(customerId, List.of(item(productOne, 1, -1.00))))
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void salesDraftRejectsSupplierAsParty() {
        assertThat(create(operatorToken(), payload(supplierId,
                List.of(item(productOne, 1, 1.00)))).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void operatorSeesOnlyOwnSalesDrafts() {
        String operator = operatorToken();
        String admin = adminToken();
        create(operator, payload(customerId, List.of(item(productOne, 1, 1.00))));
        create(admin, payload(customerId, List.of(item(productOne, 2, 2.00))));

        ResponseEntity<List> operatorList = rest.exchange(url("/api/documents?type=SALES"), HttpMethod.GET,
                with(operator, null), List.class);
        assertThat(ownRows(operatorList)).hasSize(1);
        ResponseEntity<List> adminList = rest.exchange(url("/api/documents?type=SALES"), HttpMethod.GET,
                with(admin, null), List.class);
        assertThat(ownRows(adminList)).hasSize(2);
    }
}
