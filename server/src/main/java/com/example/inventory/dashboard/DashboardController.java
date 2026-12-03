package com.example.inventory.dashboard;

import com.example.inventory.auth.AdminOnly;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 经营看板：仅管理员可查看；四项数字与单据、库存余额、库存流水口径一致。 */
@RestController
@RequestMapping("/api/dashboard")
@AdminOnly
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public Map<String, Object> summary() {
        return dashboardService.summary();
    }
}
