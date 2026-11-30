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
public interface PartyMapper {

    String COLUMNS = "id, type, name, contact, phone";

    @Select("SELECT " + COLUMNS + " FROM party ORDER BY id")
    List<Party> findAll();

    @Select("SELECT " + COLUMNS + " FROM party WHERE type = #{type} ORDER BY id")
    List<Party> findByType(@Param("type") String type);

    @Select("SELECT " + COLUMNS + " FROM party WHERE type = #{type} "
            + "AND name LIKE CONCAT('%', #{keyword}, '%') ORDER BY id")
    List<Party> search(@Param("type") String type, @Param("keyword") String keyword);

    @Select("SELECT " + COLUMNS + " FROM party WHERE id = #{id}")
    Party findById(@Param("id") long id);

    @Select("SELECT " + COLUMNS + " FROM party "
            + "WHERE name LIKE CONCAT('%', #{keyword}, '%') ORDER BY id")
    List<Party> searchAll(@Param("keyword") String keyword);

    @Insert("INSERT INTO party(type, name, contact, phone) "
            + "VALUES(#{type}, #{name}, #{contact}, #{phone})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Party party);

    @Update("UPDATE party SET name=#{name}, contact=#{contact}, phone=#{phone} WHERE id=#{id}")
    int update(Party party);

    @Delete("DELETE FROM party WHERE id = #{id}")
    int delete(@Param("id") long id);
}
