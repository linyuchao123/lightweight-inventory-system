package com.example.inventory.stock;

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

/** F8 验收：库存余额查询。库存一律通过采购 / 销售审核（HTTP API）建立，保持黑盒接缝。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockBalanceApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseOne;
    private long warehouseTwo;
    private long productOne;
    private long productTwo;

    @Override
    protected String prefix() {
        return "uat10_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT10%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT10%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat10\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat10\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT10%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT10%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT10%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT10-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT10-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT10-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT10-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT10-WH1', 'UAT10-仓库一', '', 0)");
        warehouseOne = idOf("SELECT id FROM warehouse WHERE code='UAT10-WH1'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT10-WH2', 'UAT10-仓库二', '', 0)");
        warehouseTwo = idOf("SELECT id FROM warehouse WHERE code='UAT10-WH2'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT10-P1', 'UAT10-商品甲', '', '', 0, 0)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT10-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT10-P2', 'UAT10-商品乙', '', '', 0, 0)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT10-P2'");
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

    private void stockIn(long productId, long warehouseId, int quantity) {
        changeStock("PURCHASE", supplierId, productId, warehouseId, quantity, 1.00);
    }

    private void salesOut(long productId, long warehouseId, int quantity) {
        changeStock("SALES", customerId, productId, warehouseId, quantity, 2.00);
    }

    private void changeStock(String type, long partyId, long productId, long warehouseId,
                             int quantity, double unitPrice) {
        String admin = adminToken();
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity, "unitPrice", unitPrice)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(admin, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        long id = ((Number) created.getBody().get("id")).longValue();
        assertThat(approve(admin, id).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<Map> approve(String token, long id) {
        return rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(token, Map.of()), Map.class);
    }

    private ResponseEntity<List> balances(String token, Long productId, Long warehouseId) {
        String query = "";
        if (productId != null && warehouseId != null) {
            query = "?productId=" + productId + "&warehouseId=" + warehouseId;
        } else if (productId != null) {
            query = "?productId=" + productId;
        } else if (warehouseId != null) {
            query = "?warehouseId=" + warehouseId;
        }
        return rest.exchange(url("/api/stock/balances" + query), HttpMethod.GET,
                with(token, null), List.class);
    }

    private ResponseEntity<List> ledgers(String token, long productId) {
        return rest.exchange(url("/api/stock/ledgers?productId=" + productId), HttpMethod.GET,
                with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    /** 全表查询时只按本测试的商品名前缀过滤，不假设库里没有 UAT 演示数据。 */
    private List<Map<String, Object>> ownRows(ResponseEntity<List> response) {
        return rows(response).stream()
                .filter(row -> String.valueOf(row.get("productName")).startsWith("UAT10"))
                .toList();
    }

    private int quantityOf(ResponseEntity<List> response) {
        List<Map<String, Object>> rows = rows(response);
        assertThat(rows).hasSize(1);
        return ((Number) rows.get(0).get("quantity")).intValue();
    }

    @Test
    void balanceByProductShowsProductWarehouseAndQuantity() {
        stockIn(productOne, warehouseOne, 12);
        ResponseEntity<List> response = balances(adminToken(), productOne, null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map<String, Object>> rows = rows(response);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("productName")).isEqualTo("UAT10-商品甲");
        assertThat(rows.get(0).get("warehouseName")).isEqualTo("UAT10-仓库一");
        assertThat(((Number) rows.get(0).get("quantity")).intValue()).isEqualTo(12);
    }

    @Test
    void balanceSupportsWarehouseAndCombinedFilters() {
        stockIn(productOne, warehouseOne, 5);
        stockIn(productTwo, warehouseOne, 7);
        stockIn(productOne, warehouseTwo, 9);

        assertThat(rows(balances(adminToken(), null, warehouseOne))).hasSize(2);
        List<Map<String, Object>> byBoth = rows(balances(adminToken(), productOne, warehouseTwo));
        assertThat(byBoth).hasSize(1);
        assertThat(((Number) byBoth.get(0).get("quantity")).intValue()).isEqualTo(9);
        assertThat(ownRows(balances(adminToken(), null, null))).hasSize(3);
    }

    @Test
    void purchaseAndSalesApprovalImmediatelyReflectInBalance() {
        stockIn(productOne, warehouseOne, 20);
        assertThat(quantityOf(balances(adminToken(), productOne, warehouseOne))).isEqualTo(20);
        salesOut(productOne, warehouseOne, 6);
        assertThat(quantityOf(balances(adminToken(), productOne, warehouseOne))).isEqualTo(14);
    }

    @Test
    void balanceEqualsAccumulatedLedgerQuantity() {
        stockIn(productOne, warehouseOne, 20);
        salesOut(productOne, warehouseOne, 6);
        stockIn(productOne, warehouseOne, 5);
        int balance = quantityOf(balances(adminToken(), productOne, warehouseOne));
        assertThat(balance).isEqualTo(19);

        List<Map<String, Object>> ledger = rows(ledgers(adminToken(), productOne));
        assertThat(ledger).hasSize(3);
        int accumulated = ledger.stream()
                .mapToInt(row -> {
                    int q = ((Number) row.get("quantity")).intValue();
                    return "IN".equals(row.get("changeType")) ? q : -q;
                })
                .sum();
        assertThat(accumulated).isEqualTo(balance);
    }

    @Test
    void ledgerRecordsBeforeAndAfterForEachChange() {
        stockIn(productOne, warehouseOne, 10);
        salesOut(productOne, warehouseOne, 4);
        List<Map<String, Object>> ledger = rows(ledgers(adminToken(), productOne));
        assertThat(ledger).hasSize(2);
        assertThat(ledger.get(0).get("changeType")).isEqualTo("IN");
        assertThat(((Number) ledger.get(0).get("beforeQty")).intValue()).isZero();
        assertThat(((Number) ledger.get(0).get("afterQty")).intValue()).isEqualTo(10);
        assertThat(ledger.get(1).get("changeType")).isEqualTo("OUT");
        assertThat(((Number) ledger.get(1).get("beforeQty")).intValue()).isEqualTo(10);
        assertThat(((Number) ledger.get(1).get("afterQty")).intValue()).isEqualTo(6);
    }

    @Test
    void operatorAndAdminCanBothQueryBalances() {
        stockIn(productOne, warehouseOne, 8);
        assertThat(rows(balances(operatorToken(), productOne, null))).hasSize(1);
        assertThat(rows(balances(adminToken(), productOne, null))).hasSize(1);
        // 权限边界：操作员仍不能访问管理员专属接口
        ResponseEntity<Map> users = rest.exchange(url("/api/users"), HttpMethod.GET,
                with(operatorToken(), null), Map.class);
        assertThat(users.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unknownOrEmptyProductReturnsEmptyBalance() {
        assertThat(rows(balances(adminToken(), productOne, null))).isEmpty();
        assertThat(rows(balances(adminToken(), 999999999L, null))).isEmpty();
    }
}
