package vn.hoadon.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import vn.hoadon.dto.company.CompanyFilterDTO;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.CompanyRegistrationRequestEntity;

import java.util.Optional;

public interface CompanyService {
	Page<CompanyEntity> list(CompanyFilterDTO filter, Pageable pageable);
    CompanyEntity saveOrUpdate(CompanyEntity company);
    Optional<CompanyEntity> findById(Long id);
    void delete(Long id);
    void updateStatus(Long id, Integer status);
    RegistrationCompletion completeRegistration(CompanyRegistrationRequestEntity request, java.time.LocalDateTime now);
    boolean activateAfterTaxAcceptance(Long companyId, Long registerInvoiceId);

    record RegistrationCompletion(CompanyEntity company, String username) {}
}
