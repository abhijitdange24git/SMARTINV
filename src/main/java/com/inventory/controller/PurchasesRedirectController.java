package com.inventory.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class PurchasesRedirectController {

    private static final String OLD_PREFIX = "/admin/orders";
    private static final String NEW_PREFIX = "/purchases";

    @RequestMapping({ OLD_PREFIX, OLD_PREFIX + "/**" })
    public String redirectToPurchases(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String targetPath = requestUri.startsWith(OLD_PREFIX)
                ? requestUri.replaceFirst(OLD_PREFIX, NEW_PREFIX)
                : NEW_PREFIX;
        String queryString = request.getQueryString();

        return "redirect:" + targetPath + (queryString != null ? "?" + queryString : "");
    }
}
