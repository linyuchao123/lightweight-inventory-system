package com.example.inventory.stock;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/** 库存余额与库存流水的数据访问；余额只由审核动作改变。 */
@Mapper
public interface StockMapper {

    /** 入库且尚无余额行时插入初始行；唯一键由 (product_id, warehouse_id) 保证。 */
    @Insert("INSERT INTO stock_balance(product_id, warehouse_id, quantity) "
            + "VALUES(#{productId}, #{warehouseId}, #{quantity})")
    int insertBalance(@Param("productId") long productId, @Param("warehouseId") long warehouseId,
                      @Param("quantity") int quantity);

    /** 事务内当前读变动后余额；调用前该行已被条件 UPDATE / INSERT 持有 X 锁。 */
    @Select("SELECT quantity FROM stock_balance "
            + "WHERE product_id = #{productId} AND warehouse_id = #{warehouseId} FOR UPDATE")
    Integer lockedQuantity(@Param("productId") long productId, @Param("warehouseId") long warehouseId);

    /**
     * 条件原子增减：只有 quantity + delta >= 0 才更新，返回影响行数。
     * 入库 delta > 0 恒成立；出库 delta < 0 时即「余额 >= 出库量」，
     * 影响行数 0 表示库存不足，是 09 防超卖的原子落点。
     */
    @Update("UPDATE stock_balance SET quantity = quantity + #{delta} "
            + "WHERE product_id = #{productId} AND warehouse_id = #{warehouseId} "
            + "AND quantity + #{delta} >= 0")
    int addDelta(@Param("productId") long productId, @Param("warehouseId") long warehouseId,
                 @Param("delta") int delta);

    @Insert("INSERT INTO stock_ledger(product_id, warehouse_id, change_type, quantity, "
            + "before_qty, after_qty, doc_no, approved_by) "
            + "VALUES(#{productId}, #{warehouseId}, #{changeType}, #{quantity}, "
            + "#{beforeQty}, #{afterQty}, #{docNo}, #{approvedBy})")
    int insertLedger(@Param("productId") long productId, @Param("warehouseId") long warehouseId,
                     @Param("changeType") String changeType, @Param("quantity") int quantity,
                     @Param("beforeQty") int beforeQty, @Param("afterQty") int afterQty,
                     @Param("docNo") String docNo, @Param("approvedBy") String approvedBy);

    @Select("<script>SELECT b.product_id AS productId, p.name AS productName, "
            + "b.warehouse_id AS warehouseId, w.name AS warehouseName, b.quantity AS quantity "
            + "FROM stock_balance b "
            + "JOIN product p ON p.id = b.product_id "
            + "JOIN warehouse w ON w.id = b.warehouse_id "
            + "WHERE 1 = 1 "
            + "<if test='productId != null'> AND b.product_id = #{productId}</if> "
            + "<if test='warehouseId != null'> AND b.warehouse_id = #{warehouseId}</if> "
            + "ORDER BY b.product_id, b.warehouse_id</script>")
    List<Map<String, Object>> balances(@Param("productId") Long productId,
                                       @Param("warehouseId") Long warehouseId);

    @Select("<script>SELECT id, product_id AS productId, warehouse_id AS warehouseId, "
            + "change_type AS changeType, quantity AS quantity, before_qty AS beforeQty, "
            + "after_qty AS afterQty, doc_no AS docNo, approved_by AS approvedBy, "
            + "created_at AS createdAt "
            + "FROM stock_ledger WHERE 1 = 1 "
            + "<if test='docNo != null'> AND doc_no = #{docNo}</if> "
            + "<if test='productId != null'> AND product_id = #{productId}</if> "
            + "ORDER BY id</script>")
    List<Map<String, Object>> ledgers(@Param("docNo") String docNo,
                                      @Param("productId") Long productId);
}
