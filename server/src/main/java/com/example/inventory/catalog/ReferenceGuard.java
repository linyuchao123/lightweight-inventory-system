package com.example.inventory.catalog;

import org.springframework.stereotype.Component;

/**
 * 四类档案（商品 / 供应商 / 客户 / 仓库）通用的删除前引用检查。
 * 单据明细由 06、08 建立，库存流水由 07、09 建立；档案一旦被
 * 单据（含草稿）或库存流水引用，即不允许删除。
 */
@Component
public class ReferenceGuard {

    private final ReferenceMapper referenceMapper;

    public ReferenceGuard(ReferenceMapper referenceMapper) {
        this.referenceMapper = referenceMapper;
    }

    public boolean hasReferences(String archiveType, long archiveId) {
        return switch (archiveType) {
            case "product" -> referenceMapper.productInItems(archiveId) > 0
                    || referenceMapper.productInLedger(archiveId) > 0;
            case "supplier", "customer" -> referenceMapper.partyInDocs(archiveId) > 0;
            case "warehouse" -> referenceMapper.warehouseInDocs(archiveId) > 0
                    || referenceMapper.warehouseInLedger(archiveId) > 0;
            default -> false;
        };
    }
}
