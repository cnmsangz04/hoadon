package vn.hoadon.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.hoadon.entity.SigningSoftwareEntity;

import java.util.List;
import java.util.Optional;

public interface SigningSoftwareRepository extends JpaRepository<SigningSoftwareEntity, Long> {
    List<SigningSoftwareEntity> findByCompanyIdAndStatusOrderByCreatedAtDesc(Long companyId, Integer status);
    List<SigningSoftwareEntity> findByCompanyIdOrderByCreatedAtDesc(Long companyId);
    Optional<SigningSoftwareEntity> findByCompanyIdAndFileName(Long companyId, String fileName);
}
