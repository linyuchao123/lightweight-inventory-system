package com.example.inventory.audit;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 操作留痕：记录登录、审核、档案变更等系统操作的操作人与时间。
 * 这是与库存流水不同的审计概念，两者不共用数据，也不混用术语。
 */
@Service
public class AuditService {

    public static final String LOGIN = "LOGIN";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String APPROVE = "APPROVE";
    public static final String PRODUCT_CREATE = "PRODUCT_CREATE";
    public static final String PRODUCT_UPDATE = "PRODUCT_UPDATE";
    public static final String PRODUCT_DELETE = "PRODUCT_DELETE";
    public static final String PARTY_CREATE = "PARTY_CREATE";
    public static final String PARTY_UPDATE = "PARTY_UPDATE";
    public static final String PARTY_DELETE = "PARTY_DELETE";
    public static final String WAREHOUSE_CREATE = "WAREHOUSE_CREATE";

    private final AuditMapper auditMapper;

    public AuditService(AuditMapper auditMapper) {
        this.auditMapper = auditMapper;
    }

    /** 在调用方的事务语义内写入：审核失败回滚时，这条留痕也一并回滚。 */
    public void record(String actionType, String operator, String detail) {
        auditMapper.insert(actionType, operator, detail);
    }

    public List<Map<String, Object>> list(String actionType, String startDate, String endDate) {
        return auditMapper.findAll(blankToNull(actionType), blankToNull(startDate), blankToNull(endDate));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
