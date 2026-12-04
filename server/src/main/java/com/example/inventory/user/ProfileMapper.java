package com.example.inventory.user;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProfileMapper {

    @Select("SELECT user_id, real_name, phone, email, note, avatar_path "
            + "FROM user_profile WHERE user_id = #{userId}")
    Profile find(@Param("userId") long userId);

    @Insert("INSERT INTO user_profile(user_id, real_name, phone, email, note, avatar_path) "
            + "VALUES(#{userId}, #{realName}, #{phone}, #{email}, #{note}, #{avatarPath})")
    int insert(Profile profile);

    @Update("UPDATE user_profile SET real_name = #{realName}, phone = #{phone}, "
            + "email = #{email}, note = #{note} WHERE user_id = #{userId}")
    int updateText(Profile profile);

    @Update("UPDATE user_profile SET avatar_path = #{avatarPath} WHERE user_id = #{userId}")
    int updateAvatar(@Param("userId") long userId, @Param("avatarPath") String avatarPath);
}
