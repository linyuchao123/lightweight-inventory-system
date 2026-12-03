package com.example.inventory.demo;

import com.example.inventory.support.ApiTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 15 验收：演示数据与需求说明第八章的完整使用故事。
 * 唯一测试接缝为后端 HTTP API 黑盒；数据库只用于准备 / 清理本测试前缀的隔离 fixture。
 * 其中 20 箱是「启用前的期初库存余额」，不是系统内的库存变动，故没有对应库存流水。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BusinessStoryApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseId;
    private long productId;

    @Override
    protected String prefix() {
        return "uat15_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT15%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT15%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat15\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat15\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT15%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT15%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT15%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT15-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT15-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT15-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT15-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT15-WH', 'UAT15-主仓', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT15-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT15-P1', 'UAT15-饮料', '', '箱', 30.00, 15)");
        productId = idOf("SELECT id FROM product WHERE code='UAT15-P1'");
        // 期初库存余额 20 箱：系统启用前的初始状态，不是一次库存变动。
        jdbc.update("INSERT INTO stock_balance(product_id, warehouse_id, quantity) VALUES(?, ?, 20)",
                productId, warehouseId);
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

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    private ResponseEntity<List> getList(String path, String token) {
        return rest.exchange(url(path), HttpMethod.GET, with(token, null), List.class);
    }

    private Map<String, Object> dashboard(String token) {
        ResponseEntity<Map> response = rest.exchange(url("/api/dashboard"), HttpMethod.GET,
                with(token, null), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private long createDraft(String type, long partyId, int quantity, double unitPrice) {
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity,
                        "unitPrice", unitPrice)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(operatorToken(), body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private ResponseEntity<Map> approveRaw(long id) {
        return rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(adminToken(), Map.of()), Map.class);
    }

    private int balanceOf() {
        ResponseEntity<List> response = getList("/api/stock/balances?productId=" + productId, adminToken());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return rows(response).stream()
                .mapToInt(row -> ((Number) row.get("quantity")).intValue()).sum();
    }

    private List<Map<String, Object>> ledgersOf() {
        ResponseEntity<List> response = getList("/api/stock/ledgers?productId=" + productId, adminToken());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return rows(response);
    }

    private List<Map<String, Object>> alerts(String token) {
        ResponseEntity<List> response = getList("/api/stock/alerts", token);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return rows(response);
    }

    private BigDecimal amount(Map<String, Object> body, String key) {
        return BigDecimal.valueOf(((Number) body.get(key)).doubleValue())
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal delta(BigDecimal before, BigDecimal after) {
        return after.subtract(before).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal totalOf(ResponseEntity<List> response, long docId) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return rows(response).stream()
                .filter(row -> ((Number) row.get("id")).longValue() == docId)
                .map(row -> BigDecimal.valueOf(((Number) row.get("totalAmount")).doubleValue())
                        .setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void demoDataIncludesBeverageWithSafetyStockAndPartiesAndWarehouse() {
        String admin = adminToken();
        ResponseEntity<List> products = getList("/api/products", admin);
        assertThat(products.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> beverage = rows(products).stream()
                .filter(row -> "DEMO-P01".equals(row.get("code"))).findFirst().orElse(null);
        assertThat(beverage).as("演示商品 DEMO-P01").isNotNull();
        assertThat(((Number) beverage.get("safetyStock")).intValue()).isEqualTo(15);
        assertThat(((Number) beverage.get("referencePrice")).doubleValue()).isEqualTo(30.00);

        ResponseEntity<List> parties = getList("/api/parties", admin);
        assertThat(rows(parties).stream().map(row -> String.valueOf(row.get("name"))).toList())
                .contains("XX 商贸", "散客");

        ResponseEntity<List> warehouses = getList("/api/warehouses", admin);
        assertThat(rows(warehouses).stream().map(row -> String.valueOf(row.get("code"))).toList())
                .contains("MAIN");

        // 期初库存余额行存在，供人工 UAT 从 20 箱起步走完整故事
        long id = ((Number) beverage.get("id")).longValue();
        ResponseEntity<List> balances = getList("/api/stock/balances?productId=" + id, admin);
        assertThat(rows(balances)).isNotEmpty();
    }

    @Test
    void completeBusinessStoryFromPurchaseToDashboard() {
        String admin = adminToken();
        // 看板是全库汇总视图，先取基线，之后一律用「动作前后差值」核对
        Map<String, Object> baseline = dashboard(admin);
        BigDecimal baseInbound = amount(baseline, "todayInboundAmount");
        BigDecimal baseOutbound = amount(baseline, "todayOutboundAmount");
        BigDecimal baseStockTotal = amount(baseline, "stockTotalAmount");

        // 第 1 步：创建 50 箱采购草稿，库存余额仍为原有的 20 箱
        long purchaseId = createDraft("PURCHASE", supplierId, 50, 30.00);
        assertThat(balanceOf()).isEqualTo(20);

        // 第 2 步：审核后库存余额变为 70 箱，并生成一条入库库存流水
        assertThat(approveRaw(purchaseId).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balanceOf()).isEqualTo(70);
        List<Map<String, Object>> afterPurchase = ledgersOf();
        assertThat(afterPurchase).hasSize(1);
        assertThat(afterPurchase.get(0).get("changeType")).isEqualTo("IN");
        assertThat(((Number) afterPurchase.get(0).get("beforeQty")).intValue()).isEqualTo(20);
        assertThat(((Number) afterPurchase.get(0).get("afterQty")).intValue()).isEqualTo(70);

        // 第 3 步：80 箱销售单审核被拒并提示库存不足，库存与流水都不变
        long rejectedId = createDraft("SALES", customerId, 80, 30.00);
        ResponseEntity<Map> rejected = approveRaw(rejectedId);
        assertThat(rejected.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(String.valueOf(rejected.getBody().get("message"))).contains("库存不足");
        assertThat(balanceOf()).isEqualTo(70);
        assertThat(ledgersOf()).hasSize(1);

        // 第 4 步：删废草稿后重录 60 箱并审核通过，库存变为 10 箱，生成一条出库库存流水
        ResponseEntity<Map> deleted = rest.exchange(url("/api/documents/" + rejectedId),
                HttpMethod.DELETE, with(operatorToken(), null), Map.class);
        assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.OK);
        long salesId = createDraft("SALES", customerId, 60, 30.00);
        assertThat(approveRaw(salesId).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(balanceOf()).isEqualTo(10);
        List<Map<String, Object>> afterSales = ledgersOf();
        assertThat(afterSales).hasSize(2);
        Map<String, Object> out = afterSales.get(1);
        assertThat(out.get("changeType")).isEqualTo("OUT");
        assertThat(((Number) out.get("beforeQty")).intValue()).isEqualTo(70);
        assertThat(((Number) out.get("afterQty")).intValue()).isEqualTo(10);
        int ledgerNet = afterSales.stream()
                .mapToInt(row -> "IN".equals(row.get("changeType"))
                        ? ((Number) row.get("quantity")).intValue()
                        : -((Number) row.get("quantity")).intValue()).sum();
        assertThat(20 + ledgerNet).isEqualTo(balanceOf());

        // 第 5 步：10 < 15，该商品出现在库存预警列表
        Map<String, Object> alert = alerts(admin).stream()
                .filter(row -> ((Number) row.get("productId")).longValue() == productId)
                .findFirst().orElse(null);
        assertThat(alert).isNotNull();
        assertThat(((Number) alert.get("quantity")).intValue()).isEqualTo(10);
        assertThat(((Number) alert.get("safetyStock")).intValue()).isEqualTo(15);

        // 第 6 步：经营看板四项数字与单据、库存余额、库存流水累计一致
        ResponseEntity<List> approvedDocs = getList("/api/documents?status=APPROVED", admin);
        BigDecimal purchaseTotal = totalOf(approvedDocs, purchaseId);
        BigDecimal salesTotal = totalOf(approvedDocs, salesId);
        assertThat(purchaseTotal).isEqualByComparingTo("1500.00");
        assertThat(salesTotal).isEqualByComparingTo("1800.00");

        Map<String, Object> board = dashboard(admin);
        assertThat(delta(baseInbound, amount(board, "todayInboundAmount")))
                .isEqualByComparingTo("1500.00").isEqualByComparingTo(purchaseTotal);
        assertThat(delta(baseOutbound, amount(board, "todayOutboundAmount")))
                .isEqualByComparingTo("1800.00").isEqualByComparingTo(salesTotal);
        // 库存总金额按参考单价实时计算：20 → 10 箱，变化 (10 - 20) × 30 = -300
        assertThat(delta(baseStockTotal, amount(board, "stockTotalAmount")))
                .isEqualByComparingTo("-300.00");
        assertThat(((Number) board.get("alertProductCount")).intValue())
                .isEqualTo(alerts(admin).size());
    }
}
