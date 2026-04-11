package com.inventory.controller;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.inventory.dto.UserDTO;
import com.inventory.entity.Role;
import com.inventory.entity.User;
import com.inventory.service.ReportService;
import com.inventory.service.StoreSettingsService;
import com.inventory.service.SupplierService;
import com.inventory.service.UserService;

@Controller
@RequestMapping("/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService userService;
    private final SupplierService supplierService;
    private final ReportService reportService;
    private final StoreSettingsService storeSettingsService;

    public UserController(UserService userService,
            SupplierService supplierService,
            ReportService reportService,
            StoreSettingsService storeSettingsService) {
        this.userService = userService;
        this.supplierService = supplierService;
        this.reportService = reportService;
        this.storeSettingsService = storeSettingsService;
    }

    @GetMapping
    public String users(Model model, @RequestParam(value = "status", required = false) String status) {
        List<User> users = userService.getAllUsers();
        model.addAttribute("users", users);
        model.addAttribute("roles", Role.values());
        model.addAttribute("suppliers", supplierService.getAllSuppliers());
        model.addAttribute("userForm", new UserDTO());
        model.addAttribute("status", status);
        model.addAttribute("displayBusinessName", storeSettingsService.getBusinessName());
        model.addAttribute("pageTitle", "Admin Workspace");
        return "users";
    }

    @PostMapping("/store-settings")
    public String updateStoreSettings(@RequestParam("businessName") String businessName,
            RedirectAttributes redirectAttributes) {
        storeSettingsService.updateBusinessName(businessName);
        redirectAttributes.addFlashAttribute("storeSettingsSuccessMessage", "Business name updated for invoices.");
        return "redirect:/users";
    }

    @GetMapping("/store-settings")
    public String storeSettingsFallback() {
        return "redirect:/users";
    }

    @PostMapping("/save")
    public String saveUser(@ModelAttribute("userForm") UserDTO userDTO, RedirectAttributes redirectAttributes) {
        try {
            userService.createUser(userDTO);
            redirectAttributes.addAttribute("status", "created");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "create-error");
        }
        return "redirect:/users";
    }

    @PostMapping("/role/{id}")
    public String updateUserRole(@PathVariable Long id,
            @RequestParam Role role,
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(defaultValue = "false") boolean enabled,
            RedirectAttributes redirectAttributes) {
        try {
            userService.updateUserRole(id, role, supplierId, enabled);
            redirectAttributes.addAttribute("status", "updated");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "update-error");
        }
        return "redirect:/users";
    }

    @PostMapping("/password/{id}")
    public String resetPassword(@PathVariable Long id,
            @RequestParam String newPassword,
            RedirectAttributes redirectAttributes) {
        try {
            userService.resetUserPassword(id, newPassword);
            redirectAttributes.addAttribute("status", "password-reset");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "password-error");
        }
        return "redirect:/users";
    }

    @PostMapping("/delete/{id}")
    public String deleteUser(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            userService.deleteUser(id);
            redirectAttributes.addAttribute("status", "deleted");
        } catch (RuntimeException ex) {
            redirectAttributes.addAttribute("status", "delete-error");
        }
        return "redirect:/users";
    }

    @GetMapping("/report/export/pdf")
    public ResponseEntity<byte[]> exportUserReportPdf() {
        byte[] pdf = reportService.generateUserReportPdf(userService.getAllUsers());
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=user-report.pdf");
        headers.add(HttpHeaders.CONTENT_TYPE, "application/pdf");
        return new ResponseEntity<>(pdf, headers, HttpStatus.OK);
    }
}
