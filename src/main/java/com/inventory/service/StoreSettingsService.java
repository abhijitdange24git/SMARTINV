package com.inventory.service;

import com.inventory.entity.StoreSetting;
import com.inventory.repository.StoreSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class StoreSettingsService {

    private static final String BUSINESS_NAME_KEY = "business_name";

    private final StoreSettingRepository storeSettingRepository;
    private final String defaultBusinessName;

    public StoreSettingsService(
            StoreSettingRepository storeSettingRepository,
            @Value("${inventory.company.name:SmartInv}") String defaultBusinessName) {
        this.storeSettingRepository = storeSettingRepository;
        this.defaultBusinessName = defaultBusinessName;
    }

    public String getBusinessName() {
        return storeSettingRepository.findById(BUSINESS_NAME_KEY)
                .map(StoreSetting::getSettingValue)
                .filter(StringUtils::hasText)
                .orElse(defaultBusinessName);
    }

    public void updateBusinessName(String newBusinessName) {
        String sanitized = sanitizeBusinessName(newBusinessName);
        StoreSetting setting = storeSettingRepository.findById(BUSINESS_NAME_KEY)
                .orElse(new StoreSetting(BUSINESS_NAME_KEY, sanitized));
        setting.setSettingValue(sanitized);
        storeSettingRepository.save(setting);
    }

    private String sanitizeBusinessName(String businessName) {
        if (!StringUtils.hasText(businessName)) {
            return defaultBusinessName;
        }
        return businessName.trim();
    }
}
