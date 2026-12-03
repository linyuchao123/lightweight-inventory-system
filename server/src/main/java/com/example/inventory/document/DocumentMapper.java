package com.example.inventory.document;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface DocumentMapper {

    String COLUMNS = "id, doc_no, type, party_id, warehouse_id, status, total_amount, "
            + "request_id, created_by, created_at, approved_by, approved_at";

    @Select("SELECT " + COLUMNS + " FROM doc WHERE id = #{id}")
    Document findById(@Param("id") long id);

    @Select("SELECT " + COLUMNS + " FROM doc WHERE request_id = #{requestId}")
    Document findByRequestId(@Param("requestId") String requestId);

    @Select("<script>SELECT " + COLUMNS + " FROM doc WHERE 1 = 1 "
            + "<if test='type != null'> AND type = #{type}</if> "
            + "<if test='status != null'> AND status = #{status}</if> "
            + "<if test='docNo != null'> AND doc_no = #{docNo}</if> "
            + "<if test='createdBy != null'> AND created_by = #{createdBy}</if> "
            + "ORDER BY id</script>")
    List<Document> findAll(@Param("type") String type, @Param("status") String status,
                           @Param("docNo") String docNo, @Param("createdBy") String createdBy);

    @Insert("INSERT INTO doc(doc_no, type, party_id, warehouse_id, status, total_amount, request_id, created_by) "
            + "VALUES(#{docNo}, #{type}, #{partyId}, #{warehouseId}, #{status}, "
            + "#{totalAmount}, #{requestId}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Document document);

    @Update("UPDATE doc SET party_id = #{partyId}, warehouse_id = #{warehouseId}, "
            + "total_amount = #{totalAmount} WHERE id = #{id} AND status = 'DRAFT'")
    int updateDraft(Document document);

    /** 幂等状态变更：只有草稿能变为已审核，返回影响行数用于判定并发下谁生效。 */
    @Update("UPDATE doc SET status = 'APPROVED', approved_by = #{approvedBy}, approved_at = NOW() "
            + "WHERE id = #{id} AND status = 'DRAFT'")
    int approveIfDraft(@Param("id") long id, @Param("approvedBy") String approvedBy);

    @Delete("DELETE FROM doc WHERE id = #{id}")
    int delete(@Param("id") long id);
}
