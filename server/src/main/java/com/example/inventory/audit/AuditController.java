package com.example.inventory.audit;

import com.example.inventory.auth.AdminOnly;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 操作留痕查询：仅管理员可查；与库存流水查询是不同接口、不同概念。 */
@RestController
@RequestMapping("/api/audits")
@AdminOnly
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String actionType,
                                           @RequestParam(required = false) String startDate,
                                           @RequestParam(required = false) String endDate) {
        return auditService.list(actionType, startDate, endDate);
    }
}
