package com.example.inventory.auth;

import com.example.inventory.user.User;
import com.example.inventory.user.UserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 预置操作员与管理员账号。口令取自 app.bootstrap.*：默认使用配置文件里的
 * 本机演示口令，部署时用 INVENTORY_ADMIN_PASSWORD / INVENTORY_OPERATOR_PASSWORD
 * 覆盖；仅在 sys_user 为空时写入，避免重启覆盖已改过的密码。
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Value("${app.bootstrap.admin-password:}")
    private String adminPassword;

    @Value("${app.bootstrap.operator-password:}")
    private String operatorPassword;

    public DataInitializer(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminPassword == null || adminPassword.isBlank()
                || operatorPassword == null || operatorPassword.isBlank()) {
            return;
        }
        if (userMapper.count() == 0) {
            insert("admin", adminPassword, "ADMIN");
            insert("operator", operatorPassword, "OPERATOR");
        }
    }

    private void insert(String username, String password, String role) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setRole(role);
        user.setEnabled(1);
        userMapper.insert(user);
    }
}
