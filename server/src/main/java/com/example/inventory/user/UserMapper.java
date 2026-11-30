package com.example.inventory.user;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface UserMapper {

    @Select("SELECT id, username, password_hash, role, enabled FROM sys_user WHERE username = #{username}")
    User findByUsername(String username);

    @Insert("INSERT INTO sys_user(username, password_hash, role, enabled) "
            + "VALUES(#{username}, #{passwordHash}, #{role}, #{enabled})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Select("SELECT COUNT(*) FROM sys_user")
    long count();

    @Select("SELECT id, username, role, enabled FROM sys_user ORDER BY id")
    List<User> findAll();

    @Select("SELECT COUNT(*) FROM sys_user WHERE id = #{id}")
    long countById(@Param("id") long id);

    @Update("UPDATE sys_user SET enabled = 0 WHERE id = #{id}")
    int disable(@Param("id") long id);
}
