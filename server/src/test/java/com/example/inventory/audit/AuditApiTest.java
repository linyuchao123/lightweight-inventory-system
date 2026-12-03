package com.example.inventory.audit;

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
 * 操作留痕验收：唯一测试接缝为后端 HTTP API 黑盒。数据库只用于准备 / 清理本测试
 * 前缀的隔离 fixture；操作留痕与库存流水是两个不同概念，数据与字段互不混用。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuditApiTest extends ApiTestSupport {

    private long customerId;
    private long supplierId;
    private long warehouseId;
    private long productId;

    @Override
    protected String prefix() {
        return "uat14_";
    }

    private void cleanIsolatedData() {
        jdbc.update("DELETE FROM audit_log WHERE operator LIKE 'uat14\\_%'");
        jdbc.update("DELETE FROM sys_user WHERE username = ?", prefix() + "newuser");
        jdbc.update("DELETE FROM stock_ledger WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT14%')");
        jdbc.update("DELETE FROM stock_balance WHERE product_id IN "
                + "(SELECT id FROM product WHERE code LIKE 'UAT14%')");
        jdbc.update("DELETE FROM doc_item WHERE doc_id IN "
                + "(SELECT id FROM doc WHERE created_by LIKE 'uat14\\_%')");
        jdbc.update("DELETE FROM doc WHERE created_by LIKE 'uat14\\_%'");
        jdbc.update("DELETE FROM product WHERE code LIKE 'UAT14%'");
        jdbc.update("DELETE FROM party WHERE name LIKE 'UAT14%'");
        jdbc.update("DELETE FROM warehouse WHERE code LIKE 'UAT14%'");
    }

    @BeforeEach
    void seedFixtures() {
        cleanIsolatedData();
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('CUSTOMER', 'UAT14-客户', '', '')");
        customerId = idOf("SELECT id FROM party WHERE name='UAT14-客户'");
        jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES('SUPPLIER', 'UAT14-供应商', '', '')");
        supplierId = idOf("SELECT id FROM party WHERE name='UAT14-供应商'");
        jdbc.update("INSERT INTO warehouse(code, name, location, is_default) VALUES('UAT14-WH', 'UAT14-主仓', '', 0)");
        warehouseId = idOf("SELECT id FROM warehouse WHERE code='UAT14-WH'");
        jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                + "VALUES('UAT14-P1', 'UAT14-饮料', '', '箱', 5.00, 2)");
        productId = idOf("SELECT id FROM product WHERE code='UAT14-P1'");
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

    private long createDraft(String type, long partyId, int quantity) {
        Map<String, Object> body = Map.of(
                "type", type, "partyId", partyId, "warehouseId", warehouseId,
                "items", List.of(Map.of("productId", productId, "quantity", quantity, "unitPrice", 5.00)));
        ResponseEntity<Map> created = rest.exchange(url("/api/documents"), HttpMethod.POST,
                with(operatorToken(), body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        return ((Number) created.getBody().get("id")).longValue();
    }

    private void approve(long id) {
        ResponseEntity<Map> response = rest.exchange(url("/api/documents/" + id + "/approve"),
                HttpMethod.POST, with(adminToken(), Map.of()), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<List> audits(String token, String query) {
        return rest.exchange(url("/api/audits" + query), HttpMethod.GET, with(token, null), List.class);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rows(ResponseEntity<List> response) {
        return (List<Map<String, Object>>) (List<?>) response.getBody();
    }

    /** 操作留痕是全库视图，只断言本测试账号产生的记录。 */
    private List<Map<String, Object>> ownAudits(ResponseEntity<List> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        return rows(response).stream()
                .filter(row -> String.valueOf(row.get("operator")).startsWith(prefix()))
                .toList();
    }

    private List<String> ownTypes(ResponseEntity<List> response) {
        return ownAudits(response).stream()
                .map(row -> String.valueOf(row.get("actionType"))).toList();
    }

    private void failedLogin(String username) {
        ResponseEntity<Map> response = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", username, "password", "wrong-password"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void loginSuccessAndFailureAreRecordedWithOperatorAndTime() {
        adminToken(); // 登录成功
        failedLogin(prefix() + "admin"); // 登录失败

        List<Map<String, Object>> records = ownAudits(audits(adminToken(), ""));
        assertThat(records.stream().map(row -> String.valueOf(row.get("actionType"))).toList())
                .contains("LOGIN", "LOGIN_FAILED");
        for (Map<String, Object> record : records) {
            assertThat(record.get("operator")).as("操作人").isNotNull();
            assertThat(record.get("createdAt")).as("操作时间").isNotNull();
            assertThat(record.get("detail")).as("操作说明").isNotNull();
        }
    }

    @Test
    void overlongUsernameFailedLoginIsStillUnauthorizedAndRecorded() {
        // 登录失败的用户名来自未认证输入、长度不受控；留痕按列宽截断，不能因此变成 500。
        String overlong = prefix() + "u".repeat(120);
        ResponseEntity<Map> response = rest.postForEntity(url("/api/auth/login"),
                Map.of("username", overlong, "password", "wrong-password"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        List<Map<String, Object>> records = ownAudits(audits(adminToken(), "?actionType=LOGIN_FAILED"));
        assertThat(records).anySatisfy(record ->
                assertThat(String.valueOf(record.get("operator"))).startsWith(prefix()));
    }

    @Test
    void purchaseAndSalesApprovalsAreRecorded() {
        approve(createDraft("PURCHASE", supplierId, 20));
        approve(createDraft("SALES", customerId, 5));

        List<Map<String, Object>> approvals = ownAudits(audits(adminToken(), "?actionType=APPROVE"));
        assertThat(approvals).hasSizeGreaterThanOrEqualTo(2);
        assertThat(approvals).allSatisfy(record -> {
            assertThat(String.valueOf(record.get("operator"))).isEqualTo(prefix() + "admin");
            assertThat(String.valueOf(record.get("detail"))).contains("审核");
        });
        // 记录里带单号，可从操作留痕追溯到具体单据
        assertThat(approvals.stream().map(row -> String.valueOf(row.get("detail"))).toList())
                .anyMatch(detail -> detail.contains("PO") || detail.contains("SO"));
    }

    @Test
    void catalogChangesAreRecorded() {
        String admin = adminToken();

        Map<String, Object> product = Map.of("code", "UAT14-NEW", "name", "UAT14-新商品",
                "spec", "", "unit", "箱", "referencePrice", 3.00, "safetyStock", 1);
        ResponseEntity<Map> created = rest.exchange(url("/api/products"), HttpMethod.POST,
                with(admin, product), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        long newProductId = ((Number) created.getBody().get("id")).longValue();
        Map<String, Object> productUpdate = Map.of("name", "UAT14-改名", "spec", "", "unit", "箱",
                "referencePrice", 3.00, "safetyStock", 1);
        rest.exchange(url("/api/products/" + newProductId), HttpMethod.PUT,
                with(admin, productUpdate), Map.class);
        rest.exchange(url("/api/products/" + newProductId), HttpMethod.DELETE,
                with(admin, Map.of()), Map.class);

        Map<String, Object> supplier = Map.of("type", "SUPPLIER", "name", "UAT14-新供应商",
                "contact", "", "phone", "");
        ResponseEntity<Map> createdParty = rest.exchange(url("/api/parties"), HttpMethod.POST,
                with(admin, supplier), Map.class);
        assertThat(createdParty.getStatusCode()).isEqualTo(HttpStatus.OK);
        long newPartyId = ((Number) createdParty.getBody().get("id")).longValue();
        rest.exchange(url("/api/parties/" + newPartyId), HttpMethod.PUT,
                with(admin, Map.of("name", "UAT14-改名供应商", "contact", "", "phone", "")), Map.class);
        rest.exchange(url("/api/parties/" + newPartyId), HttpMethod.DELETE,
                with(admin, Map.of()), Map.class);

        Map<String, Object> warehouse = Map.of("code", "UAT14-NWH", "name", "UAT14-新仓", "location", "");
        assertThat(rest.exchange(url("/api/warehouses"), HttpMethod.POST,
                with(admin, warehouse), Map.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(ownTypes(audits(admin, ""))).contains(
                "PRODUCT_CREATE", "PRODUCT_UPDATE", "PRODUCT_DELETE",
                "PARTY_CREATE", "PARTY_UPDATE", "PARTY_DELETE", "WAREHOUSE_CREATE");
    }

    @Test
    void userAccountChangesAreRecorded() {
        // spec 95「登录、审核、档案变更等关键操作」的「等」涵盖账号新增与停用。
        String admin = adminToken();
        Map<String, Object> body = Map.of(
                "username", prefix() + "newuser", "password", "pass123", "role", "OPERATOR");
        ResponseEntity<Map> created = rest.exchange(url("/api/users"), HttpMethod.POST,
                with(admin, body), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
        long newId = ((Number) created.getBody().get("id")).longValue();
        ResponseEntity<Map> disabled = rest.exchange(url("/api/users/" + newId + "/enabled"),
                HttpMethod.PATCH, with(admin, Map.of("enabled", false)), Map.class);
        assertThat(disabled.getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(ownTypes(audits(admin, ""))).contains("USER_CREATE", "USER_DISABLE");
    }

    @Test
    void queryByActionTypeAndDateRange() {
        String admin = adminToken();
        failedLogin(prefix() + "admin");
        String today = LocalDate.now().toString();
        String earlier = LocalDate.now().minusDays(2).toString();

        assertThat(ownTypes(audits(admin, "?actionType=LOGIN_FAILED")))
                .isNotEmpty()
                .allMatch(type -> type.equals("LOGIN_FAILED"));
        assertThat(ownAudits(audits(admin, "?startDate=" + today + "&endDate=" + today))).isNotEmpty();
        assertThat(ownAudits(audits(admin, "?startDate=" + earlier + "&endDate=" + earlier))).isEmpty();
    }

    @Test
    void auditRecordsAndStockLedgersAreDistinctConcepts() {
        String admin = adminToken();
        approve(createDraft("PURCHASE", supplierId, 7));

        ResponseEntity<List> ledgerResponse = rest.exchange(
                url("/api/stock/ledgers?productId=" + productId), HttpMethod.GET,
                with(admin, null), List.class);
        assertThat(ledgerResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<Map<String, Object>> ledgerRows = rows(ledgerResponse);
        assertThat(ledgerRows).isNotEmpty();
        assertThat(ledgerRows.get(0))
                .containsKeys("beforeQty", "afterQty", "changeType")
                .doesNotContainKeys("actionType", "operator");

        List<Map<String, Object>> auditRows = ownAudits(audits(admin, ""));
        assertThat(auditRows).isNotEmpty();
        assertThat(auditRows.get(0))
                .containsKeys("actionType", "operator", "createdAt")
                .doesNotContainKeys("beforeQty", "afterQty", "changeType");
    }

    @Test
    void operatorCannotQueryAudits() {
        // 403 的响应体是 JSON 对象而非数组，用 Map 接收以免反序列化失败。
        ResponseEntity<Map> response = rest.exchange(url("/api/audits"), HttpMethod.GET,
                with(operatorToken(), null), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
