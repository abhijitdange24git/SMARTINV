package com.inventory.controller;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.inventory.dto.PredictionDTO;
import com.inventory.dto.UserDTO;
import com.inventory.service.PredictionService;
import com.inventory.service.ProductService;
import com.inventory.service.StoreSettingsService;
import com.inventory.service.UserService;

@Controller
public class DashboardController {
    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);
    private final ProductService productService;
    private final PredictionService predictionService;
    private final StoreSettingsService storeSettingsService;
    private final UserService userService;

    public DashboardController(ProductService productService,
            PredictionService predictionService,
            StoreSettingsService storeSettingsService,
            UserService userService) {
        this.productService = productService;
        this.predictionService = predictionService;
        this.storeSettingsService = storeSettingsService;
        this.userService = userService;
    }

    @GetMapping("/debug/ping")
    @ResponseBody
    public String ping() {
        return "PONG - DashboardController is active";
    }

    @GetMapping("/")
    public String index() {
        return "login";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/access-denied")
    public String accessDenied(Model model) {
        model.addAttribute("pageTitle", "Access Denied");
        return "403";
    }

    @GetMapping("/register")
    public String showRegistrationForm(Model model) {
        log.debug("showRegistrationForm() called");
        model.addAttribute("user", new UserDTO());
        return "register";
    }

    @PostMapping("/register")
    public String processRegistration(@ModelAttribute("user") UserDTO userDTO,
            BindingResult result,
            Model model) {
        log.debug("processRegistration() called for: {}", (userDTO != null ? userDTO.getUsername() : "NULL"));

        if (result.hasErrors()) {
            log.warn("Validation errors during registration: {}", result.getAllErrors());
            return "register";
        }

        try {
            userService.registerNewUser(userDTO);
            log.info("Registration success for user={}", userDTO != null ? userDTO.getUsername() : "NULL");
            return "redirect:/login?registered";
        } catch (RuntimeException e) {
            log.error("Registration error: {}", e.getMessage(), e);
            model.addAttribute("error", e.getMessage());
            return "register";
        }
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public String dashboard(Model model) {
        List<PredictionDTO> predictions = predictionService.getPredictions();
        PredictionDTO selectedPrediction = predictions.isEmpty() ? new PredictionDTO() : predictions.get(0);

        long lowStockCount = predictions.stream()
                .filter(p -> "CRITICAL".equals(p.getStockStatus()))
                .count();

        model.addAttribute("predictions", predictions);
        model.addAttribute("selectedPrediction", selectedPrediction);
        model.addAttribute("selectedProductId", selectedPrediction.getProductId());
        model.addAttribute("totalProducts", productService.getAllProducts().size());
        model.addAttribute("lowStockAlerts", lowStockCount);
        model.addAttribute("criticalProductsCount", lowStockCount);
        model.addAttribute("alertBannerMessage", predictionService.getTopAlertBannerMessage());
        model.addAttribute("averageStockoutRisk", predictionService.getAverageStockoutRisk());
        model.addAttribute("displayBusinessName", storeSettingsService.getBusinessName());
        model.addAttribute("pageTitle", "Dashboard Overview");
        return "dashboard";
    }

    @PostMapping("/dashboard/store-settings")
    @PreAuthorize("hasRole('ADMIN')")
    public String updateStoreSettings(@RequestParam("businessName") String businessName,
            RedirectAttributes redirectAttributes) {
        storeSettingsService.updateBusinessName(businessName);
        redirectAttributes.addFlashAttribute("storeSettingsSuccessMessage", "Business name updated for invoices.");
        return "redirect:/dashboard";
    }

    @GetMapping("/api/prediction/{productId}")
    @ResponseBody
    public PredictionDTO getPredictionForProduct(@PathVariable Long productId) {
        return predictionService.getPrediction(productId);
    }
}
