package com.example.inventory.user;

import com.example.inventory.audit.AuditService;
import com.example.inventory.auth.AdminOnly;
import com.example.inventory.common.BusinessException;
import com.example.inventory.user.dto.CreateUserRequest;
import com.example.inventory.user.dto.UpdateEnabledRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@AdminOnly
public class UserController {

    private static final List<String> ROLES = List.of("ADMIN", "OPERATOR");

    private final UserMapper userMapper;
    private final AuditService auditService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public UserController(UserMapper userMapper, AuditService auditService) {
        this.userMapper = userMapper;
        this.auditService = auditService;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return userMapper.findAll().stream()
                .map(user -> Map.<String, Object>of(
                        "id", user.getId(),
                        "username", user.getUsername(),
                        "role", user.getRole(),
                        "enabled", user.getEnabled()))
                .toList();
    }

    @PostMapping
    public Map<String, Object> create(@Valid @RequestBody CreateUserRequest request,
                                      HttpServletRequest httpRequest) {
        if (userMapper.findByUsername(request.getUsername()) != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "用户名已存在");
        }
        if (!ROLES.contains(request.getRole())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "角色只能是 ADMIN 或 OPERATOR");
        }
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPasswordHash(encoder.encode(request.getPassword()));
        user.setRole(request.getRole());
        user.setEnabled(1);
        userMapper.insert(user);
        auditService.record(AuditService.USER_CREATE, username(httpRequest),
                "新增账号 " + request.getUsername());
        return Map.of("id", user.getId(), "username", user.getUsername(),
                "role", user.getRole(), "enabled", 1);
    }

    @PatchMapping("/{id}/enabled")
    public Map<String, Object> disable(@PathVariable long id,
                                       @Valid @RequestBody UpdateEnabledRequest request,
                                       HttpServletRequest httpRequest) {
        if (userMapper.countById(id) == 0) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        if (Boolean.TRUE.equals(request.getEnabled())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "本系统仅支持停用账号，不提供重新启用");
        }
        userMapper.disable(id);
        auditService.record(AuditService.USER_DISABLE, username(httpRequest),
                "停用账号 #" + id);
        return Map.of("id", id, "enabled", 0);
    }

    private String username(HttpServletRequest request) {
        return String.valueOf(request.getAttribute("username"));
    }
}
