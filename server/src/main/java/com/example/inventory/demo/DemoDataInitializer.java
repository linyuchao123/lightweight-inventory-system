package com.example.inventory.demo;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 演示数据：按需求说明第八章预置基础档案与期初库存余额，供人工 UAT 走完整使用故事。
 * 一律按固定编码 / 名称幂等插入，已存在则跳过，不覆盖用户 UAT 期间产生的数据。
 * 管理员与操作员账号由 DataInitializer 预置，主仓库由 WarehouseInitializer 预置。
 */
@Component
public class DemoDataInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    public DemoDataInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureMainWarehouse();
        ensureParty("SUPPLIER", "XX 商贸");
        ensureParty("CUSTOMER", "散客");
        ensureProduct("DEMO-P01", "某品牌饮料", "箱", 30.00, 15);
        ensureProduct("DEMO-P02", "矿泉水", "箱", 2.00, 20);
        ensureProduct("DEMO-P03", "薯片", "袋", 8.00, 10);
        // 期初库存余额是系统启用前的初始状态，不是系统内的库存变动，因此没有对应库存流水。
        // 三者期初余额都高于各自安全库存，故事跑完后只有饮料会触发库存预警。
        ensureOpeningBalance("DEMO-P01", 20);
        ensureOpeningBalance("DEMO-P02", 50);
        ensureOpeningBalance("DEMO-P03", 30);
    }

    /** 与 WarehouseInitializer 双保险：无论两者执行顺序如何，主仓库都存在且只有一条。 */
    private void ensureMainWarehouse() {
        if (count("SELECT COUNT(*) FROM warehouse WHERE code='MAIN'") == 0) {
            jdbc.update("INSERT INTO warehouse(code, name, location, is_default) "
                    + "VALUES('MAIN', '主仓库', '', 1)");
        }
    }

    private void ensureParty(String type, String name) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM party WHERE type = ? AND name = ?", Integer.class, type, name);
        if (existing != null && existing == 0) {
            jdbc.update("INSERT INTO party(type, name, contact, phone) VALUES(?, ?, '', '')",
                    type, name);
        }
    }

    private void ensureProduct(String code, String name, String unit, double referencePrice, int safetyStock) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM product WHERE code = ?", Integer.class, code);
        if (existing != null && existing == 0) {
            jdbc.update("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
                            + "VALUES(?, ?, '', ?, ?, ?)",
                    code, name, unit, BigDecimal.valueOf(referencePrice), safetyStock);
        }
    }

    private void ensureOpeningBalance(String productCode, int quantity) {
        Long productId = jdbc.queryForObject(
                "SELECT id FROM product WHERE code = ?", Long.class, productCode);
        Long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouse WHERE code = 'MAIN'", Long.class);
        if (productId == null || warehouseId == null) {
            return;
        }
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_balance WHERE product_id = ? AND warehouse_id = ?",
                Integer.class, productId, warehouseId);
        if (existing != null && existing == 0) {
            jdbc.update("INSERT INTO stock_balance(product_id, warehouse_id, quantity) VALUES(?, ?, ?)",
                    productId, warehouseId, quantity);
        }
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
