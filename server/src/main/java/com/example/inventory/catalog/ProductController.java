package com.example.inventory.catalog;

import com.example.inventory.audit.AuditService;
import com.example.inventory.auth.AdminOnly;
import com.example.inventory.catalog.dto.CreateProductRequest;
import com.example.inventory.catalog.dto.UpdateProductRequest;
import com.example.inventory.common.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductMapper productMapper;
    private final ReferenceGuard referenceGuard;
    private final AuditService auditService;

    public ProductController(ProductMapper productMapper, ReferenceGuard referenceGuard,
                             AuditService auditService) {
        this.productMapper = productMapper;
        this.referenceGuard = referenceGuard;
        this.auditService = auditService;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String keyword) {
        List<Product> products = (keyword == null || keyword.isBlank())
                ? productMapper.findAll()
                : productMapper.search(keyword);
        return products.stream().map(this::toMap).toList();
    }

    @PostMapping
    @AdminOnly
    public Map<String, Object> create(@Valid @RequestBody CreateProductRequest request,
                                      HttpServletRequest httpRequest) {
        if (productMapper.countByCode(request.getCode()) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "商品编码已存在");
        }
        Product product = new Product();
        product.setCode(request.getCode());
        fill(product, request.getName(), request.getSpec(), request.getUnit(),
                request.getReferencePrice(), request.getSafetyStock());
        productMapper.insert(product);
        auditService.record(AuditService.PRODUCT_CREATE, username(httpRequest),
                "新增商品 " + product.getCode());
        return toMap(product);
    }

    @PutMapping("/{id}")
    @AdminOnly
    public Map<String, Object> update(@PathVariable long id,
                                      @Valid @RequestBody UpdateProductRequest request,
                                      HttpServletRequest httpRequest) {
        Product product = productMapper.findById(id);
        if (product == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "商品不存在");
        }
        fill(product, request.getName(), request.getSpec(), request.getUnit(),
                request.getReferencePrice(), request.getSafetyStock());
        productMapper.update(product);
        auditService.record(AuditService.PRODUCT_UPDATE, username(httpRequest),
                "修改商品 " + product.getCode());
        return toMap(product);
    }

    @DeleteMapping("/{id}")
    @AdminOnly
    public Map<String, Object> delete(@PathVariable long id, HttpServletRequest httpRequest) {
        if (productMapper.countById(id) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "商品不存在");
        }
        if (referenceGuard.hasReferences("product", id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "该商品已被单据或库存流水引用，请先处理关联单据");
        }
        productMapper.delete(id);
        auditService.record(AuditService.PRODUCT_DELETE, username(httpRequest),
                "删除商品 #" + id);
        return Map.of("id", id, "message", "已删除");
    }

    private void fill(Product product, String name, String spec, String unit,
                      java.math.BigDecimal referencePrice, Integer safetyStock) {
        product.setName(name);
        product.setSpec(spec == null ? "" : spec);
        product.setUnit(unit == null ? "" : unit);
        product.setReferencePrice(referencePrice);
        product.setSafetyStock(safetyStock);
    }

    private Map<String, Object> toMap(Product product) {
        return Map.of(
                "id", product.getId(),
                "code", product.getCode(),
                "name", product.getName(),
                "spec", product.getSpec(),
                "unit", product.getUnit(),
                "referencePrice", product.getReferencePrice(),
                "safetyStock", product.getSafetyStock());
    }

    private String username(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("username"));
    }
}
