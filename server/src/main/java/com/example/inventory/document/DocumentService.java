package com.example.inventory.document;

import com.example.inventory.catalog.Party;
import com.example.inventory.catalog.PartyMapper;
import com.example.inventory.catalog.Product;
import com.example.inventory.catalog.ProductMapper;
import com.example.inventory.catalog.Warehouse;
import com.example.inventory.catalog.WarehouseMapper;
import com.example.inventory.document.dto.SaveDocumentRequest;
import com.example.inventory.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DocumentService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final DocumentMapper documentMapper;
    private final DocumentItemMapper itemMapper;
    private final DocSeqMapper seqMapper;
    private final PartyMapper partyMapper;
    private final WarehouseMapper warehouseMapper;
    private final ProductMapper productMapper;

    public DocumentService(DocumentMapper documentMapper, DocumentItemMapper itemMapper,
                           DocSeqMapper seqMapper, PartyMapper partyMapper,
                           WarehouseMapper warehouseMapper, ProductMapper productMapper) {
        this.documentMapper = documentMapper;
        this.itemMapper = itemMapper;
        this.seqMapper = seqMapper;
        this.partyMapper = partyMapper;
        this.warehouseMapper = warehouseMapper;
        this.productMapper = productMapper;
    }

    @Transactional
    public Map<String, Object> create(SaveDocumentRequest request, String username) {
        String requestId = normalize(request.getRequestId());
        if (requestId != null) {
            Document existing = documentMapper.findByRequestId(requestId);
            if (existing != null) {
                return detail(existing);
            }
        }
        validateReferences(request);
        List<DocumentItem> items = buildItems(null, request);
        BigDecimal total = totalOf(items);

        // 先取序号再 insert：insert 的 useGeneratedKeys 也会改写 LAST_INSERT_ID。
        String day = LocalDate.now().format(DAY);
        seqMapper.bump(day, request.getType());
        long sequence = seqMapper.currentSeq();
        String prefix = "PURCHASE".equals(request.getType()) ? "PO" : "SO";
        String docNo = prefix + day + String.format("%04d", sequence);

        Document document = new Document();
        document.setDocNo(docNo);
        document.setType(request.getType());
        document.setPartyId(request.getPartyId());
        document.setWarehouseId(request.getWarehouseId());
        document.setStatus("DRAFT");
        document.setTotalAmount(total);
        document.setRequestId(requestId);
        document.setCreatedBy(username);
        try {
            documentMapper.insert(document);
        } catch (DuplicateKeyException e) {
            if (requestId != null) {
                Document existing = documentMapper.findByRequestId(requestId);
                if (existing != null) {
                    return detail(existing);
                }
            }
            throw e;
        }
        for (DocumentItem item : items) {
            item.setDocId(document.getId());
        }
        itemMapper.insertAll(items);
        return detail(document);
    }

    public List<Map<String, Object>> list(String type, String status, String docNo,
                                          String username, String role) {
        String creator = "ADMIN".equals(role) ? null : username;
        return documentMapper.findAll(blankToNull(type), blankToNull(status), blankToNull(docNo), creator)
                .stream().map(this::summary).toList();
    }

    public Map<String, Object> detailFor(long id, String username, String role) {
        Document document = require(id);
        if (!"ADMIN".equals(role) && !document.getCreatedBy().equals(username)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "只能查看自己创建的单据");
        }
        return detail(document);
    }

    @Transactional
    public Map<String, Object> update(long id, SaveDocumentRequest request, String username) {
        Document document = require(id);
        assertEditable(document, username);
        if (!document.getType().equals(request.getType())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单据类型不可修改");
        }
        validateReferences(request);
        List<DocumentItem> items = buildItems(id, request);
        BigDecimal total = totalOf(items);

        document.setPartyId(request.getPartyId());
        document.setWarehouseId(request.getWarehouseId());
        document.setTotalAmount(total);
        documentMapper.updateDraft(document);
        itemMapper.deleteByDocId(id);
        itemMapper.insertAll(items);
        return detail(document);
    }

    @Transactional
    public void delete(long id, String username) {
        Document document = require(id);
        assertEditable(document, username);
        itemMapper.deleteByDocId(id);
        documentMapper.delete(id);
    }

    /** 供 07 / 09 审核复用：只取单头，不做可见性过滤。 */
    public Document require(long id) {
        Document document = documentMapper.findById(id);
        if (document == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "单据不存在");
        }
        return document;
    }

    public List<DocumentItem> itemsOf(long id) {
        return itemMapper.findByDocId(id);
    }

    private void assertEditable(Document document, String username) {
        if (!"DRAFT".equals(document.getStatus())) {
            throw new BusinessException(HttpStatus.CONFLICT, "已审核单据不可修改或删除");
        }
        if (!document.getCreatedBy().equals(username)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "只能修改自己创建的草稿");
        }
    }

    private void validateReferences(SaveDocumentRequest request) {
        Party party = partyMapper.findById(request.getPartyId());
        if (party == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "供应商或客户不存在");
        }
        String expected = "PURCHASE".equals(request.getType()) ? "SUPPLIER" : "CUSTOMER";
        if (!expected.equals(party.getType())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "单据类型与往来单位类型不匹配");
        }
        Warehouse warehouse = warehouseMapper.findById(request.getWarehouseId());
        if (warehouse == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "仓库不存在");
        }
        for (SaveDocumentRequest.Item item : request.getItems()) {
            Product product = productMapper.findById(item.getProductId());
            if (product == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "商品不存在");
            }
        }
    }

    private List<DocumentItem> buildItems(Long docId, SaveDocumentRequest request) {
        return request.getItems().stream().map(line -> {
            DocumentItem item = new DocumentItem();
            item.setDocId(docId);
            item.setProductId(line.getProductId());
            item.setQuantity(line.getQuantity());
            item.setUnitPrice(line.getUnitPrice().setScale(2, RoundingMode.HALF_UP));
            item.setSubtotal(line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP));
            return item;
        }).toList();
    }

    private BigDecimal totalOf(List<DocumentItem> items) {
        return items.stream().map(DocumentItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    private Map<String, Object> summary(Document document) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", document.getId());
        result.put("docNo", document.getDocNo());
        result.put("type", document.getType());
        result.put("partyId", document.getPartyId());
        result.put("warehouseId", document.getWarehouseId());
        result.put("status", document.getStatus());
        result.put("totalAmount", document.getTotalAmount());
        result.put("createdBy", document.getCreatedBy());
        result.put("approvedBy", document.getApprovedBy());
        return result;
    }

    private Map<String, Object> detail(Document document) {
        Map<String, Object> result = summary(document);
        List<Map<String, Object>> items = itemMapper.findByDocId(document.getId()).stream()
                .map(item -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", item.getId());
                    row.put("productId", item.getProductId());
                    row.put("quantity", item.getQuantity());
                    row.put("unitPrice", item.getUnitPrice());
                    row.put("subtotal", item.getSubtotal());
                    return row;
                }).toList();
        result.put("items", items);
        return result;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
