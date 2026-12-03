package com.example.inventory.stock;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 库存余额与库存流水查询：管理员与操作员均可查询，只读。 */
@RestController
@RequestMapping("/api/stock")
public class StockController {

    private final StockMapper stockMapper;

    public StockController(StockMapper stockMapper) {
        this.stockMapper = stockMapper;
    }

    @GetMapping("/balances")
    public List<Map<String, Object>> balances(@RequestParam(required = false) Long productId,
                                               @RequestParam(required = false) Long warehouseId) {
        return stockMapper.balances(productId, warehouseId);
    }

    /** 库存预警：管理员与操作员均可查看，依据当前已生效库存余额，草稿不参与。 */
    @GetMapping("/alerts")
    public List<Map<String, Object>> alerts() {
        return stockMapper.alerts();
    }

    @GetMapping("/ledgers")
    public List<Map<String, Object>> ledgers(@RequestParam(required = false) String docNo,
                                              @RequestParam(required = false) Long productId,
                                              @RequestParam(required = false) Long warehouseId,
                                              @RequestParam(required = false) String changeType,
                                              @RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        return stockMapper.ledgers(blankToNull(docNo), productId, warehouseId,
                blankToNull(changeType), blankToNull(startDate), blankToNull(endDate));
    }

    /** 空串不当作筛选条件，避免前端清空输入后查出空结果。 */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
