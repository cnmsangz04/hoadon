package vn.hoadon.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hoadon.entity.HashInvoiceEntity;

import java.util.Optional;
import java.util.List;

public interface HashInvoiceRepository extends JpaRepository<HashInvoiceEntity, Long> {
    Optional<HashInvoiceEntity> findByHash(String hash);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from HashInvoiceEntity h where h.hash = :hash")
    Optional<HashInvoiceEntity> lockByHash(@Param("hash") String hash);
    Optional<HashInvoiceEntity> findByHashAndCompanyId(String hash, Long companyId);
    List<HashInvoiceEntity> findByCompanyId(Long companyId);
    void deleteByCompanyId(Long companyId);
}
