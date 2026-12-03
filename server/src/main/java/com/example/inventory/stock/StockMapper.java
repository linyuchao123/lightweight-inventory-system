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

    /**
     * 库存预警：按商品跨全部仓库汇总当前库存余额，低于该商品安全库存的才进入列表。
     * 无余额行的商品按 0 计；严格小于，恰好等于安全库存不预警。
     * 经营看板的「预警商品数量」直接复用本查询结果，保证两处口径一致。
     */
    @Select("SELECT p.id AS productId, p.code AS productCode, p.name AS productName, "
            + "p.safety_stock AS safetyStock, COALESCE(SUM(b.quantity), 0) AS quantity "
            + "FROM product p LEFT JOIN stock_balance b ON b.product_id = p.id "
            + "GROUP BY p.id, p.code, p.name, p.safety_stock "
            + "HAVING COALESCE(SUM(b.quantity), 0) < p.safety_stock "
            + "ORDER BY p.id")
    List<Map<String, Object>> alerts();

    /**
     * 库存流水查询：可按单据号、商品、仓库、变动类型与自然日范围筛选。
     * LEFT JOIN 档案取名称，避免档案被清理后历史流水整行消失；排序按 id 升序（最早在前），
     * 工作台与查询页各自决定展示顺序，避免改动既有调用方的语义。
     */
    @Select("<script>SELECT l.id, l.product_id AS productId, p.name AS productName, "
            + "l.warehouse_id AS warehouseId, w.name AS warehouseName, "
            + "l.change_type AS changeType, l.quantity AS quantity, l.before_qty AS beforeQty, "
            + "l.after_qty AS afterQty, l.doc_no AS docNo, l.approved_by AS approvedBy, "
            + "l.created_at AS createdAt "
            + "FROM stock_ledger l "
            + "LEFT JOIN product p ON p.id = l.product_id "
            + "LEFT JOIN warehouse w ON w.id = l.warehouse_id "
            + "WHERE 1 = 1 "
            + "<if test='docNo != null'> AND l.doc_no = #{docNo}</if> "
            + "<if test='productId != null'> AND l.product_id = #{productId}</if> "
            + "<if test='warehouseId != null'> AND l.warehouse_id = #{warehouseId}</if> "
            + "<if test='changeType != null'> AND l.change_type = #{changeType}</if> "
            + "<if test='startDate != null'> AND DATE(l.created_at) &gt;= #{startDate}</if> "
            + "<if test='endDate != null'> AND DATE(l.created_at) &lt;= #{endDate}</if> "
            + "ORDER BY l.id</script>")
    List<Map<String, Object>> ledgers(@Param("docNo") String docNo,
                                      @Param("productId") Long productId,
                                      @Param("warehouseId") Long warehouseId,
                                      @Param("changeType") String changeType,
                                      @Param("startDate") String startDate,
                                      @Param("endDate") String endDate);
}
