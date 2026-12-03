package com.example.inventory.auth;

import com.example.inventory.audit.AuditService;
import com.example.inventory.common.BusinessException;
import com.example.inventory.user.User;
import com.example.inventory.user.UserMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class AuthService {

    /** 操作员与管理员共用的功能入口：单据、库存、流水、预警（按 2.3 权限矩阵两者皆可用）。 */
    private static final List<String> COMMON_MENUS = List.of("orders", "stock", "ledger", "alerts");

    /** 仅管理员可见：经营看板、档案维护、单据审核、用户管理、操作留痕。 */
    private static final List<String> ADMIN_ONLY_MENUS =
            List.of("dashboard", "catalog", "approval", "users", "audit");

    private final UserMapper userMapper;
    private final JwtService jwtService;
    private final AuditService auditService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(UserMapper userMapper, JwtService jwtService, AuditService auditService) {
        this.userMapper = userMapper;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    public Map<String, Object> login(String username, String password) {
        User user = userMapper.findByUsername(username);
        if (user == null || !encoder.matches(password, user.getPasswordHash())) {
            auditService.record(AuditService.LOGIN_FAILED, username, "登录失败：用户名或密码错误");
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getEnabled() == null || user.getEnabled() == 0) {
            auditService.record(AuditService.LOGIN_FAILED, username, "登录失败：账号已停用");
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "账号已停用，请联系管理员");
        }
        String token = jwtService.issue(user.getUsername(), user.getRole());
        auditService.record(AuditService.LOGIN, username, "登录成功");
        return Map.of(
                "token", token,
                "username", user.getUsername(),
                "role", user.getRole(),
                "menus", menusFor(user.getRole()));
    }

    public Map<String, Object> currentUser(String username, String role) {
        return Map.of("username", username, "role", role, "menus", menusFor(role));
    }

    public static List<String> menusFor(String role) {
        if ("ADMIN".equals(role)) {
            return Stream.concat(COMMON_MENUS.stream(), ADMIN_ONLY_MENUS.stream()).toList();
        }
        return COMMON_MENUS;
    }
}
