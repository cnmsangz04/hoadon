package vn.hoadon.ai.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hoadon.ai.provider.AiProvider;
import vn.hoadon.ai.service.AiFeatureSettingsService;
import vn.hoadon.ai.service.AiProviderConfigService;
import vn.hoadon.controllers.base.BaseController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/ai")
public class AiStatusController extends BaseController {
    private final List<AiProvider> providers;
    private final AiFeatureSettingsService settingsService;
    private final AiProviderConfigService providerConfigService;

    public AiStatusController(List<AiProvider> providers,
                              AiFeatureSettingsService settingsService,
                              AiProviderConfigService providerConfigService) {
        this.providers = providers;
        this.settingsService = settingsService;
        this.providerConfigService = providerConfigService;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        if (currentUser() == null) {
            return ResponseEntity.status(401).build();
        }
        String providerName = providerConfigService.provider();
        boolean configured = providers.stream()
                .filter(provider -> provider.name().equalsIgnoreCase(providerName))
                .findFirst()
                .map(AiProvider::isConfigured)
                .orElse(false);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("enabled", settingsService.isEnabled());
        response.put("provider", providerName);
        response.put("configured", configured);
        return ResponseEntity.ok(response);
    }
}
