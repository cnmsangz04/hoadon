package vn.hoadon.ai.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AiFeatureSettingRepository extends JpaRepository<AiFeatureSettingEntity, Long> {
    Optional<AiFeatureSettingEntity> findBySettingKey(String settingKey);
    List<AiFeatureSettingEntity> findAllBySettingKeyIn(Collection<String> keys);
}
