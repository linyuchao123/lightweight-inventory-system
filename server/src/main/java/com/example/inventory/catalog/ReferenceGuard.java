package com.example.inventory.catalog;

import org.springframework.stereotype.Component;

/**
 * 四类档案（商品 / 供应商 / 客户 / 仓库）通用的删除前引用检查。
 * 单据明细由 06、08 工单建立，库存流水由 07、09 工单建立；届时在此按档案类型
 * 补上引用查询即可，档案维护接口无需改动。当前阶段尚不存在引用数据。
 */
@Component
public class ReferenceGuard {

    public boolean hasReferences(String archiveType, long archiveId) {
        return false;
    }
}
