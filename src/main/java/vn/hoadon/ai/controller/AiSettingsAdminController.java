package vn.hoadon.ai.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hoadon.ai.provider.AiProvider;
import vn.hoadon.ai.service.AiFeatureSettingsService;
import vn.hoadon.ai.service.AiProviderConfigService;
import vn.hoadon.controllers.base.BaseController;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.security.UserRoles;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.util.StringUtils;

@RestController
@RequestMapping("/v1/administrator/ai/settings")
public class AiSettingsAdminController extends BaseController {
    private final AiFeatureSettingsService settingsService;
    private final List<AiProvider> providers;
    private final AiProviderConfigService providerConfigService;

    public AiSettingsAdminController(AiFeatureSettingsService settingsService,
                                     List<AiProvider> providers, AiProviderConfigService providerConfigService) {
        this.settingsService = settingsService;
        this.providers = providers;
        this.providerConfigService = providerConfigService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> get() {
        requireAdmin();
        return ResponseEntity.ok(response());
    }

    @PutMapping
    public ResponseEntity<Map<String, Object>> save(@RequestBody AiSettingsRequest request) {
        UserEntity user = requireAdmin();
        if (request == null) request = new AiSettingsRequest();
        if (Boolean.TRUE.equals(request.global)
                && !providerConfigService.isConfigured()
                && !StringUtils.hasText(request.apiKey)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng nhập API Key trước khi bật AI"));
        }
        Map<String, Boolean> featureRequest = new LinkedHashMap<>();
        if (request.global != null) featureRequest.put(AiFeatureSettingsService.GLOBAL_KEY, request.global);
        settingsService.save(featureRequest, user.getId());
        providerConfigService.save(request.provider, request.apiKey, user.getId());
        return ResponseEntity.ok(response());
    }

    private Map<String, Object> response() {
        Map<String, Boolean> configured = settingsService.configuredStates();
        Map<String, Object> response = new LinkedHashMap<>();
        String providerName = providerConfigService.provider();
        response.put("enabled", settingsService.isEnabled());
        response.put("provider", providerName);
        response.put("configured", providers.stream()
                .filter(provider -> provider.name().equalsIgnoreCase(providerName))
                .findFirst().map(AiProvider::isConfigured).orElse(false));
        response.put("apiKeyConfigured", providerConfigService.isConfigured());
        response.put("settings", configured);
        return response;
    }

    private UserEntity requireAdmin() {
        UserEntity user = currentUser();
        if (user == null || !UserRoles.canAccessAdminArea(user.getRole())) {
            throw new AccessDeniedException("Chỉ quản trị viên hệ thống mới được cấu hình AI");
        }
        return user;
    }

    public static class AiSettingsRequest {
        public Boolean global;
        public String provider;
        public String apiKey;
    }
}
