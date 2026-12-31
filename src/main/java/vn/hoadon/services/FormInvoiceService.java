package vn.hoadon.services;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.hoadon.entity.FormInvoiceEntity;
import java.time.LocalDate;

import java.util.Optional;

public interface FormInvoiceService {
    Page<FormInvoiceEntity> pageByCompany(Long companyId, Pageable pageable);
    Page<FormInvoiceEntity> pageByCompanySystem(Long companyId, int system, Pageable pageable);
    Page<FormInvoiceEntity> pageByCompanySystemWithFilters(Long companyId, Integer system, String q, Integer category, Integer type, Integer status, Pageable pageable);
    default Page<FormInvoiceEntity> pageByCompanySystemWithFilters(Long companyId, Integer system, String q, Integer category, Integer type, Integer status, Integer documentType, Pageable pageable) {
        return pageByCompanySystemWithFilters(companyId, system, q, category, type, status, pageable);
    }
    Page<FormInvoiceEntity> pageBySystem(int system, Pageable pageable); // For system templates (system=1) shared across all companies
    Page<FormInvoiceEntity> pageAll(Pageable pageable);

    Page<FormInvoiceEntity> pageByUser(Long userId, Pageable pageable);
    Optional<FormInvoiceEntity> findById(Long id);
    FormInvoiceEntity create(FormInvoiceEntity e, JsonNode initialLayout);
    FormInvoiceEntity ensureCurrentYearForm(Long companyId, Integer category, Integer stockIssueType, LocalDate issueDate);
    Optional<FormInvoiceEntity> update(Long id, FormInvoiceEntity patch);
    void delete(Long id);
}
