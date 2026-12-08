package vn.hoadon.ai.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hoadon.ai.config.AiProperties;
import vn.hoadon.ai.provider.AiProvider;
import vn.hoadon.ai.service.AiFeatureSettingsService;
import vn.hoadon.controllers.base.BaseController;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.security.UserRoles;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/administrator/ai/settings")
public class AiSettingsAdminController extends BaseController {
    private final AiFeatureSettingsService settingsService;
    private final AiProperties properties;
    private final List<AiProvider> providers;

    public AiSettingsAdminController(AiFeatureSettingsService settingsService, AiProperties properties,
                                     List<AiProvider> providers) {
        this.settingsService = settingsService;
        this.properties = properties;
        this.providers = providers;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> get() {
        requireAdmin();
        return ResponseEntity.ok(response());
    }

    @PutMapping
    public ResponseEntity<Map<String, Object>> save(@RequestBody Map<String, Boolean> request) {
        UserEntity user = requireAdmin();
        settingsService.save(request, user.getId());
        return ResponseEntity.ok(response());
    }

    private Map<String, Object> response() {
        Map<String, Boolean> configured = settingsService.configuredStates();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("enabled", settingsService.isEnabled());
        response.put("provider", properties.getProvider());
        response.put("configured", providers.stream()
                .filter(provider -> provider.name().equalsIgnoreCase(properties.getProvider()))
                .findFirst().map(AiProvider::isConfigured).orElse(false));
        response.put("settings", configured);
        response.put("features", settingsService.featureStates());
        return response;
    }

    private UserEntity requireAdmin() {
        UserEntity user = currentUser();
        if (user == null || !UserRoles.canAccessAdminArea(user.getRole())) {
            throw new AccessDeniedException("Chỉ quản trị viên hệ thống mới được cấu hình AI");
        }
        return user;
    }
}
