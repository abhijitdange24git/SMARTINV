package com.inventory.service;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class StoreSettingsService {
    private final AtomicReference<String> businessName;

    public StoreSettingsService(@Value("${inventory.company.name:SmartInv}") String businessName) {
        this.businessName = new AtomicReference<>(sanitizeBusinessName(businessName));
    }

    public String getBusinessName() {
        return businessName.get();
    }

    public void updateBusinessName(String newBusinessName) {
        businessName.set(sanitizeBusinessName(newBusinessName));
    }

    private String sanitizeBusinessName(String businessName) {
        if (!StringUtils.hasText(businessName)) {
            return "SmartInv";
        }
        return businessName.trim();
    }
}
