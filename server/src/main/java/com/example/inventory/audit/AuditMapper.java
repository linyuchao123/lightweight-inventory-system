package com.example.inventory.audit;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/** 操作留痕的数据访问；与库存流水表 stock_ledger 完全独立。 */
@Mapper
public interface AuditMapper {

    @Insert("INSERT INTO audit_log(action_type, operator, detail) "
            + "VALUES(#{actionType}, #{operator}, #{detail})")
    int insert(@Param("actionType") String actionType,
               @Param("operator") String operator,
               @Param("detail") String detail);

    /** 按操作类型与自然日范围筛选，最新记录在前。 */
    @Select("<script>SELECT id, action_type AS actionType, operator, detail, "
            + "created_at AS createdAt FROM audit_log WHERE 1 = 1 "
            + "<if test='actionType != null'> AND action_type = #{actionType}</if> "
            + "<if test='startDate != null'> AND DATE(created_at) &gt;= #{startDate}</if> "
            + "<if test='endDate != null'> AND DATE(created_at) &lt;= #{endDate}</if> "
            + "ORDER BY id DESC</script>")
    List<Map<String, Object>> findAll(@Param("actionType") String actionType,
                                       @Param("startDate") String startDate,
                                       @Param("endDate") String endDate);
}
