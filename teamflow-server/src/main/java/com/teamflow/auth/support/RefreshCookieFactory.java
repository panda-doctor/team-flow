package com.teamflow.auth.support;

import com.teamflow.config.CookieProperties;
import com.teamflow.config.JwtProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** 构造 Refresh Cookie：HttpOnly + Path 限定到 /api/auth，Secure/SameSite 由配置决定。 */
@Component
public class RefreshCookieFactory {

    private final CookieProperties cookieProperties;
    private final JwtProperties jwtProperties;

    public RefreshCookieFactory(CookieProperties cookieProperties, JwtProperties jwtProperties) {
        this.cookieProperties = cookieProperties;
        this.jwtProperties = jwtProperties;
    }

    public ResponseCookie refreshCookie(String value) {
        return base(value).maxAge(jwtProperties.refreshTtl()).build();
    }

    public ResponseCookie clearCookie() {
        return base("").maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(cookieProperties.refreshName(), value)
                .httpOnly(true)
                .secure(cookieProperties.secure())
                .sameSite(cookieProperties.sameSite())
                .path(cookieProperties.refreshPath());
    }
}
