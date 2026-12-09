package vn.hoadon.ai.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiProviderConfigRepository extends JpaRepository<AiProviderConfigEntity, Long> {
    Optional<AiProviderConfigEntity> findTopByOrderByIdDesc();
}
