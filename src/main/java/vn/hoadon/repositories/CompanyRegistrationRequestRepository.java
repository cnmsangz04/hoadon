package vn.hoadon.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import vn.hoadon.entity.CompanyRegistrationRequestEntity;

public interface CompanyRegistrationRequestRepository
        extends JpaRepository<CompanyRegistrationRequestEntity, Long>,
        JpaSpecificationExecutor<CompanyRegistrationRequestEntity> {

    boolean existsByTaxcodeAndStatus(String taxcode, Integer status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CompanyRegistrationRequestEntity r where r.challengeId = :challengeId")
    java.util.Optional<CompanyRegistrationRequestEntity> lockByChallengeId(@Param("challengeId") String challengeId);

    java.util.Optional<CompanyRegistrationRequestEntity> findFirstByChallengeId(String challengeId);

    java.util.Optional<CompanyRegistrationRequestEntity> findFirstByTaxcodeAndStatusOrderByIdDesc(String taxcode, Integer status);

    long countByLastRequestIpAndOtpSentAtAfter(String lastRequestIp, java.time.LocalDateTime after);

    void deleteByCompanyId(Long companyId);
}
