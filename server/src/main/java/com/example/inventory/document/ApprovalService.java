package com.example.inventory.document;

import com.example.inventory.audit.AuditService;
import com.example.inventory.catalog.ProductMapper;
import com.example.inventory.common.BusinessException;
import com.example.inventory.stock.StockMapper;
import org.springframework.dao.DuplicateKeyException;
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
    private final AuditService auditService;

    public ApprovalService(DocumentService documentService, DocumentMapper documentMapper,
                           ProductMapper productMapper, StockMapper stockMapper,
                           AuditService auditService) {
        this.documentService = documentService;
        this.documentMapper = documentMapper;
        this.productMapper = productMapper;
        this.stockMapper = stockMapper;
        this.auditService = auditService;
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
            int quantity = item.getQuantity();
            int delta = inbound ? quantity : -quantity;

            // 条件原子增减是防超卖落点：先 UPDATE 拿行锁，锁顺序统一，避免并发死锁。
            // 影响行数 0：出库即库存不足；入库说明尚无余额行。
            if (stockMapper.addDelta(productId, warehouseId, delta) == 0) {
                if (!inbound) {
                    throw new BusinessException(HttpStatus.CONFLICT, "库存不足");
                }
                try {
                    stockMapper.insertBalance(productId, warehouseId, quantity);
                } catch (DuplicateKeyException e) {
                    // 并发下另一事务已建行，改为在其结果上继续累加。
                    if (stockMapper.addDelta(productId, warehouseId, delta) == 0) {
                        throw new BusinessException(HttpStatus.CONFLICT, "库存更新失败，请重试");
                    }
                }
            }

            // 当前读变动后余额（本事务已持有该行 X 锁），倒推变动前余额后写流水。
            Integer after = stockMapper.lockedQuantity(productId, warehouseId);
            int afterQty = after == null ? 0 : after;
            stockMapper.insertLedger(productId, warehouseId, changeType, quantity,
                    afterQty - delta, afterQty, document.getDocNo(), approvedBy);
        }

        // 审核成功后写操作留痕；它与库存流水是不同的审计概念。
        // 放在同一事务内：审核失败回滚时，这条留痕也一并回滚。
        String docLabel = inbound ? "采购入库单" : "销售出库单";
        auditService.record(AuditService.APPROVE, approvedBy,
                "审核" + docLabel + " " + document.getDocNo());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", document.getId());
        result.put("docNo", document.getDocNo());
        result.put("type", type);
        result.put("status", "APPROVED");
        result.put("approvedBy", approvedBy);
        return result;
    }
}
