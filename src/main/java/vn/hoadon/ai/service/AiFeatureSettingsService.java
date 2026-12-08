package vn.hoadon.ai.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.ai.config.AiProperties;
import vn.hoadon.ai.model.AiFeature;
import vn.hoadon.ai.persistence.AiFeatureSettingEntity;
import vn.hoadon.ai.persistence.AiFeatureSettingRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AiFeatureSettingsService {
    public static final String GLOBAL_KEY = "global";

    private final AiFeatureSettingRepository repository;
    private final AiProperties properties;

    public AiFeatureSettingsService(AiFeatureSettingRepository repository, AiProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public boolean isEnabled() {
        return configuredValue(GLOBAL_KEY, properties.isEnabled());
    }

    public boolean isFeatureEnabled(AiFeature feature) {
        return isEnabled() && configuredValue(feature.getCode(), properties.isFeatureEnabled(feature));
    }

    public Map<String, Boolean> featureStates() {
        Map<String, Boolean> states = new LinkedHashMap<>();
        for (AiFeature feature : AiFeature.values()) {
            states.put(feature.getCode(), isFeatureEnabled(feature));
        }
        return states;
    }

    public Map<String, Boolean> configuredStates() {
        Map<String, Boolean> defaults = new LinkedHashMap<>();
        defaults.put(GLOBAL_KEY, properties.isEnabled());
        for (AiFeature feature : AiFeature.values()) {
            defaults.put(feature.getCode(), properties.isFeatureEnabled(feature));
        }
        Map<String, AiFeatureSettingEntity> saved = repository.findAllBySettingKeyIn(defaults.keySet()).stream()
                .collect(Collectors.toMap(AiFeatureSettingEntity::getSettingKey, Function.identity()));
        defaults.replaceAll((key, value) -> saved.containsKey(key)
                ? Boolean.TRUE.equals(saved.get(key).getEnabled()) : value);
        return defaults;
    }

    @Transactional
    public Map<String, Boolean> save(Map<String, Boolean> requested, Long userId) {
        Map<String, Boolean> allowed = new LinkedHashMap<>();
        allowed.put(GLOBAL_KEY, valueOf(requested, GLOBAL_KEY, properties.isEnabled()));
        for (AiFeature feature : AiFeature.values()) {
            allowed.put(feature.getCode(), valueOf(requested, feature.getCode(), properties.isFeatureEnabled(feature)));
        }
        allowed.forEach((key, value) -> {
            AiFeatureSettingEntity entity = repository.findBySettingKey(key).orElseGet(AiFeatureSettingEntity::new);
            entity.setSettingKey(key);
            entity.setEnabled(value);
            entity.setUpdatedBy(userId);
            repository.save(entity);
        });
        return configuredStates();
    }

    private boolean configuredValue(String key, boolean fallback) {
        return repository.findBySettingKey(key).map(value -> Boolean.TRUE.equals(value.getEnabled())).orElse(fallback);
    }

    private boolean valueOf(Map<String, Boolean> values, String key, boolean fallback) {
        return values != null && values.containsKey(key) && values.get(key) != null ? values.get(key) : fallback;
    }
}
