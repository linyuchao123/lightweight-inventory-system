package com.example.inventory.dashboard;

import com.example.inventory.stock.StockMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** 经营看板汇总：预警商品数量直接复用库存预警查询，保证两处口径完全一致。 */
@Service
public class DashboardService {

    private final DashboardMapper dashboardMapper;
    private final StockMapper stockMapper;

    public DashboardService(DashboardMapper dashboardMapper, StockMapper stockMapper) {
        this.dashboardMapper = dashboardMapper;
        this.stockMapper = stockMapper;
    }

    public Map<String, Object> summary() {
        // 「今日」按 JVM 本地时间的自然日 [00:00, 次日 00:00) 归属，与单号日期同源。
        LocalDate today = LocalDate.now();
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayInboundAmount", dashboardMapper.todayAmount("PURCHASE", start, end));
        result.put("todayOutboundAmount", dashboardMapper.todayAmount("SALES", start, end));
        result.put("stockTotalAmount", dashboardMapper.stockTotalAmount());
        result.put("alertProductCount", stockMapper.alerts().size());
        return result;
    }
}
