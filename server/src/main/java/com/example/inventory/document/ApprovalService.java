package com.example.inventory.document;

import com.example.inventory.catalog.ProductMapper;
import com.example.inventory.common.BusinessException;
import com.example.inventory.stock.StockMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审核编排：幂等改状态 → 逐明细改库存 → 写库存流水，三步处于同一事务。
 * 任一步失败整体回滚，草稿状态、库存余额、库存流水都不变。
 */
@Service
public class ApprovalService {

    private final DocumentService documentService;
    private final DocumentMapper documentMapper;
    private final ProductMapper productMapper;
    private final StockMapper stockMapper;

    public ApprovalService(DocumentService documentService, DocumentMapper documentMapper,
                           ProductMapper productMapper, StockMapper stockMapper) {
        this.documentService = documentService;
        this.documentMapper = documentMapper;
        this.productMapper = productMapper;
        this.stockMapper = stockMapper;
    }

    @Transactional
    public Map<String, Object> approve(long id, String approvedBy) {
        Document document = documentService.require(id);
        String type = document.getType();
        boolean inbound = "PURCHASE".equals(type);
        if (!inbound && !"SALES".equals(type)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单据类型不支持审核");
        }

        // ① 幂等状态变更：只有草稿能变已审核，影响行数 0 表示已被审核过（含并发重复审核）。
        if (documentMapper.approveIfDraft(id, approvedBy) == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "单据已审核，不可重复审核");
        }

        List<DocumentItem> items = documentService.itemsOf(id);
        if (items.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单据没有明细，无法审核");
        }

        // ② + ③ 逐明细改库存、写流水。商品不存在或库存不足都会抛异常，触发整体回滚。
        String changeType = inbound ? "IN" : "OUT";
        long warehouseId = document.getWarehouseId();
        for (DocumentItem item : items) {
            long productId = item.getProductId();
            if (productMapper.findById(productId) == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "明细引用的商品不存在，无法审核");
            }
            int delta = inbound ? item.getQuantity() : -item.getQuantity();
            stockMapper.ensureRow(productId, warehouseId);
            int before = stockMapper.lockedQuantity(productId, warehouseId);
            if (stockMapper.addDelta(productId, warehouseId, delta) == 0) {
                throw new BusinessException(HttpStatus.CONFLICT, "库存不足");
            }
            stockMapper.insertLedger(productId, warehouseId, changeType, item.getQuantity(),
                    before, before + delta, document.getDocNo(), approvedBy);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", document.getId());
        result.put("docNo", document.getDocNo());
        result.put("type", type);
        result.put("status", "APPROVED");
        result.put("approvedBy", approvedBy);
        return result;
    }
}
