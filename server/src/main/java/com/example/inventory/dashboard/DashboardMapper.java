package com.example.inventory.dashboard;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 经营看板金额的查询口径；今日按审核时间归属自然日，草稿不计入。 */
@Mapper
public interface DashboardMapper {

    /**
     * 今日某类单据的明细金额之和：审核时间落在 [start, end) 内的已审核单据才计入。
     * 区间由调用方按 JVM 本地时间给出，避免依赖数据库服务器时区的 CURDATE()。
     * 草稿状态不是 APPROVED 且 approved_at 为空，天然不计入。
     */
    @Select("SELECT COALESCE(SUM(di.subtotal), 0) FROM doc d "
            + "JOIN doc_item di ON di.doc_id = d.id "
            + "WHERE d.status = 'APPROVED' AND d.type = #{type} "
            + "AND d.approved_at >= #{start} AND d.approved_at < #{end}")
    BigDecimal todayAmount(@Param("type") String type,
                           @Param("start") LocalDateTime start,
                           @Param("end") LocalDateTime end);

    /**
     * 库存总金额：Σ（各商品当前库存余额 × 参考单价），实时值，按全部仓库汇总。
     * 无余额行的商品库存余额为 0，不影响求和。
     */
    @Select("SELECT COALESCE(SUM(b.quantity * p.reference_price), 0) "
            + "FROM stock_balance b JOIN product p ON p.id = b.product_id")
    BigDecimal stockTotalAmount();
}
