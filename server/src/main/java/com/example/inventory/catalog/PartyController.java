package com.example.inventory.catalog;

import com.example.inventory.audit.AuditService;
import com.example.inventory.auth.AdminOnly;
import com.example.inventory.catalog.dto.CreatePartyRequest;
import com.example.inventory.catalog.dto.UpdatePartyRequest;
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
@RequestMapping("/api/parties")
public class PartyController {

    private static final List<String> TYPES = List.of("SUPPLIER", "CUSTOMER");

    private final PartyMapper partyMapper;
    private final ReferenceGuard referenceGuard;
    private final AuditService auditService;

    public PartyController(PartyMapper partyMapper, ReferenceGuard referenceGuard,
                           AuditService auditService) {
        this.partyMapper = partyMapper;
        this.referenceGuard = referenceGuard;
        this.auditService = auditService;
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String type,
                                          @RequestParam(required = false) String keyword) {
        boolean hasType = type != null && !type.isBlank();
        if (hasType && !TYPES.contains(type)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "档案类型只能是 SUPPLIER 或 CUSTOMER");
        }
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        List<Party> parties;
        if (hasType && hasKeyword) {
            parties = partyMapper.search(type, keyword);
        } else if (hasType) {
            parties = partyMapper.findByType(type);
        } else if (hasKeyword) {
            parties = partyMapper.searchAll(keyword);
        } else {
            parties = partyMapper.findAll();
        }
        return parties.stream().map(this::toMap).toList();
    }

    @PostMapping
    @AdminOnly
    public Map<String, Object> create(@Valid @RequestBody CreatePartyRequest request,
                                      HttpServletRequest httpRequest) {
        Party party = new Party();
        party.setType(request.getType());
        fill(party, request.getName(), request.getContact(), request.getPhone());
        partyMapper.insert(party);
        auditService.record(AuditService.PARTY_CREATE, username(httpRequest),
                "新增档案 " + party.getName());
        return toMap(party);
    }

    @PutMapping("/{id}")
    @AdminOnly
    public Map<String, Object> update(@PathVariable long id,
                                      @Valid @RequestBody UpdatePartyRequest request,
                                      HttpServletRequest httpRequest) {
        Party party = partyMapper.findById(id);
        if (party == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "档案不存在");
        }
        fill(party, request.getName(), request.getContact(), request.getPhone());
        partyMapper.update(party);
        auditService.record(AuditService.PARTY_UPDATE, username(httpRequest),
                "修改档案 " + party.getName());
        return toMap(party);
    }

    @DeleteMapping("/{id}")
    @AdminOnly
    public Map<String, Object> delete(@PathVariable long id, HttpServletRequest httpRequest) {
        Party party = partyMapper.findById(id);
        if (party == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "档案不存在");
        }
        String archiveType = "SUPPLIER".equals(party.getType()) ? "supplier" : "customer";
        if (referenceGuard.hasReferences(archiveType, id)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "该档案已被单据引用，请先处理关联单据");
        }
        partyMapper.delete(id);
        auditService.record(AuditService.PARTY_DELETE, username(httpRequest),
                "删除档案 #" + id);
        return Map.of("id", id, "message", "已删除");
    }

    private void fill(Party party, String name, String contact, String phone) {
        party.setName(name);
        party.setContact(contact == null ? "" : contact);
        party.setPhone(phone == null ? "" : phone);
    }

    private Map<String, Object> toMap(Party party) {
        return Map.of(
                "id", party.getId(),
                "type", party.getType(),
                "name", party.getName(),
                "contact", party.getContact(),
                "phone", party.getPhone());
    }

    private String username(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("username"));
    }
}
