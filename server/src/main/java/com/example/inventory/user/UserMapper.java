package com.example.inventory.user;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("SELECT id, username, password_hash, role, enabled FROM sys_user WHERE username = #{username}")
    User findByUsername(String username);

    @Insert("INSERT INTO sys_user(username, password_hash, role, enabled) "
            + "VALUES(#{username}, #{passwordHash}, #{role}, #{enabled})")
    int insert(User user);

    @Select("SELECT COUNT(*) FROM sys_user")
    long count();
}
