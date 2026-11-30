package com.example.inventory.catalog;

import com.example.inventory.auth.AdminOnly;
import com.example.inventory.catalog.dto.CreateWarehouseRequest;
import com.example.inventory.common.BusinessException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/warehouses")
public class WarehouseController {

    private final WarehouseMapper warehouseMapper;

    public WarehouseController(WarehouseMapper warehouseMapper) {
        this.warehouseMapper = warehouseMapper;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String keyword) {
        List<Warehouse> warehouses = (keyword == null || keyword.isBlank())
                ? warehouseMapper.findAll()
                : warehouseMapper.search(keyword);
        return warehouses.stream().map(this::toMap).toList();
    }

    @PostMapping
    @AdminOnly
    public Map<String, Object> create(@Valid @RequestBody CreateWarehouseRequest request) {
        if (warehouseMapper.countByCode(request.getCode()) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "仓库编码已存在");
        }
        Warehouse warehouse = new Warehouse();
        warehouse.setCode(request.getCode());
        warehouse.setName(request.getName());
        warehouse.setLocation(request.getLocation() == null ? "" : request.getLocation());
        // 默认主仓库由 WarehouseInitializer 唯一预置，新增仓库一律不设默认。
        warehouse.setIsDefault(0);
        warehouseMapper.insert(warehouse);
        return toMap(warehouse);
    }

    private Map<String, Object> toMap(Warehouse warehouse) {
        return Map.of(
                "id", warehouse.getId(),
                "code", warehouse.getCode(),
                "name", warehouse.getName(),
                "location", warehouse.getLocation(),
                "isDefault", warehouse.getIsDefault());
    }
}
