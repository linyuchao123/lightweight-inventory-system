package com.example.inventory.document;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DocumentItemMapper {

    String COLUMNS = "id, doc_id, product_id, quantity, unit_price, subtotal";

    @Insert("<script>INSERT INTO doc_item(doc_id, product_id, quantity, unit_price, subtotal) VALUES "
            + "<foreach collection='items' item='i' separator=','>"
            + "(#{i.docId}, #{i.productId}, #{i.quantity}, #{i.unitPrice}, #{i.subtotal})"
            + "</foreach></script>")
    int insertAll(@Param("items") List<DocumentItem> items);

    @Select("SELECT " + COLUMNS + " FROM doc_item WHERE doc_id = #{docId} ORDER BY id")
    List<DocumentItem> findByDocId(@Param("docId") long docId);

    @Delete("DELETE FROM doc_item WHERE doc_id = #{docId}")
    int deleteByDocId(@Param("docId") long docId);
}
