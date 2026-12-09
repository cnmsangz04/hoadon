package vn.hoadon.ai.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.ai.persistence.AiFeatureSettingEntity;
import vn.hoadon.ai.persistence.AiFeatureSettingRepository;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AiFeatureSettingsService {
    public static final String GLOBAL_KEY = "global";

    private final AiFeatureSettingRepository repository;

    public AiFeatureSettingsService(AiFeatureSettingRepository repository) {
        this.repository = repository;
    }

    public boolean isEnabled() {
        return configuredValue(GLOBAL_KEY);
    }

    public Map<String, Boolean> configuredStates() {
        Map<String, Boolean> defaults = new LinkedHashMap<>();
        boolean global = configuredValue(GLOBAL_KEY);
        defaults.put(GLOBAL_KEY, global);
        return defaults;
    }

    @Transactional
    public Map<String, Boolean> save(Map<String, Boolean> requested, Long userId) {
        Map<String, Boolean> allowed = new LinkedHashMap<>();
        allowed.put(GLOBAL_KEY, valueOf(requested, GLOBAL_KEY));
        allowed.forEach((key, value) -> {
            AiFeatureSettingEntity entity = repository.findBySettingKey(key).orElseGet(AiFeatureSettingEntity::new);
            entity.setSettingKey(key);
            entity.setEnabled(value);
            entity.setUpdatedBy(userId);
            repository.save(entity);
        });
        return configuredStates();
    }

    private boolean configuredValue(String key) {
        return repository.findBySettingKey(key).map(value -> Boolean.TRUE.equals(value.getEnabled())).orElse(false);
    }

    private boolean valueOf(Map<String, Boolean> values, String key) {
        return values != null && values.containsKey(key) && Boolean.TRUE.equals(values.get(key));
    }
}
