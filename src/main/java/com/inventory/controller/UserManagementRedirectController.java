package com.inventory.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class UserManagementRedirectController {

    private static final String OLD_PREFIX = "/users";
    private static final String NEW_PREFIX = "/user-managment";

    @RequestMapping({ OLD_PREFIX, OLD_PREFIX + "/**" })
    public String redirectToUserManagement(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String targetPath = requestUri.startsWith(OLD_PREFIX)
                ? requestUri.replaceFirst(OLD_PREFIX, NEW_PREFIX)
                : NEW_PREFIX;
        String queryString = request.getQueryString();

        return "redirect:" + targetPath + (queryString != null ? "?" + queryString : "");
    }
}
