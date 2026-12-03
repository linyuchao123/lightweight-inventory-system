package com.example.inventory.document;

import com.example.inventory.auth.AdminOnly;
import com.example.inventory.document.dto.SaveDocumentRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final ApprovalService approvalService;

    public DocumentController(DocumentService documentService, ApprovalService approvalService) {
        this.documentService = documentService;
        this.approvalService = approvalService;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String type,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String docNo,
                                           HttpServletRequest request) {
        return documentService.list(type, status, docNo, username(request), role(request));
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable long id, HttpServletRequest request) {
        return documentService.detailFor(id, username(request), role(request));
    }

    @PostMapping
    public Map<String, Object> create(@Valid @RequestBody SaveDocumentRequest body,
                                      HttpServletRequest request) {
        return documentService.create(body, username(request));
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable long id,
                                       @Valid @RequestBody SaveDocumentRequest body,
                                       HttpServletRequest request) {
        return documentService.update(id, body, username(request));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable long id, HttpServletRequest request) {
        documentService.delete(id, username(request));
        return Map.of("id", id, "message", "已删除");
    }

    /** 管理员审核：草稿 → 已审核，同时改库存并写流水；操作员无权访问。 */
    @PostMapping("/{id}/approve")
    @AdminOnly
    public Map<String, Object> approve(@PathVariable long id, HttpServletRequest request) {
        return approvalService.approve(id, username(request));
    }

    private String username(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("username"));
    }

    private String role(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("role"));
    }
}
