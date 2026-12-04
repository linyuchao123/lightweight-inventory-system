package com.example.inventory.user;

import com.example.inventory.audit.AuditService;
import com.example.inventory.common.BusinessException;
import com.example.inventory.user.dto.UpdateProfileRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 个人中心：只操作当前登录账号自己的资料，角色字段不接受任何入参。 */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final Path AVATAR_DIR = Path.of("uploads", "avatars");

    private final ProfileMapper profileMapper;
    private final UserMapper userMapper;
    private final AuditService auditService;

    public ProfileController(ProfileMapper profileMapper, UserMapper userMapper, AuditService auditService) {
        this.profileMapper = profileMapper;
        this.userMapper = userMapper;
        this.auditService = auditService;
    }

    @GetMapping
    public Map<String, Object> get(HttpServletRequest request) {
        User user = currentUser(request);
        Profile profile = profileMapper.find(user.getId());
        if (profile == null) {
            profile = new Profile();
            profile.setUserId(user.getId());
            profileMapper.insert(profile);
        }
        return view(profile, user);
    }

    @PutMapping
    public Map<String, Object> update(@RequestBody UpdateProfileRequest request,
                                      HttpServletRequest httpRequest) {
        User user = currentUser(httpRequest);
        Profile profile = ensureProfile(user);
        profile.setRealName(trim(request.getRealName(), 64));
        profile.setPhone(trim(request.getPhone(), 32));
        profile.setEmail(trim(request.getEmail(), 128));
        profile.setNote(trim(request.getNote(), 255));
        profileMapper.updateText(profile);
        auditService.record(AuditService.PROFILE_UPDATE, user.getUsername(), "更新个人资料");
        return view(profile, user);
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadAvatar(@RequestPart("file") MultipartFile file,
                                            HttpServletRequest httpRequest) throws IOException {
        if (file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请选择图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "图片不能超过 5 MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !IMAGE_TYPES.contains(contentType)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "仅支持 PNG / JPEG / WebP / GIF 图片");
        }
        User user = currentUser(httpRequest);
        Files.createDirectories(AVATAR_DIR);
        String filename = user.getId() + "-" + UUID.randomUUID().toString().replace("-", "")
                + extension(contentType);
        Path target = AVATAR_DIR.resolve(filename);
        try (var input = file.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
        String avatarPath = "/uploads/avatars/" + filename;
        Profile profile = ensureProfile(user);
        String oldPath = profile.getAvatarPath();
        profileMapper.updateAvatar(user.getId(), avatarPath);
        profile.setAvatarPath(avatarPath);
        if (oldPath != null && oldPath.startsWith("/uploads/avatars/")) {
            try {
                Files.deleteIfExists(Path.of(oldPath.substring(1)));
            } catch (IOException ignored) {
                // 旧头像清理失败不影响本次上传结果
            }
        }
        auditService.record(AuditService.PROFILE_UPDATE, user.getUsername(), "更新个人头像");
        return view(profile, user);
    }

    private User currentUser(HttpServletRequest request) {
        String username = String.valueOf(request.getAttribute("username"));
        User user = userMapper.findByUsername(username);
        if (user == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "账号不存在");
        }
        return user;
    }

    private Profile ensureProfile(User user) {
        Profile profile = profileMapper.find(user.getId());
        if (profile == null) {
            profile = new Profile();
            profile.setUserId(user.getId());
            profileMapper.insert(profile);
        }
        return profile;
    }

    private Map<String, Object> view(Profile profile, User user) {
        return Map.of(
                "username", user.getUsername(),
                "role", user.getRole(),
                "realName", profile.getRealName(),
                "phone", profile.getPhone(),
                "email", profile.getEmail(),
                "note", profile.getNote(),
                "avatarPath", profile.getAvatarPath());
    }

    private String trim(String value, int max) {
        String safe = value == null ? "" : value.trim();
        return safe.length() > max ? safe.substring(0, max) : safe;
    }

    private String extension(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> ".png";
        };
    }
}
