package com.example.inventory.document;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 单号当日序号。借助 MySQL 行锁与 LAST_INSERT_ID 在同一事务 / 连接内原子自增，
 * 保证同一自然日、同一单据类型下并发创建不会重号。
 */
@Mapper
public interface DocSeqMapper {

    @Insert("INSERT INTO doc_seq(day, type, next_val) VALUES(#{day}, #{type}, LAST_INSERT_ID(1)) "
            + "ON DUPLICATE KEY UPDATE next_val = LAST_INSERT_ID(next_val + 1)")
    int bump(@Param("day") String day, @Param("type") String type);

    @Select("SELECT LAST_INSERT_ID()")
    long currentSeq();
}
