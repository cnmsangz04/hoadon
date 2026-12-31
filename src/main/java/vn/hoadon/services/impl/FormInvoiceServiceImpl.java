package vn.hoadon.services.impl;

import com.fasterxml.jackson.databind.JsonNode;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.InvoiceRepository;
import vn.hoadon.repositories.RegisterInvoiceRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.entity.FormInvoiceEntity;
import vn.hoadon.entity.InvoiceNumberEntity;
import vn.hoadon.repositories.FormInvoiceRepository;
import vn.hoadon.repositories.InvoiceNumberRepository;
import vn.hoadon.services.FormInvoiceService;
import vn.hoadon.invoice.template.service.TemplateDocumentType;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class FormInvoiceServiceImpl implements FormInvoiceService {
    private static final Pattern YEAR_SERIAL = Pattern.compile("^([CK])(\\d{2})([TNB][A-Z]{2})$");

    private final FormInvoiceRepository repo;
    private final InvoiceNumberRepository invoiceNumberRepository;
    @Autowired private CompanyRepository companies;
    @Autowired private InvoiceRepository invoices;
    @Autowired private RegisterInvoiceRepository declarations;
    @Autowired private vn.hoadon.invoice.template.service.InvoiceFormTemplateService formTemplates;
    @Autowired private vn.hoadon.invoice.template.service.InvoiceTemplateService invoiceTemplates;
    @Autowired private vn.hoadon.invoice.template.service.InvoiceTemplateStorageCleanupService templateStorageCleanup;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;

    @Autowired
    public FormInvoiceServiceImpl(FormInvoiceRepository repo, InvoiceNumberRepository invoiceNumberRepository) {
        this.repo = repo;
        this.invoiceNumberRepository = invoiceNumberRepository;
    }

    @Override
    public Page<FormInvoiceEntity> pageByCompany(Long companyId, Pageable pageable) {
        return repo.findByCompanyId(companyId, pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageByCompanySystem(Long companyId, int system, Pageable pageable) {
        return repo.findByCompanyIdAndSystem(companyId, system, pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageByCompanySystemWithFilters(Long companyId, Integer system, String q, Integer category, Integer type, Integer status, Pageable pageable) {
        return pageByCompanySystemWithFilters(companyId, system, q, category, type, status, null, pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageByCompanySystemWithFilters(Long companyId, Integer system, String q, Integer category, Integer type, Integer status, Integer documentType, Pageable pageable) {
        Specification<FormInvoiceEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            
            if (companyId != null) {
                predicates.add(cb.equal(root.get("companyId"), companyId));
            }
            if (system != null) {
                predicates.add(cb.equal(root.get("system"), system));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (documentType != null) {
                predicates.add(cb.equal(root.get("documentType"), documentType));
            }
            if (q != null && !q.isBlank()) {
                String kw = "%" + q.toLowerCase() + "%";
                Predicate namePred = cb.like(cb.lower(root.get("name")), kw);
                Predicate serialPred = cb.like(cb.lower(cb.concat(cb.coalesce(root.get("formCode"), ""), cb.coalesce(root.get("serial"), ""))), kw);
                Predicate formCodePred = cb.like(cb.lower(root.get("formCode")), kw);
                predicates.add(cb.or(namePred, serialPred, formCodePred));
            }
            
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        
        return repo.findAll(spec, pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageBySystem(int system, Pageable pageable) {
        return repo.findBySystem(system, pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageAll(Pageable pageable) {
        return repo.findAll(pageable);
    }

    @Override
    public Page<FormInvoiceEntity> pageByUser(Long userId, Pageable pageable) {
        return repo.findByUserId(userId, pageable);
    }

    @Override
    public Optional<FormInvoiceEntity> findById(Long id) { return repo.findById(id); }

    @Override
    @Transactional
    public FormInvoiceEntity create(FormInvoiceEntity form, JsonNode initialLayout) {
        validateSystemScope(form);
        if (Integer.valueOf(1).equals(form.getSystem())) form.setCompanyId(null);
        if (form.getStatus() == null) form.setStatus(0);
        if (!TemplateDocumentType.isErrorNotice(form.getDocumentType()) && !Integer.valueOf(6).equals(form.getCategory())) form.setStockIssueType(null);
        if (TemplateDocumentType.isErrorNotice(form.getDocumentType())) {
            form.setCompanyId(null);
            form.setCategory(null);
            form.setType(null);
            form.setStockIssueType(null);
            form.setHaveCode(null);
        }
        lockCompany(form);
        validate(form);
        form.setCreatedAt(LocalDateTime.now());
        form.setUpdatedAt(form.getCreatedAt());
        FormInvoiceEntity saved = repo.saveAndFlush(form);
        var access = new vn.hoadon.invoice.template.service.TemplateAccess(saved.getCompanyId(), saved.getUserId(), Integer.valueOf(1).equals(saved.getSystem()));
        formTemplates.editable(saved.getId(), "form-" + saved.getId(), access, initialLayout);
        synchronizeActivation(saved);
        return saved;
    }

    @Transactional
    public FormInvoiceEntity create(FormInvoiceEntity form) {
        return create(form, null);
    }

    @Override
    @Transactional
    public FormInvoiceEntity ensureCurrentYearForm(Long companyId, Integer category, Integer stockIssueType, LocalDate issueDate) {
        if (companyId == null || category == null || issueDate == null) return null;
        if (!java.util.Set.of(1, 2, 6).contains(category)) return null;
        if (category == 6 && !java.util.Set.of(1, 2).contains(stockIssueType)) return null;

        companies.lockById(companyId).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy công ty"));
        FormInvoiceEntity active = category == 6
                ? repo.findByCompanyIdAndSystemAndCategoryAndStockIssueTypeAndStatus(companyId, 0, category, stockIssueType, 1).stream().findFirst().orElse(null)
                : repo.findByCompanyIdAndSystemAndCategoryAndStatus(companyId, 0, category, 1).stream().findFirst().orElse(null);
        if (active == null) return null;

        String targetYear = String.format("%02d", Math.floorMod(issueDate.getYear(), 100));
        String targetSerial = replaceSerialYear(active.getSerial(), targetYear);
        if (targetSerial == null || targetSerial.equals(active.getSerial())) return active;

        FormInvoiceEntity target = category == 6
                ? repo.findByCompanyIdAndSystemAndCategoryAndStockIssueType(companyId, 0, category, stockIssueType).stream()
                .filter(form -> sameConfiguration(active, form, targetSerial)).findFirst().orElse(null)
                : repo.findByCompanyIdAndSystemAndCategory(companyId, 0, category).stream()
                .filter(form -> sameConfiguration(active, form, targetSerial)).findFirst().orElse(null);

        if (target == null) {
            target = copyForYear(active, targetSerial, targetYear);
        }

        FormInvoiceEntity activation = new FormInvoiceEntity();
        activation.setStatus(1);
        return update(target.getId(), activation).orElseThrow(() -> new IllegalStateException("Không thể kích hoạt mẫu hóa đơn mới"));
    }

    @Override
    @Transactional
    public Optional<FormInvoiceEntity> update(Long id, FormInvoiceEntity patch) {
        FormInvoiceEntity current = repo.findById(id).orElse(null);
        if (current == null) return Optional.empty();
        lockCompany(current);
        entityManager.refresh(current);
        if (patch.getSystem() != null && !patch.getSystem().equals(current.getSystem())) throw new IllegalArgumentException("Không được thay đổi phạm vi mẫu");
        if (patch.getCompanyId() != null && !patch.getCompanyId().equals(current.getCompanyId())) throw new IllegalArgumentException("Không được chuyển mẫu sang công ty khác");
        validateSystemScope(current);
        if (Integer.valueOf(1).equals(current.getSystem())) current.setCompanyId(null);
        if (patch.getDocumentType() != null && !Objects.equals(patch.getDocumentType(), current.getDocumentType())) throw new IllegalArgumentException("Không được thay đổi loại chứng từ");
        boolean fiscalChanged = changed(patch.getFormCode(), current.getFormCode()) || changed(patch.getSerial(), current.getSerial())
                || changed(patch.getCategory(), current.getCategory()) || changed(patch.getType(), current.getType()) || changed(patch.getHaveCode(), current.getHaveCode()) || changed(patch.getStockIssueType(), current.getStockIssueType());
        if (fiscalChanged && invoices.existsByFormId(Math.toIntExact(id))) throw new IllegalArgumentException("Mẫu đã được sử dụng; không được sửa ký hiệu hoặc cấu hình phát hành");
        if (patch.getName() != null) current.setName(patch.getName());
        if (patch.getFormCode() != null) current.setFormCode(patch.getFormCode());
        if (patch.getSerial() != null) current.setSerial(patch.getSerial());
        if (patch.getType() != null) current.setType(patch.getType());
        if (patch.getCategory() != null) current.setCategory(patch.getCategory());
        if (patch.getStatus() != null) current.setStatus(patch.getStatus());
        if (patch.getHaveCode() != null) current.setHaveCode(patch.getHaveCode());
        if (patch.getStockIssueType() != null) current.setStockIssueType(patch.getStockIssueType());
        if (TemplateDocumentType.isErrorNotice(current.getDocumentType())) {
            current.setCompanyId(null);
            current.setCategory(null);
            current.setType(null);
            current.setStockIssueType(null);
            current.setHaveCode(null);
        } else if (!Integer.valueOf(6).equals(current.getCategory())) current.setStockIssueType(null);
        current.setUpdatedAt(LocalDateTime.now());
        boolean deactivating = !fiscalChanged && Integer.valueOf(0).equals(patch.getStatus());
        if (!deactivating) validate(current);
        var access = new vn.hoadon.invoice.template.service.TemplateAccess(current.getCompanyId(), current.getUserId(), Integer.valueOf(1).equals(current.getSystem()));
        if (!deactivating) formTemplates.validateBinding(current, access);
        formTemplates.synchronizeName(current, access);
        synchronizeActivation(current);
        return Optional.of(repo.save(current));
    }

    private void lockCompany(FormInvoiceEntity form) {
        if (Integer.valueOf(0).equals(form.getSystem())) companies.lockById(form.getCompanyId()).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy công ty"));
    }

    private void validateSystemScope(FormInvoiceEntity form) {
        if (form.getSystem() == null || !java.util.Set.of(0, 1).contains(form.getSystem())) {
            throw new IllegalArgumentException("Phạm vi mẫu hóa đơn không hợp lệ");
        }
    }

    private void validate(FormInvoiceEntity form) {
        if (form.getName() == null || form.getName().isBlank() || form.getName().length() > 255) throw new IllegalArgumentException("Tên mẫu không hợp lệ");
        if (!java.util.Set.of(0, 1).contains(form.getStatus())) throw new IllegalArgumentException("Trạng thái mẫu không hợp lệ");
        int documentType = TemplateDocumentType.require(form.getDocumentType());
        if (documentType == TemplateDocumentType.REGISTER_INVOICE) {
            if (!Integer.valueOf(1).equals(form.getSystem()) || form.getCompanyId() != null
                    || form.getCategory() != null || form.getType() != null || form.getStockIssueType() != null
                    || form.getHaveCode() != null || form.getSerial() != null
                    || !"01/ĐKTĐ-HĐĐT".equals(form.getFormCode())) {
                throw new IllegalArgumentException("Mẫu tờ khai chỉ dùng cho hệ thống");
            }
            if (Integer.valueOf(1).equals(form.getStatus()) && form.getTemplateVersionId() == null) {
                throw new IllegalArgumentException("Mẫu tờ khai chưa có phiên bản thiết kế hợp lệ");
            }
            return;
        }
        if (documentType == TemplateDocumentType.ERROR_NOTICE) {
            if (!Integer.valueOf(1).equals(form.getSystem()) || form.getCompanyId() != null
                    || form.getCategory() != null || form.getType() != null
                    || form.getStockIssueType() != null || form.getHaveCode() != null) {
                throw new IllegalArgumentException("Mẫu thông báo sai sót chỉ dùng cho hệ thống");
            }
            if (!"04/SS-HĐĐT".equals(form.getFormCode()) || form.getSerial() != null) {
                throw new IllegalArgumentException("Mã mẫu thông báo sai sót không hợp lệ");
            }
            if (Integer.valueOf(1).equals(form.getStatus()) && form.getTemplateVersionId() == null) {
                throw new IllegalArgumentException("Mẫu thông báo sai sót chưa có phiên bản thiết kế hợp lệ");
            }
            return;
        }
        boolean validTaxType = form.getCategory() != null && form.getType() != null
                && (form.getCategory() == 2
                    ? form.getType() == -1
                    : form.getCategory() == 6 ? form.getType() == 0 && java.util.Set.of(1, 2).contains(form.getStockIssueType())
                    : form.getCategory() == 1 && java.util.Set.of(1, 2).contains(form.getType()));
        if (form.getCategory() == null || !java.util.Set.of(1, 2, 6).contains(form.getCategory()) || !validTaxType) throw new IllegalArgumentException("Loại hóa đơn hoặc loại thuế suất không hợp lệ");
        if (form.getHaveCode() == null || !java.util.Set.of(0, 1).contains(form.getHaveCode())) throw new IllegalArgumentException("Hình thức có mã/không mã không hợp lệ");
        if (Integer.valueOf(1).equals(form.getStatus()) && form.getTemplateVersionId() == null) throw new IllegalArgumentException("Mẫu chưa có phiên bản thiết kế hợp lệ");
        if (!Integer.valueOf(0).equals(form.getSystem())) return;
        if (!String.valueOf(form.getCategory()).equals(form.getFormCode()) || form.getSerial() == null || (form.getCategory() == 6
                ? !form.getSerial().matches("[CK][0-9]{2}[NB][\\p{IsLatin}&&\\p{Lu}]{2}")
                : !form.getSerial().matches("[CK][0-9]{2}T[\\p{IsLatin}&&\\p{Lu}]{2}"))) throw new IllegalArgumentException("Ký hiệu hóa đơn không hợp lệ");
        if ((form.getSerial().startsWith("C") ? 1 : 0) != form.getHaveCode()) throw new IllegalArgumentException("Ký hiệu C/K không khớp hình thức hóa đơn");
        if (form.getCategory() == 6) {
            char stockKind = form.getSerial().charAt(3);
            boolean internalTransport = Integer.valueOf(1).equals(form.getStockIssueType());
            if ((internalTransport && stockKind != 'N') || (!internalTransport && stockKind != 'B')) {
                throw new IllegalArgumentException("Ký hiệu không khớp loại phiếu xuất kho");
            }
        }
        if (Integer.valueOf(1).equals(form.getStatus())) {
            var accepted = declarations.findLatestAccepted(form.getCompanyId(), org.springframework.data.domain.PageRequest.of(0, 1));
            if (accepted.isEmpty()) throw new IllegalArgumentException("Chưa có tờ khai hóa đơn được chấp nhận");
            var declaration = accepted.getFirst();
            String kind = form.getCategory() == 1 ? "HDGTGT" : form.getCategory() == 2 ? "HDBHang" : "CTu";
            if (!contains(declaration.getInvoiceTypes(), kind) || !contains(declaration.getInvoiceForms(), form.getHaveCode() == 1 ? "CMa" : "KCMa")) throw new IllegalArgumentException("Tờ khai không phù hợp loại hoặc hình thức hóa đơn");
        }
    }

    private static boolean contains(List<String> values, String value) { return values != null && values.contains(value); }

    private void synchronizeActivation(FormInvoiceEntity form) {
        if (TemplateDocumentType.isErrorNotice(form.getDocumentType())
                || TemplateDocumentType.isRegisterInvoice(form.getDocumentType())) {
            if (Integer.valueOf(1).equals(form.getStatus())) {
                form.setStatus(0);
                repo.deactivateSystemDocumentType(form.getDocumentType(), form.getId());
                form.setStatus(1);
            }
            return;
        }
        if (!Integer.valueOf(0).equals(form.getSystem())) return;
        boolean active = Integer.valueOf(1).equals(form.getStatus());
        if (active) {
            List<FormInvoiceEntity> previouslyActive = form.getCategory() == 6
                    ? repo.findByCompanyIdAndSystemAndCategoryAndStockIssueTypeAndStatus(
                            form.getCompanyId(), form.getSystem(), form.getCategory(), form.getStockIssueType(), 1)
                    : repo.findByCompanyIdAndSystemAndCategoryAndStatus(
                            form.getCompanyId(), form.getSystem(), form.getCategory(), 1);
            previouslyActive.stream()
                    .filter(item -> !Objects.equals(item.getId(), form.getId()))
                    .forEach(this::deactivateCounter);

            form.setStatus(0);
            if (form.getCategory() == 6) repo.deactivateOthersByStockIssueType(form.getCompanyId(), form.getCategory(), form.getStockIssueType(), form.getId());
            else repo.deactivateOthers(form.getCompanyId(), form.getCategory(), form.getId());
            form.setStatus(1);

            List<FormInvoiceEntity> inactiveForms = form.getCategory() == 6
                    ? repo.findByCompanyIdAndSystemAndCategoryAndStockIssueTypeAndStatus(
                            form.getCompanyId(), form.getSystem(), form.getCategory(), form.getStockIssueType(), 0)
                    : repo.findByCompanyIdAndSystemAndCategoryAndStatus(
                            form.getCompanyId(), form.getSystem(), form.getCategory(), 0);
            inactiveForms.stream()
                    .filter(item -> !Objects.equals(item.getId(), form.getId()))
                    .forEach(this::deactivateCounter);
        }
        if (!active) {
            deactivateCounter(form);
            return;
        }
        List<InvoiceNumberEntity> counters = invoiceNumberRepository.findByCompanyIdAndFormId(form.getCompanyId(), form.getId());
        InvoiceNumberEntity counter = counters.stream()
                .filter(item -> Objects.equals(item.getStatus(), 1))
                .findFirst()
                .orElse(counters.isEmpty() ? new InvoiceNumberEntity() : counters.getFirst());
        if (counter.getId() == null) {
            counter.setCompanyId(form.getCompanyId());
            counter.setFormId(form.getId());
            counter.setCategory(form.getCategory());
            counter.setTotal(existingInvoiceMaxNo(form));
            counter.setStatus(1);
            counter.setCreatedAt(LocalDateTime.now());
        }
        if (counter.getTotal() == null) counter.setTotal(0);
        counter.setStatus(1);
        counter.setUpdatedAt(LocalDateTime.now());
        invoiceNumberRepository.save(counter);
    }

    private void deactivateCounter(FormInvoiceEntity form) {
        if (form == null || form.getCompanyId() == null || form.getId() == null) return;
        List<InvoiceNumberEntity> counters = invoiceNumberRepository.findByCompanyIdAndFormId(
                form.getCompanyId(), form.getId());
        LocalDateTime now = LocalDateTime.now();
        for (InvoiceNumberEntity counter : counters) {
            counter.setStatus(0);
            counter.setUpdatedAt(now);
            invoiceNumberRepository.save(counter);
        }
    }

    private int existingInvoiceMaxNo(FormInvoiceEntity form) {
        Integer maxNo = invoices.findMaxNoByCompanyIdAndFormId(
                Math.toIntExact(form.getCompanyId()), Math.toIntExact(form.getId()));
        return maxNo == null ? 0 : maxNo;
    }

    private static boolean changed(Object patch, Object current) { return patch != null && !patch.equals(current); }

    private FormInvoiceEntity copyForYear(FormInvoiceEntity source, String targetSerial, String targetYear) {
        if (source.getTemplateVersionId() == null) {
            throw new IllegalArgumentException("Mẫu hóa đơn chưa có phiên bản thiết kế hợp lệ");
        }
        var access = new vn.hoadon.invoice.template.service.TemplateAccess(source.getCompanyId(), source.getUserId(), false);
        var details = invoiceTemplates.clonePublished(
                source.getName(),
                source.getCategory(),
                source.getDocumentType(),
                formTemplates.latestPublished(source.getId()).getId(),
                false,
                "year-" + targetYear + "-form-" + source.getId(),
                access);

        FormInvoiceEntity copy = new FormInvoiceEntity();
        copy.setCompanyId(source.getCompanyId());
        copy.setUserId(source.getUserId());
        copy.setName(source.getName());
        copy.setFormCode(source.getFormCode());
        copy.setSerial(targetSerial);
        copy.setSystem(0);
        copy.setDocumentType(source.getDocumentType());
        copy.setType(source.getType());
        copy.setCategory(source.getCategory());
        copy.setStockIssueType(source.getStockIssueType());
        copy.setHaveCode(source.getHaveCode());
        copy.setStatus(0);
        copy.setTemplateId(details.template().getId());
        copy.setTemplateVersionId(details.versions().getFirst().getId());
        return create(copy, null);
    }

    private static boolean sameConfiguration(FormInvoiceEntity source, FormInvoiceEntity candidate, String targetSerial) {
        return Objects.equals(candidate.getCompanyId(), source.getCompanyId())
                && Objects.equals(candidate.getSystem(), 0)
                && Objects.equals(candidate.getDocumentType(), source.getDocumentType())
                && Objects.equals(candidate.getFormCode(), source.getFormCode())
                && Objects.equals(candidate.getSerial(), targetSerial)
                && Objects.equals(candidate.getCategory(), source.getCategory())
                && Objects.equals(candidate.getType(), source.getType())
                && Objects.equals(candidate.getStockIssueType(), source.getStockIssueType())
                && Objects.equals(candidate.getHaveCode(), source.getHaveCode());
    }

    private static String replaceSerialYear(String serial, String targetYear) {
        if (serial == null) return null;
        Matcher matcher = YEAR_SERIAL.matcher(serial.trim());
        return matcher.matches() ? matcher.group(1) + targetYear + matcher.group(3) : null;
    }

    @Override
    @Transactional
    public void delete(Long id) {
        var form = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mẫu"));
        lockCompany(form);
        if (!Integer.valueOf(0).equals(form.getStatus()) || invoices.existsByFormId(Math.toIntExact(id))) {
            throw new IllegalArgumentException("Mẫu đang được sử dụng; hãy ngừng kích hoạt và xóa hết hóa đơn trước khi xóa mẫu");
        }
        var counters = invoiceNumberRepository.findByCompanyIdAndFormId(form.getCompanyId(), id);
        if (!counters.isEmpty()) {
            invoiceNumberRepository.deleteAll(counters);
            invoiceNumberRepository.flush();
        }
        var access = new vn.hoadon.invoice.template.service.TemplateAccess(
                form.getCompanyId(), form.getUserId() == null ? 0L : form.getUserId(), Integer.valueOf(1).equals(form.getSystem()));
        String photo = form.getPhoto();
        formTemplates.deleteForForm(id, access);
        repo.delete(form);
        repo.flush();
        if (photo != null && !repo.existsByPhoto(photo)) templateStorageCleanup.deletePhoto(photo);
    }
}
