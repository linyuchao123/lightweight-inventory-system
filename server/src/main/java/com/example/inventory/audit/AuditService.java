package com.example.inventory.audit;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 操作留痕：记录登录、审核、档案变更、账号变更等系统操作的操作人与时间。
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
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_DISABLE = "USER_DISABLE";
    public static final String PROFILE_UPDATE = "PROFILE_UPDATE";

    private static final int OPERATOR_MAX = 64;
    private static final int DETAIL_MAX = 255;

    private final AuditMapper auditMapper;

    public AuditService(AuditMapper auditMapper) {
        this.auditMapper = auditMapper;
    }

    /**
     * 在调用方的事务语义内写入：审核失败回滚时，这条留痕也一并回滚。
     * 登录失败时用户名来自未认证输入，长度不受控，按列宽安全截断，避免写入失败变成 500。
     */
    public void record(String actionType, String operator, String detail) {
        auditMapper.insert(actionType, truncate(operator, OPERATOR_MAX), truncate(detail, DETAIL_MAX));
    }

    public List<Map<String, Object>> list(String actionType, String startDate, String endDate) {
        return auditMapper.findAll(blankToNull(actionType), blankToNull(startDate), blankToNull(endDate));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
