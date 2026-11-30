package com.example.inventory.auth;

import com.example.inventory.common.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内 JWT 服务：签名密钥在启动时随机生成且不落盘、不打印、不写入配置。
 * 退出登录后把 jti 记入内存黑名单，使原凭证立即失效。
 */
@Service
public class JwtService {

    private final SecretKey key = Jwts.SIG.HS256.key().build();
    private final Set<String> revokedIds = ConcurrentHashMap.newKeySet();

    @Value("${app.jwt.expiration-minutes:120}")
    private long expirationMinutes;

    public String issue(String username, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public Jws<Claims> verify(String token) {
        Jws<Claims> parsed = parse(token);
        if (revokedIds.contains(parsed.getPayload().getId())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "登录已失效，请重新登录");
        }
        return parsed;
    }

    public void revoke(String token) {
        revokedIds.add(parse(token).getPayload().getId());
    }

    /** 统一从 Authorization 头取出 Bearer 凭证，避免各处重复 substring(7)。 */
    public static String bearer(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return header.substring(7);
    }

    private Jws<Claims> parse(String token) {
        try {
            return Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "无效或过期的登录凭证");
        }
    }
}
