package com.example.inventory.catalog;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface WarehouseMapper {

    String COLUMNS = "id, code, name, location, is_default";

    @Select("SELECT " + COLUMNS + " FROM warehouse ORDER BY id")
    @Results(id = "warehouseResult", value = {
            @Result(column = "id", property = "id"),
            @Result(column = "code", property = "code"),
            @Result(column = "name", property = "name"),
            @Result(column = "location", property = "location"),
            @Result(column = "is_default", property = "isDefault")
    })
    List<Warehouse> findAll();

    @Select("SELECT " + COLUMNS + " FROM warehouse "
            + "WHERE name LIKE CONCAT('%', #{keyword}, '%') ORDER BY id")
    @ResultMap("warehouseResult")
    List<Warehouse> search(@Param("keyword") String keyword);

    @Select("SELECT " + COLUMNS + " FROM warehouse WHERE id = #{id}")
    @ResultMap("warehouseResult")
    Warehouse findById(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM warehouse WHERE code = #{code}")
    long countByCode(@Param("code") String code);

    @Insert("INSERT INTO warehouse(code, name, location, is_default) "
            + "VALUES(#{code}, #{name}, #{location}, #{isDefault})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Warehouse warehouse);
}
