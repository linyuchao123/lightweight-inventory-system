package com.example.inventory.catalog;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 档案删除前的引用计数：单据（含草稿）明细、单据单头与库存流水。 */
@Mapper
public interface ReferenceMapper {

    @Select("SELECT COUNT(*) FROM doc_item WHERE product_id = #{id}")
    int productInItems(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM stock_ledger WHERE product_id = #{id}")
    int productInLedger(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM doc WHERE party_id = #{id}")
    int partyInDocs(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM doc WHERE warehouse_id = #{id}")
    int warehouseInDocs(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM stock_ledger WHERE warehouse_id = #{id}")
    int warehouseInLedger(@Param("id") long id);
}
