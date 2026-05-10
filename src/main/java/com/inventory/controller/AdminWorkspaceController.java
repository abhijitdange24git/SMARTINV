package com.inventory.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.inventory.service.StoreSettingsService;

@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminWorkspaceController {

    private final StoreSettingsService storeSettingsService;

    public AdminWorkspaceController(StoreSettingsService storeSettingsService) {
        this.storeSettingsService = storeSettingsService;
    }

    @GetMapping("/admin-workspace")
    public String adminWorkspace(Model model) {
        model.addAttribute("displayBusinessName", storeSettingsService.getBusinessName());
        model.addAttribute("pageTitle", "Admin Workspace");
        return "admin-workspace";
    }

    @PostMapping("/admin-workspace/store-settings")
    public String updateStoreSettings(@RequestParam("businessName") String businessName,
            RedirectAttributes redirectAttributes) {
        storeSettingsService.updateBusinessName(businessName);
        redirectAttributes.addFlashAttribute("storeSettingsSuccessMessage", "Business name updated.");
        return "redirect:/admin-workspace";
    }

    @GetMapping("/admin-workspace/store-settings")
    public String storeSettingsFallback() {
        return "redirect:/admin-workspace";
    }
}
