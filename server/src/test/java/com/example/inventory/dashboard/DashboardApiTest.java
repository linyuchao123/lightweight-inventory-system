package com.example.inventory.dashboard;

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
 * F11 验收：经营看板。唯一测试接缝为后端 HTTP API 黑盒；数据库只用于准备 / 清理
 * 本测试前缀的隔离 fixture，以及把审核时间调整到历史自然日，不作为业务断言依据。
 * 看板是全库汇总视图，因此一律用「动作前后差值」断言，避免依赖库里没有其他数据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DashboardApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseId;
    private long productOne;  // 参考单价 6.00，安全库存 15
    private long productTwo;  // 参考单价 2.50，安全库存 0

    @Override
    protected String prefix() {
        return "uat13_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT13%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT13%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat13\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat13\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT13%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT13%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT13%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT13-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT13-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT13-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT13-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT13-WH', 'UAT13-主仓', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT13-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT13-P1', 'UAT13-饮料', '', '箱', 6.00, 15)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT13-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT13-P2', 'UAT13-零食', '', '袋', 2.50, 0)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT13-P2'");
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

    private Map<String, Object> line(long productId, int quantity, double unitPrice) {
        return Map.of("productId", productId, "quantity", quantity, "unitPrice", unitPrice);
    }

    /** 经 HTTP 建草稿；未审核的草稿不改库存余额，也不计入今日金额。 */
    private long createDraft(String type, long partyId, List<Map<String, Object>> items) {
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseId, "items", items);
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(operatorToken(), body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private long approve(long id) {
        ResponseEntity<Map> response = rest.exchange(url("/api/documents/" + id + "/approve"),
                HttpMethod.POST, with(adminToken(), Map.of()), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return id;
    }

    private void stockIn(long productId, int quantity, double unitPrice) {
        approve(createDraft("PURCHASE", supplierId, List.of(line(productId, quantity, unitPrice))));
    }

    private void salesOut(long productId, int quantity, double unitPrice) {
        approve(createDraft("SALES", customerId, List.of(line(productId, quantity, unitPrice))));
    }

    private ResponseEntity<Map> dashboard(String token) {
        return rest.exchange(url("/api/dashboard"), HttpMethod.GET, with(token, null), Map.class);
    }

    private Map<String, Object> summary(String token) {
        ResponseEntity<Map> response = dashboard(token);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private BigDecimal amount(Map<String, Object> body, String key) {
        Object value = body.get(key);
        assertThat(value).as(key).isInstanceOf(Number.class);
        assertThat(((Number) value).doubleValue()).as(key).isGreaterThanOrEqualTo(0);
        return BigDecimal.valueOf(((Number) value).doubleValue()).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal delta(BigDecimal before, BigDecimal after) {
        return after.subtract(before).setScale(2, RoundingMode.HALF_UP);
    }

    private int alertCount(Map<String, Object> body) {
        Object value = body.get("alertProductCount");
        assertThat(value).as("alertProductCount").isInstanceOf(Number.class);
        assertThat(((Number) value).intValue()).as("alertProductCount").isGreaterThanOrEqualTo(0);
        return ((Number) value).intValue();
    }

    private int alertsListSize() {
        ResponseEntity<List> response = rest.exchange(url("/api/stock/alerts"), HttpMethod.GET,
                with(adminToken(), null), List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return response.getBody().size();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    /** 经单据接口取那张已审核单据的总额，用于核对「看板数字与单据数据一致」。 */
    private BigDecimal approvedTotalOf(long docId) {
        ResponseEntity<List> response = rest.exchange(url("/api/documents?status=APPROVED"),
                HttpMethod.GET, with(adminToken(), null), List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return rows(response).stream()
                .filter(row -> ((Number) row.get("id")).longValue() == docId)
                .map(row -> BigDecimal.valueOf(((Number) row.get("totalAmount")).doubleValue())
                        .setScale(2, RoundingMode.HALF_UP))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void dashboardExposesFourNonNegativeMetrics() {
        Map<String, Object> body = summary(adminToken());
        assertThat(body).containsKeys("todayInboundAmount", "todayOutboundAmount",
                "stockTotalAmount", "alertProductCount");
        amount(body, "todayInboundAmount");
        amount(body, "todayOutboundAmount");
        amount(body, "stockTotalAmount");
        alertCount(body);
    }

    @Test
    void todayInboundAmountSumsApprovedPurchaseLineAmounts() {
        BigDecimal before = amount(summary(adminToken()), "todayInboundAmount");
        // 两条明细，单价刻意不同于参考单价：统计的是单据明细金额，不是档案价格
        long docId = approve(createDraft("PURCHASE", supplierId, List.of(
                line(productOne, 3, 7.25),     // 21.75
                line(productTwo, 2, 10.10)))); // 20.20 → 合计 41.95
        BigDecimal after = amount(summary(adminToken()), "todayInboundAmount");
        assertThat(delta(before, after)).isEqualByComparingTo("41.95");
        // 与单据接口核对：看板增量应等于这张已审核采购入库单的总额
        assertThat(delta(before, after)).isEqualByComparingTo(approvedTotalOf(docId));
    }

    @Test
    void todayOutboundAmountSumsApprovedSalesLineAmounts() {
        stockIn(productOne, 20, 99.00);
        BigDecimal before = amount(summary(adminToken()), "todayOutboundAmount");
        long docId = approve(createDraft("SALES", customerId, List.of(
                line(productOne, 2, 13.30)))); // 26.60
        BigDecimal after = amount(summary(adminToken()), "todayOutboundAmount");
        assertThat(delta(before, after)).isEqualByComparingTo("26.60");
        assertThat(delta(before, after)).isEqualByComparingTo(approvedTotalOf(docId));
    }

    @Test
    void draftsDoNotCountTowardsTodayAmountsOrStockTotal() {
        Map<String, Object> beforeBody = summary(adminToken());
        createDraft("PURCHASE", supplierId, List.of(line(productOne, 100, 50.00)));
        createDraft("SALES", customerId, List.of(line(productOne, 1, 50.00)));
        Map<String, Object> afterBody = summary(adminToken());
        assertThat(delta(amount(beforeBody, "todayInboundAmount"), amount(afterBody, "todayInboundAmount")))
                .isEqualByComparingTo("0.00");
        assertThat(delta(amount(beforeBody, "todayOutboundAmount"), amount(afterBody, "todayOutboundAmount")))
                .isEqualByComparingTo("0.00");
        assertThat(delta(amount(beforeBody, "stockTotalAmount"), amount(afterBody, "stockTotalAmount")))
                .isEqualByComparingTo("0.00");
    }

    @Test
    void todayIsBasedOnApprovalDateNaturalDay() {
        BigDecimal before = amount(summary(adminToken()), "todayInboundAmount");
        long docId = approve(createDraft("PURCHASE", supplierId,
                List.of(line(productOne, 4, 5.00)))); // 20.00
        assertThat(delta(before, amount(summary(adminToken()), "todayInboundAmount")))
                .isEqualByComparingTo("20.00");
        // 把这张已审核单据的审核时间移到昨天。数据库在这里只用于准备「历史自然日」的
        // 隔离 fixture（与 11 的流水日期范围测试一致），所有断言仍走 HTTP API。
        jdbc.update("UPDATE doc SET approved_at = DATE_SUB(NOW(), INTERVAL 1 DAY) WHERE id = ?", docId);
        assertThat(amount(summary(adminToken()), "todayInboundAmount")).isEqualByComparingTo(before);
    }

    @Test
    void stockTotalAmountUsesReferencePriceAndReconcilesWithBalanceAndLedger() {
        BigDecimal before = amount(summary(adminToken()), "stockTotalAmount");
        stockIn(productOne, 5, 99.00); // 采购单价 99，参考单价 6.00 → 增量应为 5 × 6.00 = 30.00
        BigDecimal afterIn = amount(summary(adminToken()), "stockTotalAmount");
        assertThat(delta(before, afterIn)).isEqualByComparingTo("30.00");

        // 与库存余额、库存流水累计交叉核对：四项数字与实际数据对得上
        ResponseEntity<List> balances = rest.exchange(url("/api/stock/balances?productId=" + productOne),
                HttpMethod.GET, with(adminToken(), null), List.class);
        assertThat(balances.getStatusCode()).isEqualTo(HttpStatus.OK);
        int balance = rows(balances).stream()
                .mapToInt(row -> ((Number) row.get("quantity")).intValue()).sum();
        assertThat(balance).isEqualTo(5);

        ResponseEntity<List> ledgers = rest.exchange(url("/api/stock/ledgers?productId=" + productOne),
                HttpMethod.GET, with(adminToken(), null), List.class);
        assertThat(ledgers.getStatusCode()).isEqualTo(HttpStatus.OK);
        int ledgerNet = rows(ledgers).stream()
                .mapToInt(row -> "IN".equals(row.get("changeType"))
                        ? ((Number) row.get("quantity")).intValue()
                        : -((Number) row.get("quantity")).intValue()).sum();
        assertThat(ledgerNet).isEqualTo(balance);

        salesOut(productOne, 2, 88.00); // 销售单价 88，仍按参考单价扣减 2 × 6.00 = 12.00
        BigDecimal afterOut = amount(summary(adminToken()), "stockTotalAmount");
        assertThat(delta(afterIn, afterOut)).isEqualByComparingTo("-12.00");
    }

    @Test
    void alertProductCountMatchesAlertsListAndFollowsBalance() {
        Map<String, Object> initial = summary(adminToken());
        // 看板与库存预警列表共用同一查询，数量必须始终一致；刻意避免两处口径漂移。
        assertThat(alertCount(initial)).isEqualTo(alertsListSize());
        int baseline = alertCount(initial);

        // productOne 初始无余额行、安全库存 15 → 预警；入库到 15 后移出
        stockIn(productOne, 15, 6.00);
        assertThat(alertCount(summary(adminToken()))).isEqualTo(baseline - 1);
        // 14 < 15 → 回到预警，看板数量与库存预警列表始终一致
        salesOut(productOne, 1, 6.00);
        Map<String, Object> finalBody = summary(adminToken());
        assertThat(alertCount(finalBody)).isEqualTo(baseline);
        assertThat(alertCount(finalBody)).isEqualTo(alertsListSize());
    }

    @Test
    void operatorCannotAccessDashboard() {
        ResponseEntity<Map> response = dashboard(operatorToken());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
