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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F9 验收：库存流水查询。全部断言经后端 HTTP API；数据库只用于准备与清理隔离数据。
 * 库存一律通过采购 / 销售审核建立，保持黑盒接缝。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LedgerQueryApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseOne;
    private long productOne;
    private long productTwo;

    @Override
    protected String prefix() {
        return "uat11_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT11%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT11%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat11\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat11\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT11%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT11%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT11%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT11-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT11-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT11-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT11-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT11-WH1', 'UAT11-主仓', '', 0)");
        warehouseOne = idOf("SELECT id FROM warehouse WHERE code='UAT11-WH1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT11-P1', 'UAT11-商品甲', '', '', 10.00, 5)");
        productOne = idOf("SELECT id FROM product WHERE code='UAT11-P1'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT11-P2', 'UAT11-商品乙', '', '', 20.00, 0)");
        productTwo = idOf("SELECT id FROM product WHERE code='UAT11-P2'");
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

    /** 经 HTTP 建草稿并审核，返回该单据的单号；库存变动完全由审核产生。 */
    private String approvedDocNo(String type, long partyId, long productId, int quantity, double unitPrice) {
        String admin = adminToken();
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseOne,
                "items", List.of(Map.of("productId", productId, "quantity", quantity, "unitPrice", unitPrice)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(admin, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        String docNo = (String) created.getBody().get("docNo");
        long id = ((Number) created.getBody().get("id")).longValue();
        ResponseEntity<Map> approved = rest.exchange(url("/api/documents/" + id + "/approve"), HttpMethod.POST,
                with(admin, Map.of()), Map.class);
        assertThat(approved.getStatusCode()).isEqualTo(HttpStatus.OK);
        return docNo;
    }

    private String stockIn(long productId, int quantity) {
        return approvedDocNo("PURCHASE", supplierId, productId, quantity, 10.00);
    }

    private String salesOut(long productId, int quantity) {
        return approvedDocNo("SALES", customerId, productId, quantity, 20.00);
    }

    private ResponseEntity<List> ledgers(String token, String query) {
        return rest.exchange(url("/api/stock/ledgers" + query), HttpMethod.GET,
                with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    @Test
    void ledgerShowsEveryTraceFieldAndBeforeAfterArithmetic() {
        stockIn(productOne, 8);
        salesOut(productOne, 3);
        List<Map<String, Object>> rows = rows(ledgers(adminToken(), "?productId=" + productOne));
        assertThat(rows).hasSize(2);

        Map<String, Object> in = rows.get(0);
        assertThat(in.get("productName")).isEqualTo("UAT11-商品甲");
        assertThat(in.get("warehouseName")).isEqualTo("UAT11-主仓");
        assertThat(in.get("changeType")).isEqualTo("IN");
        assertThat(in.get("docNo")).isNotNull();
        assertThat(in.get("approvedBy")).isEqualTo("uat11_admin");
        assertThat(in.get("createdAt")).isNotNull();
        assertThat(((Number) in.get("beforeQty")).intValue()).isZero();
        assertThat(((Number) in.get("afterQty")).intValue()).isEqualTo(8);

        Map<String, Object> out = rows.get(1);
        assertThat(out.get("changeType")).isEqualTo("OUT");
        assertThat(((Number) out.get("beforeQty")).intValue()).isEqualTo(8);
        assertThat(((Number) out.get("afterQty")).intValue()).isEqualTo(5);

        // 后 = 前 ± 变动数量，逐条核对
        for (Map<String, Object> row : rows) {
            int before = ((Number) row.get("beforeQty")).intValue();
            int after = ((Number) row.get("afterQty")).intValue();
            int quantity = ((Number) row.get("quantity")).intValue();
            int expected = "IN".equals(row.get("changeType")) ? before + quantity : before - quantity;
            assertThat(after).isEqualTo(expected);
        }
    }

    @Test
    void filtersByProductAndDocNo() {
        stockIn(productOne, 4);
        String docNo = stockIn(productTwo, 6);

        assertThat(rows(ledgers(adminToken(), "?productId=" + productOne))).hasSize(1);
        List<Map<String, Object>> byDoc = rows(ledgers(adminToken(), "?docNo=" + docNo));
        assertThat(byDoc).hasSize(1);
        assertThat(byDoc.get(0).get("productName")).isEqualTo("UAT11-商品乙");
    }

    @Test
    void filtersByChangeType() {
        stockIn(productOne, 8);
        salesOut(productOne, 3);
        List<Map<String, Object>> inOnly = rows(ledgers(adminToken(),
                "?productId=" + productOne + "&changeType=IN"));
        assertThat(inOnly).hasSize(1);
        assertThat(inOnly.get(0).get("changeType")).isEqualTo("IN");
        List<Map<String, Object>> outOnly = rows(ledgers(adminToken(),
                "?productId=" + productOne + "&changeType=OUT"));
        assertThat(outOnly).hasSize(1);
        assertThat(outOnly.get(0).get("changeType")).isEqualTo("OUT");
    }

    @Test
    void filtersByDateRangeExcludingEarlierDay() {
        // 两条流水都由审核真实产生；仅把其中一条的变动时间调整为两天前，
        // 作为「历史自然日」的隔离 fixture。数据库只用于准备数据，断言全部走 HTTP API。
        String earlierDocNo = stockIn(productOne, 2);
        jdbc.update("UPDATE stock_ledger SET created_at = DATE_SUB(NOW(), INTERVAL 2 DAY) "
                + "WHERE doc_no = ?", earlierDocNo);
        stockIn(productOne, 7);
        String today = LocalDate.now().toString();

        assertThat(rows(ledgers(adminToken(), "?productId=" + productOne))).hasSize(2);
        List<Map<String, Object>> todayOnly = rows(ledgers(adminToken(),
                "?productId=" + productOne + "&startDate=" + today + "&endDate=" + today));
        assertThat(todayOnly).hasSize(1);
        assertThat(todayOnly.get(0).get("docNo")).isNotEqualTo(earlierDocNo);
    }

    @Test
    void everyBalanceChangeHasExactlyOneLedgerTraceableToDocument() {
        String po = stockIn(productOne, 20);
        String so = salesOut(productOne, 6);
        List<Map<String, Object>> rows = rows(ledgers(adminToken(), "?productId=" + productOne));
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(row -> row.get("docNo")).containsExactlyInAnyOrder(po, so);

        // 流水上的单号能精确查到对应单据，构成可追溯链路
        ResponseEntity<List> byPo = rest.exchange(url("/api/documents?docNo=" + po), HttpMethod.GET,
                with(adminToken(), null), List.class);
        assertThat(byPo.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rows(byPo)).hasSize(1);
        assertThat(rows(byPo).get(0).get("docNo")).isEqualTo(po);
        assertThat(rows(byPo).get(0).get("status")).isEqualTo("APPROVED");

        ResponseEntity<List> bySo = rest.exchange(url("/api/documents?docNo=" + so), HttpMethod.GET,
                with(adminToken(), null), List.class);
        assertThat(bySo.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rows(bySo)).hasSize(1);
        assertThat(rows(bySo).get(0).get("docNo")).isEqualTo(so);

        // 余额 = 流水累计
        int accumulated = rows.stream()
                .mapToInt(row -> {
                    int q = ((Number) row.get("quantity")).intValue();
                    return "IN".equals(row.get("changeType")) ? q : -q;
                }).sum();
        ResponseEntity<List> balances = rest.exchange(url("/api/stock/balances?productId=" + productOne),
                HttpMethod.GET, with(adminToken(), null), List.class);
        assertThat(((Number) rows(balances).get(0).get("quantity")).intValue()).isEqualTo(accumulated);
    }

    @Test
    void repeatedApprovalAndFailedApprovalAddNoExtraLedger() {
        // 重复审核：一张草稿只生效一次
        Map<String, Object> body = Map.of(
                "type", "PURCHASE", "partyId", supplierId, "warehouseId", warehouseOne,
                "items", List.of(Map.of("productId", productOne, "quantity", 5, "unitPrice", 10.00)));
        String admin = adminToken();
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(admin, body), Map.class);
        long id = ((Number) created.getBody().get("id")).longValue();
        String approvePath = url("/api/documents/" + id + "/approve");
        assertThat(rest.exchange(approvePath, HttpMethod.POST, with(admin, Map.of()), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(rest.exchange(approvePath, HttpMethod.POST, with(admin, Map.of()), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // 库存不足的销售单审核失败，整体回滚，不留下流水
        Map<String, Object> oversell = Map.of(
                "type", "SALES", "partyId", customerId, "warehouseId", warehouseOne,
                "items", List.of(Map.of("productId", productOne, "quantity", 999, "unitPrice", 20.00)));
        ResponseEntity<Map> draft = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(admin, oversell), Map.class);
        long oversellId = ((Number) draft.getBody().get("id")).longValue();
        assertThat(rest.exchange(url("/api/documents/" + oversellId + "/approve"), HttpMethod.POST,
                with(admin, Map.of()), Map.class).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(rows(ledgers(admin, "?productId=" + productOne))).hasSize(1);
    }

    @Test
    void bothRolesCanQueryLedgers() {
        stockIn(productOne, 5);
        assertThat(rows(ledgers(adminToken(), "?productId=" + productOne))).hasSize(1);
        assertThat(rows(ledgers(operatorToken(), "?productId=" + productOne))).hasSize(1);
    }
}
