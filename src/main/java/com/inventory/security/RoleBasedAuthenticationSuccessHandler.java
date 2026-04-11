package com.inventory.security;

import java.io.IOException;
import java.util.Collection;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class RoleBasedAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        response.sendRedirect(resolveTargetUrl(authentication.getAuthorities()));
    }

    private String resolveTargetUrl(Collection<? extends GrantedAuthority> authorities) {
        for (GrantedAuthority authority : authorities) {
            String role = authority.getAuthority();
            if ("ROLE_SUPPLIER".equals(role)) {
                return "/supplier/orders";
            }
            if ("ROLE_ADMIN".equals(role) || "ROLE_MANAGER".equals(role)) {
                return "/dashboard";
            }
            if ("ROLE_STAFF".equals(role)) {
                return "/sales";
            }
        }
        return "/dashboard";
    }
}
