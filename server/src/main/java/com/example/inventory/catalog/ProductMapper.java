package com.example.inventory.catalog;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ProductMapper {

    String COLUMNS = "id, code, name, spec, unit, reference_price, safety_stock";

    @Select("SELECT " + COLUMNS + " FROM product ORDER BY id")
    List<Product> findAll();

    @Select("SELECT " + COLUMNS + " FROM product WHERE name LIKE CONCAT('%', #{keyword}, '%') ORDER BY id")
    List<Product> search(@Param("keyword") String keyword);

    @Select("SELECT " + COLUMNS + " FROM product WHERE id = #{id}")
    Product findById(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM product WHERE code = #{code}")
    long countByCode(@Param("code") String code);

    @Select("SELECT COUNT(*) FROM product WHERE id = #{id}")
    long countById(@Param("id") long id);

    @Insert("INSERT INTO product(code, name, spec, unit, reference_price, safety_stock) "
            + "VALUES(#{code}, #{name}, #{spec}, #{unit}, #{referencePrice}, #{safetyStock})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Product product);

    @Update("UPDATE product SET name=#{name}, spec=#{spec}, unit=#{unit}, "
            + "reference_price=#{referencePrice}, safety_stock=#{safetyStock} WHERE id=#{id}")
    int update(Product product);

    @Delete("DELETE FROM product WHERE id = #{id}")
    int delete(@Param("id") long id);
}
