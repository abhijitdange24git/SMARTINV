package com.inventory.controller;

import com.inventory.service.StoreSettingsService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

@ControllerAdvice
public class GlobalModelAttributes {

    private final StoreSettingsService storeSettingsService;

    public GlobalModelAttributes(StoreSettingsService storeSettingsService) {
        this.storeSettingsService = storeSettingsService;
    }

    @ModelAttribute
    public void addDisplayBusinessName(Model model, Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || model.containsAttribute("displayBusinessName")) {
            return;
        }

        model.addAttribute("displayBusinessName", storeSettingsService.getBusinessName());
    }
}
