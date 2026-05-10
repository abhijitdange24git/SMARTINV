package com.inventory.security;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class CustomAuthenticationFailureHandler implements AuthenticationFailureHandler {

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException, ServletException {
        if (exception instanceof DisabledException) {
            String msg = URLEncoder.encode("This account is disabled by admin . Contact admin.", StandardCharsets.UTF_8);
            response.sendRedirect("/login?disabled=" + msg);
            return;
        }
        String message = URLEncoder.encode("Invalid username or password", StandardCharsets.UTF_8);
        response.sendRedirect("/login?error=" + message);
    }
}
