package com.example.inventory.document;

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

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String type,
                                           @RequestParam(required = false) String status,
                                           HttpServletRequest request) {
        return documentService.list(type, status, username(request), role(request));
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

    private String username(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("username"));
    }

    private String role(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("role"));
    }
}
