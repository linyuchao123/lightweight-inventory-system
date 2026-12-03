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

/**
 * F10 验收：库存预警。库存一律通过采购 / 销售审核建立，保持 HTTP 黑盒接缝；
 * 预警按商品跨仓库汇总后的余额与安全库存比较。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockAlertApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseOne;
    private long warehouseTwo;
    private long productOne;   // 安全库存 15
    private long productTwo;   // 安全库存 3

    @Override
    protected String prefix() {
        return "uat12_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT12%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT12%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat12\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat12\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT12%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT12%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT12%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT12-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT12-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT12-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT12-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT12-WH1', 'UAT12-仓一', '', 0)");
        warehouseOne = idOf("SELECT id FROM warehouse WHERE code='UAT12-WH1'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT12-WH2', 'UAT12-仓二', '', 0)");
        warehouseTwo = idOf("SELECT id FROM warehouse WHERE code='UAT12-WH2'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT12-P1', 'UAT12-饮料', '', '箱', 5.00, 15)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT12-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT12-P2', 'UAT12-零食', '', '袋', 8.00, 3)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT12-P2'");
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

    /** 经 HTTP 建草稿并审核；未审核的草稿不改库存。 */
    private long createDraft(String type, long partyId, long productId, long warehouseId, int quantity) {
        String token = operatorToken();
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity, "unitPrice", 5.00)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(token, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private void approve(long id) {
        ResponseEntity<Map> response = rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(adminToken(), Map.of()), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private void stockIn(long productId, long warehouseId, int quantity) {
        approve(createDraft("PURCHASE", supplierId, productId, warehouseId, quantity));
    }

    private void salesOut(long productId, long warehouseId, int quantity) {
        approve(createDraft("SALES", customerId, productId, warehouseId, quantity));
    }

    private ResponseEntity<List> alerts(String token) {
        return rest.exchange(url("/api/stock/alerts"), HttpMethod.GET, with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    /** 预警是全库视图，只断言本测试商品，避免依赖「库里没有别的预警商品」。 */
    private List<Map<String, Object>> ownAlerts(ResponseEntity<List> response) {
        return rows(response).stream()
                .filter(row -> String.valueOf(row.get("productName")).startsWith("UAT12"))
                .toList();
    }

    private Map<String, Object> alertOf(ResponseEntity<List> response, long productId) {
        return ownAlerts(response).stream()
                .filter(row -> ((Number) row.get("productId")).longValue() == productId)
                .findFirst().orElse(null);
    }

    @Test
    void lowBalanceProductAppearsWithNameQuantityAndSafetyStock() {
        stockIn(productOne, warehouseOne, 10); // 10 < 15
        Map<String, Object> alert = alertOf(alerts(adminToken()), productOne);
        assertThat(alert).isNotNull();
        assertThat(alert.get("productName")).isEqualTo("UAT12-饮料");
        assertThat(((Number) alert.get("quantity")).intValue()).isEqualTo(10);
        assertThat(((Number) alert.get("safetyStock")).intValue()).isEqualTo(15);
    }

    @Test
    void productWithoutAnyBalanceRowAlertsWhenSafetyStockIsPositive() {
        // 从未入库的商品没有 stock_balance 行，余额按 0 计，0 < 15 应预警
        Map<String, Object> alert = alertOf(alerts(adminToken()), productOne);
        assertThat(alert).isNotNull();
        assertThat(((Number) alert.get("quantity")).intValue()).isZero();
        assertThat(((Number) alert.get("safetyStock")).intValue()).isEqualTo(15);
    }

    @Test
    void balanceAboveSafetyStockDoesNotAlert() {
        stockIn(productOne, warehouseOne, 20); // 20 > 15
        assertThat(alertOf(alerts(adminToken()), productOne)).isNull();
    }

    @Test
    void exactlyAtSafetyStockDoesNotAlertButOneBelowDoes() {
        stockIn(productOne, warehouseOne, 15); // 恰好等于：不预警
        assertThat(alertOf(alerts(adminToken()), productOne)).isNull();
        salesOut(productOne, warehouseOne, 1); // 14 < 15：预警
        assertThat(alertOf(alerts(adminToken()), productOne)).isNotNull();
    }

    @Test
    void balanceRecoveredToSafetyStockRemovesAlert() {
        stockIn(productOne, warehouseOne, 10); // 预警
        assertThat(alertOf(alerts(adminToken()), productOne)).isNotNull();
        stockIn(productOne, warehouseOne, 5); // 回升到 15 == 安全库存，移出
        assertThat(alertOf(alerts(adminToken()), productOne)).isNull();
    }

    @Test
    void draftDoesNotAffectAlerts() {
        stockIn(productOne, warehouseOne, 10); // 10 < 15，预警
        assertThat(alertOf(alerts(adminToken()), productOne)).isNotNull();
        // 采购草稿不审核：不虚增余额，预警数量仍为 10
        createDraft("PURCHASE", supplierId, productOne, warehouseOne, 999);
        assertThat(((Number) alertOf(alerts(adminToken()), productOne).get("quantity")).intValue())
                .isEqualTo(10);
        // 销售草稿不审核：不误扣余额，预警数量仍为 10
        createDraft("SALES", customerId, productOne, warehouseOne, 8);
        Map<String, Object> alert = alertOf(alerts(adminToken()), productOne);
        assertThat(alert).isNotNull();
        assertThat(((Number) alert.get("quantity")).intValue()).isEqualTo(10);
    }

    @Test
    void quantityIsSummedAcrossWarehouses() {
        stockIn(productOne, warehouseOne, 8);
        stockIn(productOne, warehouseTwo, 6); // 合计 14 < 15，仍预警
        Map<String, Object> alert = alertOf(alerts(adminToken()), productOne);
        assertThat(alert).isNotNull();
        assertThat(((Number) alert.get("quantity")).intValue()).isEqualTo(14);
        stockIn(productOne, warehouseTwo, 1); // 合计 15，移出
        assertThat(alertOf(alerts(adminToken()), productOne)).isNull();
    }

    @Test
    void bothRolesCanViewAlerts() {
        stockIn(productTwo, warehouseOne, 1); // 1 < 3
        assertThat(alertOf(alerts(adminToken()), productTwo)).isNotNull();
        assertThat(alertOf(alerts(operatorToken()), productTwo)).isNotNull();
    }
}
