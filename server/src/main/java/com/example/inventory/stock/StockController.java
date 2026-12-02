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

    @GetMapping("/ledgers")
    public List<Map<String, Object>> ledgers(@RequestParam(required = false) String docNo,
                                              @RequestParam(required = false) Long productId) {
        return stockMapper.ledgers(docNo, productId);
    }
}
