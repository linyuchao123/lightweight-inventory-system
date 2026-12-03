package com.example.inventory.dashboard;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

/** 经营看板三项金额的查询口径；今日按审核时间归属自然日，草稿不计入。 */
@Mapper
public interface DashboardMapper {

    /**
     * 今日入库金额：按审核时间归属当日、已审核的采购入库单明细金额之和。
     * 草稿状态不是 APPROVED 且 approved_at 为空，天然不计入。
     */
    @Select("SELECT COALESCE(SUM(di.subtotal), 0) FROM doc d "
            + "JOIN doc_item di ON di.doc_id = d.id "
            + "WHERE d.status = 'APPROVED' AND d.type = 'PURCHASE' "
            + "AND DATE(d.approved_at) = CURDATE()")
    BigDecimal todayInboundAmount();

    /** 今日出库金额：按审核时间归属当日、已审核的销售出库单明细金额之和。 */
    @Select("SELECT COALESCE(SUM(di.subtotal), 0) FROM doc d "
            + "JOIN doc_item di ON di.doc_id = d.id "
            + "WHERE d.status = 'APPROVED' AND d.type = 'SALES' "
            + "AND DATE(d.approved_at) = CURDATE()")
    BigDecimal todayOutboundAmount();

    /**
     * 库存总金额：Σ（各商品当前库存余额 × 参考单价），实时值，按全部仓库汇总。
     * 无余额行的商品库存余额为 0，不影响求和。
     */
    @Select("SELECT COALESCE(SUM(b.quantity * p.reference_price), 0) "
            + "FROM stock_balance b JOIN product p ON p.id = b.product_id")
    BigDecimal stockTotalAmount();
}
