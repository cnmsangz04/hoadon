package vn.hoadon.ai.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.hoadon.ai.persistence.AiProviderConfigEntity;
import vn.hoadon.ai.persistence.AiProviderConfigRepository;
import vn.hoadon.util.AesEncryptor;

@Service
public class AiProviderConfigService {
    private final AiProviderConfigRepository repository;
    private final AesEncryptor aesEncryptor;

    public AiProviderConfigService(AiProviderConfigRepository repository, AesEncryptor aesEncryptor) {
        this.repository = repository;
        this.aesEncryptor = aesEncryptor;
    }

    public String provider() {
        return repository.findTopByOrderByIdDesc()
                .map(AiProviderConfigEntity::getProvider)
                .filter(StringUtils::hasText)
                .map(String::trim)
                .orElse("gemini");
    }

    public String apiKey() {
        return repository.findTopByOrderByIdDesc()
                .map(AiProviderConfigEntity::getApiKey)
                .filter(StringUtils::hasText)
                .map(aesEncryptor::decrypt)
                .filter(StringUtils::hasText)
                .orElse("");
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey());
    }

    @Transactional
    public void save(String provider, String apiKey, Long userId) {
        String selectedProvider = normalizeProvider(provider);
        AiProviderConfigEntity config = repository.findTopByOrderByIdDesc()
                .orElseGet(AiProviderConfigEntity::new);
        config.setProvider(selectedProvider);
        if (StringUtils.hasText(apiKey) && !apiKey.contains("•")) {
            config.setApiKey(aesEncryptor.encrypt(apiKey.trim()));
        }
        config.setUpdatedBy(userId);
        repository.save(config);
    }

    private String normalizeProvider(String value) {
        String selected = StringUtils.hasText(value) ? value.trim().toLowerCase() : provider();
        if (!"gemini".equals(selected)) {
            throw new IllegalArgumentException("Nhà cung cấp AI chưa được hỗ trợ");
        }
        return selected;
    }
}
