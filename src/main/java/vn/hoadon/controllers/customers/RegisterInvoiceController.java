package vn.hoadon.controllers.customers;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import vn.hoadon.controllers.base.BaseController;
import vn.hoadon.dto.registerinvoice.RegisterInvoicePrefillDto;
import vn.hoadon.dto.registerinvoice.RegisterInvoiceUpsertRequest;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.HashInvoiceEntity;
import vn.hoadon.entity.LegalRepresentativeEntity;
import vn.hoadon.entity.RegisterInvoiceEntity;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.HashInvoiceRepository;
import vn.hoadon.repositories.LegalRepresentativeRepository;
import vn.hoadon.repositories.RegisterInvoiceRepository;
import vn.hoadon.services.RegisterInvoiceService;
import vn.hoadon.services.HistoryService;
import vn.hoadon.services.TaxAuthorityService;
import vn.hoadon.dto.history.HistoryDto;
import vn.hoadon.services.patvan.PatvanMessageType;
import vn.hoadon.services.patvan.PatvanPostResult;
import vn.hoadon.services.patvan.PatvanTransmissionService;
import vn.hoadon.invoice.template.service.RegisterInvoiceDocumentService;
import vn.hoadon.util.UploadPath;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

@RestController
@RequestMapping("/v1/register-invoices")
public class RegisterInvoiceController extends BaseController {
    private static final Logger log = LoggerFactory.getLogger(RegisterInvoiceController.class);
    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );
    private static final String REGISTER_IMPORT_DIR = "importtokhai";
    private static final String REGISTER_TEMPLATE_FILE = "mau-import-to-khai.xlsx";
    private static final long REGISTER_TEMPLATE_OWNER_ID = 1L;

    private final RegisterInvoiceService service;
    private final CompanyRepository companyRepository;
    private final LegalRepresentativeRepository legalRepresentativeRepository;
    private final RegisterInvoiceRepository registerInvoiceRepository;
    private final TaxAuthorityService taxAuthorityService;
    private final PatvanTransmissionService patvanTransmissionService;
    private final RegisterInvoiceDocumentService documentService;
    @Autowired private HashInvoiceRepository hashInvoiceRepository;
    @Autowired(required = false)
    private HistoryService historyService;
    private final ObjectMapper mapper = new ObjectMapper();

    @PersistenceContext
    private EntityManager entityManager;

    public RegisterInvoiceController(RegisterInvoiceService service,
                                     CompanyRepository companyRepository,
                                     LegalRepresentativeRepository legalRepresentativeRepository,
                                     RegisterInvoiceRepository registerInvoiceRepository,
                                     TaxAuthorityService taxAuthorityService,
                                     PatvanTransmissionService patvanTransmissionService,
                                     RegisterInvoiceDocumentService documentService) {
        this.service = service;
        this.companyRepository = companyRepository;
        this.legalRepresentativeRepository = legalRepresentativeRepository;
        this.registerInvoiceRepository = registerInvoiceRepository;
        this.taxAuthorityService = taxAuthorityService;
        this.patvanTransmissionService = patvanTransmissionService;
        this.documentService = documentService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<RegisterInvoiceEntity> getById(@PathVariable Long id) {
        permission("register-invoice-list");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.status(403).build();
        }
        Optional<RegisterInvoiceEntity> entityOpt = service.findById(id);
        if (entityOpt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoiceEntity entity = entityOpt.get();
        if (!canAccessRegisterInvoice(user, entity)) {
            return ResponseEntity.status(403).build();
        }
        return ResponseEntity.ok(entity);
    }

    @GetMapping
    public ResponseEntity<List<RegisterInvoiceEntity>> list(
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long userId) {
        permission("register-invoice-list");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.ok(List.of());
        }
        // Luôn lấy theo công ty của tài khoản đang đăng nhập, bỏ qua companyId/userId từ query.
        return ResponseEntity.ok(service.findByCompany(user.getCompanyId()));
    }

    @GetMapping("/prefill")
    public ResponseEntity<Map<String, Object>> prefill(
            @RequestParam(required = false) Integer declarationType,
            @RequestParam(required = false) LocalDate effectiveDate) {
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.badRequest().build();
        }
        Optional<RegisterInvoicePrefillDto> dtoOpt = service.prefill(user.getCompanyId(), declarationType, effectiveDate);
        if (dtoOpt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoicePrefillDto dto = dtoOpt.get();
        Map<String, Object> res = new HashMap<>();
        res.put("declarationType", dto.getDeclarationType());
        res.put("effectiveDate", dto.getEffectiveDate());
        res.put("companyName", dto.getCompanyName());
        res.put("taxCode", dto.getTaxCode());
        res.put("taxAuthorityName", dto.getTaxAuthorityName());
        res.put("contactAddress", dto.getContactAddress());
        res.put("contactEmail", dto.getContactEmail());
        res.put("legalFullname", dto.getLegalFullname());
        res.put("legalPhone", dto.getLegalPhone());
        res.put("legalCitizenId", dto.getLegalCitizenId());
        res.put("legalPassportNo", dto.getLegalPassportNo());
        res.put("legalNationalityCode", dto.getLegalNationalityCode());
        res.put("legalNationalityName", dto.getLegalNationalityName());
        res.put("legalDateOfBirth", dto.getLegalDateOfBirth());
        res.put("legalGender", dto.getLegalGender());
        Map<String, Object> companyData = new HashMap<>();
        companyData.put("name", dto.getCompanyName());
        companyData.put("email", dto.getContactEmail());
        companyData.put("address", dto.getContactAddress());
        companyData.put("taxCode", dto.getTaxCode());
        res.put("company", companyData);
        Map<String, Object> legal = new HashMap<>();
        legal.put("fullname", dto.getLegalFullname());
        legal.put("phone", dto.getLegalPhone());
        legal.put("citizen_id", dto.getLegalCitizenId());
        legal.put("passport_no", dto.getLegalPassportNo());
        legal.put("nationality_code", dto.getLegalNationalityCode());
        legal.put("nationality_name", dto.getLegalNationalityName());
        legal.put("date_of_birth", dto.getLegalDateOfBirth());
        legal.put("gender", dto.getLegalGender());
        res.put("legalRepresentative", legal);
        companyRepository.findById(user.getCompanyId()).ifPresent(currentCompany -> {
            res.put("taxAuthorityCityCode", currentCompany.getTaxAuthorityCity() == null ? null : currentCompany.getTaxAuthorityCity().getCode());
            res.put("taxAuthorityNameCode", currentCompany.getTaxAuthority() == null ? null : currentCompany.getTaxAuthority().getCode());
        });
        return ResponseEntity.ok(res);
    }

    @GetMapping("/declaration-profile/options")
    public ResponseEntity<Map<String, Object>> declarationProfileOptions() {
        permission("register-invoice-save");
        List<Map<String, Object>> cities = taxAuthorityService.listCities().stream()
                .map(item -> Map.<String, Object>of("value", item.getCode(), "text", item.getName()))
                .toList();
        return ResponseEntity.ok(Map.of("cities", cities));
    }

    @GetMapping("/declaration-profile/authorities")
    public ResponseEntity<List<Map<String, Object>>> declarationProfileAuthorities(@RequestParam Integer parentCode) {
        permission("register-invoice-save");
        Optional<vn.hoadon.entity.TaxAuthorityEntity> city = taxAuthorityService.findByCode(parentCode);
        if (city.isEmpty()) return ResponseEntity.ok(List.of());
        List<Map<String, Object>> authorities = taxAuthorityService.listByParentActive(city.get().getId()).stream()
                .map(item -> Map.<String, Object>of("value", item.getCode(), "text", item.getName()))
                .toList();
        return ResponseEntity.ok(authorities);
    }

    @GetMapping("/template")
    public ResponseEntity<?> downloadImportTemplate() {
        permission("register-invoice-save");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) return ResponseEntity.status(403).build();
        try {
            Path template = findRegisterImportTemplate();
            if (template == null) {
                return ResponseEntity.status(404).body("Chưa có file mẫu import tờ khai");
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"mau-import-to-khai.xlsx\"")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0")
                    .header("Pragma", "no-cache")
                    .contentType(XLSX_MEDIA_TYPE)
                    .body(Files.readAllBytes(template));
        } catch (Exception ex) {
            return ResponseEntity.status(500).body("Không thể đọc file mẫu import tờ khai");
        }
    }

    private Path findRegisterImportTemplate() throws java.io.IOException {
        Path defaultTemplate = UploadPath.resolveCompanyTypeDir(REGISTER_TEMPLATE_OWNER_ID, REGISTER_IMPORT_DIR)
                .resolve(REGISTER_TEMPLATE_FILE)
                .normalize();
        return Files.isRegularFile(defaultTemplate) ? defaultTemplate : null;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> importDeclaration(@RequestParam("file") org.springframework.web.multipart.MultipartFile file) {
        permission("register-invoice-save");
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body("Vui lòng chọn file Excel");
        }
        String filename = Objects.toString(file.getOriginalFilename(), "").toLowerCase(Locale.ROOT);
        if (!(filename.endsWith(".xlsx") || filename.endsWith(".xls"))) {
            return ResponseEntity.badRequest().body("Chỉ hỗ trợ file Excel .xlsx hoặc .xls");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body("File Excel không được vượt quá 5 MB");
        }
        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet main = workbook.getSheet("Thông tin tờ khai");
            if (main == null && workbook.getNumberOfSheets() > 0) main = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            if (main == null || main.getRow(0) == null
                    || !cellText(main.getRow(0).getCell(0), formatter).startsWith("Tờ khai - ")
                    || main.getRow(0).getLastCellNum() < 52) {
                return ResponseEntity.badRequest().body("File Excel không đúng cấu trúc mẫu tờ khai 52 cột");
            }
            Row row = main.getRow(1);
            if (row == null || cellText(row.getCell(0), formatter).isBlank()) {
                return ResponseEntity.badRequest().body("File Excel chưa có dòng dữ liệu tờ khai");
            }
            Map<String, Object> result = new LinkedHashMap<>();
            String declarationType = cellText(row.getCell(0), formatter);
            if (!declarationType.equals("1") && !declarationType.equals("2")) {
                return ResponseEntity.badRequest().body("Loại tờ khai phải là 1 hoặc 2");
            }
            result.put("declarationType", Integer.parseInt(declarationType));
            putIfPresent(result, "declarationDate", cellText(row.getCell(1), formatter));
            putIfPresent(result, "invoiceForms", splitCodes(cellText(row.getCell(2), formatter)));
            putIfPresent(result, "sendMethodsA", splitCodes(cellText(row.getCell(3), formatter)));
            putIfPresent(result, "sendMethodsB", splitCodes(cellText(row.getCell(4), formatter)));
            putIfPresent(result, "sendMethodsC", splitCodes(cellText(row.getCell(5), formatter)));
            putIfPresent(result, "transferMethods", splitCodes(cellText(row.getCell(6), formatter)));
            putIfPresent(result, "invoiceTypes", splitCodes(cellText(row.getCell(7), formatter)));
            putIfPresent(result, "createPlace", cellText(row.getCell(8), formatter));

            result.put("digitalCertificates", readFlatRow(row, 9, formatter,
                    "orgName", "serialNo", "signFromDate", "signToDate", "sigRegMethod"));
            result.put("solutionProviders", readFlatRow(row, 14, formatter,
                    "orgName", "taxCode", "fromDate", "toDate", "note"));
            result.put("transmitProviders", readFlatRow(row, 19, formatter,
                    "orgName", "taxCode", "fromDate", "toDate", "note"));
            result.put("invoiceSuspend", readFlatRow(row, 24, formatter,
                    "organName", "organTaxCode", "serialNo", "fromDate", "toDate", "note"));
            result.put("dependentUnits", readFlatRow(row, 30, formatter,
                    "name", "taxCode", "fromDate", "toDate", "note"));
            result.put("authorizedLookupUnits", readFlatRow(row, 35, formatter,
                    "name", "taxCode", "invoiceSalePurchase", "dataFromDate", "dataToDate", "authFromDate", "authToDate", "note"));
            result.put("integratedDocuments", readFlatRow(row, 43, formatter,
                    "invoiceType", "formNo", "serial", "name", "taxCode", "purpose", "fromDate", "toDate", "note"));
            return ResponseEntity.ok(result);
        } catch (Exception ex) {
            log.warn("Import tờ khai thất bại, file={}", file.getOriginalFilename(), ex);
            return ResponseEntity.badRequest().body("Không đọc được file Excel. Vui lòng dùng đúng file mẫu tờ khai.");
        }
    }

    private String cellText(Cell cell, DataFormatter formatter) {
        if (cell == null) return "";
        if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            try {
                return cell.getLocalDateTimeCellValue().toLocalDate().toString();
            } catch (Exception ignored) { }
        }
        return formatter.formatCellValue(cell).trim();
    }

    private void putIfPresent(Map<String, Object> result, String key, String value) {
        if (value != null && !value.isBlank()) result.put(key, value);
    }

    private void putIfPresent(Map<String, Object> result, String key, List<String> value) {
        if (value != null && !value.isEmpty()) result.put(key, value);
    }

    private List<String> splitCodes(String value) {
        if (value == null || value.isBlank()) return List.of();
        return Arrays.stream(value.split("[,;|\\n]"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }

    private List<Map<String, Object>> readFlatRow(Row row, int startColumn, DataFormatter formatter, String... keys) {
        Map<String, Object> item = new LinkedHashMap<>();
        boolean hasValue = false;
        for (int columnIndex = 0; columnIndex < keys.length; columnIndex++) {
            String value = cellText(row.getCell(startColumn + columnIndex), formatter);
            if (!value.isBlank()) hasValue = true;
            item.put(keys[columnIndex], value);
        }
        return hasValue ? List.of(item) : List.of();
    }

    @PostMapping("/declaration-profile")
    @Transactional
    public ResponseEntity<?> updateDeclarationProfile(@RequestBody Map<String, Object> body) {
        permission("register-invoice-save");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) return ResponseEntity.status(403).build();
        CompanyEntity company = companyRepository.findById(user.getCompanyId()).orElse(null);
        if (company == null || company.getDeletedAt() != null) return ResponseEntity.notFound().build();

        Map<String, Object> values = body == null ? Collections.emptyMap() : body;
        String companyName = text(values.get("companyName"));
        String companyAddress = text(values.get("companyAddress"));
        String companyEmail = text(values.get("companyEmail"));
        String representName = text(values.get("representName"));
        String representPhone = text(values.get("representPhone"));
        String citizenId = text(values.get("representCitizenIdent"));
        String nationalityCode = text(values.get("representNationalityCode")).toUpperCase(Locale.ROOT);
        String nationalityName = text(values.get("representNationalityName"));
        LocalDate dateOfBirth = parseDate(text(values.get("representDateBirth")), null);
        Integer gender = toInteger(values.get("representGender"));
        Integer cityCode = toInteger(values.get("taxAuthorityCity"));
        Integer authorityCode = toInteger(values.get("taxAuthorityName"));

        Map<String, String> errors = new LinkedHashMap<>();
        addRequired(errors, "companyName", companyName, "tên đơn vị");
        addRequired(errors, "companyAddress", companyAddress, "địa chỉ");
        addRequired(errors, "companyEmail", companyEmail, "email đơn vị");
        addRequired(errors, "representName", representName, "họ và tên người đại diện");
        addRequired(errors, "representPhone", representPhone, "điện thoại người đại diện");
        addRequired(errors, "representCitizenIdent", citizenId, "căn cước công dân");
        addRequired(errors, "representNationalityCode", nationalityCode, "mã quốc tịch");
        addRequired(errors, "representNationalityName", nationalityName, "quốc tịch");
        if (dateOfBirth == null) errors.put("representDateBirth", "Vui lòng nhập ngày sinh người đại diện");
        if (gender == null || (gender != 0 && gender != 1)) errors.put("representGender", "Vui lòng chọn giới tính");
        if (cityCode == null || taxAuthorityService.findByCode(cityCode).isEmpty()) {
            errors.put("taxAuthorityCity", "Vui lòng chọn cục thuế Tỉnh/Thành");
        }
        if (authorityCode == null || taxAuthorityService.findByCode(authorityCode).isEmpty()) {
            errors.put("taxAuthorityName", "Vui lòng chọn cơ quan thuế quản lý");
        }
        if (!nationalityCode.matches("[A-Z]{2}")) {
            errors.put("representNationalityCode", "Mã quốc tịch phải gồm 2 chữ cái");
        }
        if (nationalityName.length() > 50) {
            errors.put("representNationalityName", "Quốc tịch không được vượt quá 50 ký tự");
        }
        if (!errors.isEmpty()) return profileValidationError(errors);

        company.setName(companyName);
        company.setContactAddress(companyAddress);
        company.setContactMail(companyEmail);
        taxAuthorityService.findByCode(cityCode).ifPresent(company::setTaxAuthorityCity);
        taxAuthorityService.findByCode(authorityCode).ifPresent(company::setTaxAuthority);
        companyRepository.save(company);

        LegalRepresentativeEntity representative = legalRepresentativeRepository.findByCompanyId(user.getCompanyId())
                .orElseGet(LegalRepresentativeEntity::new);
        representative.setCompanyId(user.getCompanyId());
        representative.setFullname(representName);
        representative.setPhone(representPhone);
        representative.setCitizenId(citizenId);
        representative.setNationalityCode(nationalityCode);
        representative.setNationalityName(nationalityName);
        representative.setDateOfBirth(dateOfBirth);
        representative.setGender(gender);
        legalRepresentativeRepository.save(representative);
        return ResponseEntity.ok(Map.of("message", "Đã cập nhật thông tin Hồ sơ"));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody RegisterInvoiceUpsertRequest req) {
        permission("register-invoice-save");
        UserEntity user = currentUser();
        if (user == null || user.getId() == null || user.getCompanyId() == null) {
            return ResponseEntity.badRequest().build();
        }
        RegisterInvoiceEntity entity = new RegisterInvoiceEntity();
        CompanyEntity company = companyRepository.findById(user.getCompanyId()).orElse(null);
        if (company == null || company.getDeletedAt() != null || Integer.valueOf(0).equals(company.getStatus())) {
            return ResponseEntity.status(403).build();
        }
        Map<String, String> profileErrors = declarationProfileErrors(company, user.getCompanyId());
        if (!profileErrors.isEmpty()) return profileValidationError(profileErrors);
        if (Integer.valueOf(2).equals(company.getStatus()) && hasTaxPendingDeclaration(user.getCompanyId())) {
            return ResponseEntity.status(409).body(Map.of("message", "Tờ khai đang chờ cơ quan thuế phản hồi"));
        }
        entity.setCompanyId(user.getCompanyId());
        entity.setUserId(user.getId());
        entity.setDeclarationCode(null);
        entity.setIdAttr(UUID.randomUUID().toString().replace("-", "").toUpperCase());
        entity.setCode(null);
        entity.setDeclarationType(req.getDeclarationType() != null ? req.getDeclarationType() : 1);
        entity.setFormPattern(req.getFormPattern() != null ? req.getFormPattern() : "01/ĐKTĐ-HĐĐT");
        entity.setDeclarationDate(parseDate(req.getDeclarationDate(), LocalDate.now()));
        entity.setCreatePlace(req.getCreatePlace());
        // Ngừng lấy effectiveDate từ request; ban đầu để null
        entity.setEffectiveDate(null);
        entity.setInvoiceForms(toStringList(req.getInvoiceForms()));
        entity.setInvoiceTypes(toStringList(req.getInvoiceTypes()));
        entity.setTransferMethods(toStringList(req.getTransferMethods()));
        entity.setSendMethods(toStringList(req.getSendMethods()));
        entity.setDigitalCertificates(toStringList(req.getDigitalCertificates()));
        entity.setSolutionProviders(toStringList(req.getSolutionProviders()));
        entity.setTransmitProviders(toStringList(req.getTransmitProviders()));
        entity.setInvoiceSuspend(toStringList(req.getInvoiceSuspend()));
        entity.setDependentUnits(toStringList(req.getDependentUnits()));
        entity.setAuthorizedLookupUnits(toStringList(req.getAuthorizedLookupUnits()));
        entity.setIntegratedDocuments(toStringList(req.getIntegratedDocuments()));
        entity.setStatus(0);
        RegisterInvoiceEntity created = service.create(entity);
        return ResponseEntity.created(URI.create("/v1/register-invoices/" + created.getId())).body(created);
    }

    @PutMapping("/{id}/get")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody RegisterInvoiceUpsertRequest req) {
        permission("register-invoice-save");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.badRequest().build();
        }
        Optional<RegisterInvoiceEntity> existingOpt = service.findById(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        RegisterInvoiceEntity existing = existingOpt.get();
        if (!user.getCompanyId().equals(existing.getCompanyId())) {
            return ResponseEntity.status(403).build();
        }
        if (existing.getStatus() != null && existing.getStatus() != 0) {
            return ResponseEntity.badRequest().build();
        }
        CompanyEntity company = companyRepository.findById(user.getCompanyId()).orElse(null);
        if (company == null || company.getDeletedAt() != null) return ResponseEntity.status(403).build();
        Map<String, String> profileErrors = declarationProfileErrors(company, user.getCompanyId());
        if (!profileErrors.isEmpty()) return profileValidationError(profileErrors);
        RegisterInvoiceEntity patch = new RegisterInvoiceEntity();
        patch.setCompanyId(existing.getCompanyId());
        patch.setUserId(existing.getUserId() != null ? existing.getUserId() : user.getId());
        patch.setDeclarationCode(existing.getDeclarationCode());
        patch.setIdAttr(existing.getIdAttr());
        patch.setCode(existing.getCode());
        patch.setDeclarationType(req.getDeclarationType() != null ? req.getDeclarationType() : existing.getDeclarationType());
        patch.setFormPattern(req.getFormPattern() != null ? req.getFormPattern() : existing.getFormPattern());
        patch.setDeclarationDate(parseDate(req.getDeclarationDate(), existing.getDeclarationDate()));
        patch.setCreatePlace(req.getCreatePlace() != null ? req.getCreatePlace() : existing.getCreatePlace());
        patch.setEffectiveDate(existing.getEffectiveDate());
        patch.setInvoiceForms(req.getInvoiceForms() != null ? toStringList(req.getInvoiceForms()) : existing.getInvoiceForms());
        patch.setInvoiceTypes(req.getInvoiceTypes() != null ? toStringList(req.getInvoiceTypes()) : existing.getInvoiceTypes());
        patch.setTransferMethods(req.getTransferMethods() != null ? toStringList(req.getTransferMethods()) : existing.getTransferMethods());
        patch.setSendMethods(req.getSendMethods() != null ? toStringList(req.getSendMethods()) : existing.getSendMethods());
        patch.setDigitalCertificates(req.getDigitalCertificates() != null ? toStringList(req.getDigitalCertificates()) : existing.getDigitalCertificates());
        patch.setSolutionProviders(req.getSolutionProviders() != null ? toStringList(req.getSolutionProviders()) : existing.getSolutionProviders());
        patch.setTransmitProviders(req.getTransmitProviders() != null ? toStringList(req.getTransmitProviders()) : existing.getTransmitProviders());
        patch.setInvoiceSuspend(req.getInvoiceSuspend() != null ? toStringList(req.getInvoiceSuspend()) : existing.getInvoiceSuspend());
        patch.setDependentUnits(req.getDependentUnits() != null ? toStringList(req.getDependentUnits()) : existing.getDependentUnits());
        patch.setAuthorizedLookupUnits(req.getAuthorizedLookupUnits() != null ? toStringList(req.getAuthorizedLookupUnits()) : existing.getAuthorizedLookupUnits());
        patch.setIntegratedDocuments(req.getIntegratedDocuments() != null ? toStringList(req.getIntegratedDocuments()) : existing.getIntegratedDocuments());
        patch.setSignedXml(existing.getSignedXml());
        patch.setSignatureInfo(existing.getSignatureInfo());
        patch.setStatus(existing.getStatus());
        Optional<RegisterInvoiceEntity> updated = service.update(id, patch);
        return updated.map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/send")
    public ResponseEntity<?> sendToCQT(@PathVariable Long id) {
        permission("register-invoice-send");
        UserEntity user = currentUser();
        if (user == null) return ResponseEntity.status(403).build();
        Optional<RegisterInvoiceEntity> opt = service.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoiceEntity entity = opt.get();
        Integer role = user.getRole();
        boolean isRoot = role != null && role == 0;
        if (!isRoot) {
            if (user.getCompanyId() == null || !user.getCompanyId().equals(entity.getCompanyId())) {
                return ResponseEntity.status(403).build();
            }
        }
        CompanyEntity company = companyRepository.findById(entity.getCompanyId()).orElse(null);
        if (company == null) return ResponseEntity.badRequest().body(Map.of("message", "Không tìm thấy công ty của tờ khai"));
        if (entity.getStatus() == null || (entity.getStatus() != 1 && entity.getStatus() != 2)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Tờ khai chưa được ký số hoặc không ở trạng thái được gửi"));
        }
        if (entity.getSignedXml() == null || entity.getSignedXml().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        String taxCode = company != null ? company.getTaxcode() : null;
        PatvanPostResult patvanResult;
        try {
            patvanResult = patvanTransmissionService.postXml(PatvanMessageType.DKSD, entity.getSignedXml(), taxCode);
        } catch (PatvanTransmissionService.PatvanException e) {
            log.error("Send register invoice {} to PATVAN UAT failed: {}", id, e.getMessage(), e);
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
        insertHistoryRow(entity.getCompanyId(), user.getId(), "register_invoices", entity.getId(),
                "Gửi Đăng ký/Thay đổi thông tin sử dụng hóa đơn điện tử", "Mã thông điệp 100", 1, 1, 100, entity.getSignedXml());
        // 2. Cập nhật status = 2 (Đã ký) theo yêu cầu khi gửi thành công
        RegisterInvoiceEntity patch = cloneEntityPreserveAll(entity);
        patch.setCode(patvanResult.maThongdiep());
        patch.setStatus(2);
        patch.setResponseReceiveFile(null);
        patch.setResponseAcceptFile(null);
        service.update(id, patch);
        return ResponseEntity.accepted().body(Map.of(
                "id", id,
                "status", 2,
                "maThongdiep", patvanResult.maThongdiep(),
                "message", patvanResult.message()
        ));
    }

    // Hàm hỗ trợ lưu lịch sử bằng JPA thay cho SQL thô
    private void insertHistoryRow(Long companyId, Long userId, String tableName, Long tableId,
                                  String title, String description, Integer showNotify, Integer status,
                                  Integer type, String xmlData) {
        try {
            if (historyService == null) return;
            HistoryDto dto = new HistoryDto();
            dto.setCompanyId(companyId);
            dto.setUserId(userId);
            dto.setTableName(tableName);
            dto.setTableId(tableId);
            dto.setTitle(title);
            dto.setDescription(description);
            dto.setShowNotify(showNotify);
            dto.setStatus(status);
            dto.setType(type);
            dto.setXmlData(xmlData);
            historyService.save(dto);
        } catch (Exception ignored) {
        }
    }

    // Hàm hỗ trợ clone entity và giữ toàn bộ trường để ghi đè an toàn
    private RegisterInvoiceEntity cloneEntityPreserveAll(RegisterInvoiceEntity src) {
        if (src == null) return new RegisterInvoiceEntity();
        RegisterInvoiceEntity e = new RegisterInvoiceEntity();
        e.setCompanyId(src.getCompanyId());
        e.setUserId(src.getUserId());
        e.setDeclarationCode(src.getDeclarationCode());
        e.setIdAttr(src.getIdAttr());
        e.setCode(src.getCode());
        e.setDeclarationType(src.getDeclarationType());
        e.setFormPattern(src.getFormPattern());
        e.setDeclarationDate(src.getDeclarationDate());
        e.setCreatePlace(src.getCreatePlace());
        e.setEffectiveDate(src.getEffectiveDate());
        e.setInvoiceForms(src.getInvoiceForms());
        e.setInvoiceTypes(src.getInvoiceTypes());
        e.setTransferMethods(src.getTransferMethods());
        e.setSendMethods(src.getSendMethods());
        e.setDigitalCertificates(src.getDigitalCertificates());
        e.setSolutionProviders(src.getSolutionProviders());
        e.setTransmitProviders(src.getTransmitProviders());
        e.setInvoiceSuspend(src.getInvoiceSuspend());
        e.setDependentUnits(src.getDependentUnits());
        e.setAuthorizedLookupUnits(src.getAuthorizedLookupUnits());
        e.setIntegratedDocuments(src.getIntegratedDocuments());
        e.setSignedXml(src.getSignedXml());
        e.setSignatureInfo(src.getSignatureInfo());
        try { e.setSignDate(src.getSignDate()); } catch (NoSuchMethodError | Exception ignored) {}
        e.setResponseReceiveFile(src.getResponseReceiveFile());
        e.setResponseAcceptFile(src.getResponseAcceptFile());
        e.setStatus(src.getStatus());
        return e;
    }

    @GetMapping("/list")
    public Map<String, Object> listPaged(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) Integer declarationType
    ) {
        permission("register-invoice-list");
        UserEntity user = currentUser();
        Long actorCompanyId = user != null ? user.getCompanyId() : null;
        companyId = actorCompanyId;

        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RegisterInvoiceEntity> p;

        // Nếu companyId vẫn null (không có phạm vi), trả về phân trang rỗng
        if (companyId == null) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("data", List.of());
            empty.put("total", 0);
            empty.put("per_page", size);
            empty.put("current_page", page);
            empty.put("last_page", 1);
            empty.put("from", 0);
            empty.put("to", 0);
            empty.put("prev_page_url", null);
            empty.put("next_page_url", null);
            return empty;
        }

        if (status != null) {
            p = service.pageByCompanyAndStatus(companyId, status, pageable);
        } else {
            p = service.pageByCompany(companyId, pageable);
        }

        if (keyword != null && !keyword.isBlank()) {
            Set<Long> ids = p.getContent().stream().map(RegisterInvoiceEntity::getCompanyId).collect(Collectors.toSet());
            Map<Long, CompanyEntity> map = new HashMap<>();
            if (!ids.isEmpty()) {
                for (CompanyEntity c : companyRepository.findAllById(ids)) {
                    map.put(c.getId(), c);
                }
            }
            String kw = keyword.toLowerCase();
            List<RegisterInvoiceEntity> filtered = p.getContent().stream()
                    .filter(e -> {
                        CompanyEntity c = map.get(e.getCompanyId());
                        String name = c != null && c.getName() != null ? c.getName().toLowerCase() : "";
                        String tax = c != null && c.getTaxcode() != null ? c.getTaxcode().toLowerCase() : "";
                        String code = e.getCode() != null ? e.getCode().toLowerCase() : "";
                        String declarationCode = e.getDeclarationCode() != null ? e.getDeclarationCode().toLowerCase() : "";
                        return name.contains(kw) || tax.contains(kw)
                                || code.contains(kw) || declarationCode.contains(kw);
                    })
                    .toList();
            p = new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
        }

        if (declarationType != null) {
            List<RegisterInvoiceEntity> filteredByDecl = p.getContent().stream()
                    .filter(e -> declarationType.equals(e.getDeclarationType()))
                    .toList();
            p = new org.springframework.data.domain.PageImpl<>(filteredByDecl, pageable, filteredByDecl.size());
        }

        try {
            java.time.LocalDate from = (dateFrom != null && !dateFrom.isBlank()) ? java.time.LocalDate.parse(dateFrom) : null;
            java.time.LocalDate to = (dateTo != null && !dateTo.isBlank()) ? java.time.LocalDate.parse(dateTo) : null;
            if (from != null || to != null) {
                List<RegisterInvoiceEntity> filtered = p.getContent().stream()
                        .filter(e -> {
                            java.time.LocalDate d = e.getDeclarationDate();
                            if (d == null) return false;
                            if (from != null && to == null) {
                                return d.equals(from);
                            }
                            if (from == null && to != null) {
                                return d.equals(to);
                            }
                            boolean geFrom = !d.isBefore(from);
                            boolean leTo = !d.isAfter(to);
                            return geFrom && leTo;
                        })
                        .toList();
                p = new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
            }
        } catch (Exception ignored) {}

        return toPaginationResponse(p);
    }

    private Map<String, Object> toPaginationResponse(Page<RegisterInvoiceEntity> p) {
        Map<String, Object> res = new HashMap<>();
        long total = p.getTotalElements();
        int size = p.getSize();
        int currentPage = p.getNumber() + 1; // bắt đầu từ 1 for frontend
        int lastPage = Math.max(1, p.getTotalPages());
        int numberOfElements = p.getNumberOfElements();
        long from = total == 0 ? 0 : ((long) (currentPage - 1) * size) + 1;
        long to = total == 0 ? 0 : (from + numberOfElements - 1);

        res.put("data", p.getContent());
        res.put("total", total);
        res.put("per_page", size);
        res.put("current_page", currentPage);
        res.put("last_page", lastPage);
        res.put("from", from);
        res.put("to", to);
        res.put("prev_page_url", currentPage > 1 ? currentPage - 1 : null);
        res.put("next_page_url", currentPage < lastPage ? currentPage + 1 : null);
        return res;
    }

    private LocalDate parseDate(String v, LocalDate def) {
        if (v == null || v.isBlank()) return def;
        try { return LocalDate.parse(v); } catch (Exception e) { return def; }
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private Integer toInteger(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.intValue();
        try { return Integer.valueOf(String.valueOf(value)); } catch (Exception e) { return null; }
    }

    private void addRequired(Map<String, String> errors, String field, String value, String label) {
        if (value == null || value.isBlank()) errors.put(field, "Vui lòng nhập " + label);
    }

    private ResponseEntity<?> profileValidationError(Map<String, String> errors) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", "Vui lòng bổ sung thông tin Hồ sơ trước khi lưu tờ khai.");
        response.put("errors", errors);
        return ResponseEntity.unprocessableEntity().body(response);
    }

    private Map<String, String> declarationProfileErrors(CompanyEntity company, Long companyId) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (company == null) return errors;
        addRequired(errors, "companyName", company.getName(), "tên đơn vị");
        addRequired(errors, "companyAddress", company.getContactAddress(), "địa chỉ liên hệ");
        addRequired(errors, "companyEmail", company.getContactMail(), "email liên hệ");
        if (company.getTaxAuthorityCity() == null) errors.put("taxAuthorityCity", "Vui lòng chọn cục thuế Tỉnh/Thành");
        if (company.getTaxAuthority() == null) errors.put("taxAuthorityName", "Vui lòng chọn cơ quan thuế quản lý");

        LegalRepresentativeEntity representative = legalRepresentativeRepository.findByCompanyId(companyId).orElse(null);
        if (representative == null) {
            errors.put("representative", "Vui lòng bổ sung thông tin người đại diện pháp luật");
            return errors;
        }
        addRequired(errors, "representName", representative.getFullname(), "họ và tên người đại diện");
        addRequired(errors, "representPhone", representative.getPhone(), "điện thoại người đại diện");
        addRequired(errors, "representCitizenIdent", representative.getCitizenId(), "căn cước công dân");
        addRequired(errors, "representNationalityCode", representative.getNationalityCode(), "mã quốc tịch");
        addRequired(errors, "representNationalityName", representative.getNationalityName(), "quốc tịch");
        if (representative.getDateOfBirth() == null) errors.put("representDateBirth", "Vui lòng nhập ngày sinh người đại diện");
        if (representative.getGender() == null) errors.put("representGender", "Vui lòng chọn giới tính");
        return errors;
    }

    private boolean hasTaxPendingDeclaration(Long companyId) {
        return registerInvoiceRepository.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .findFirst()
                .map(RegisterInvoiceEntity::getStatus)
                .map(status -> !Set.of(3, 5).contains(status))
                .orElse(false);
    }

    private List<String> toStringList(Object v) {
        if (v == null) return null;
        try {
            if (v instanceof List<?> list) {
                List<String> out = new ArrayList<>();
                for (Object o : list) {
                    if (o == null) {
                        out.add(null);
                    } else if (o instanceof String) {
                        out.add((String) o);
                    } else {
                        // Chuyển object thành chuỗi JSON thay vì dùng toString()
                        try {
                            out.add(mapper.writeValueAsString(o));
                        } catch (Exception e) {
                            out.add(String.valueOf(o));
                        }
                    }
                }
                return out;
            }
            if (v instanceof String s) {
                String trimmed = s.trim();
                if (trimmed.isEmpty()) return List.of();
                // Thử mảng JSON trước
                if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    ArrayNode arr = (ArrayNode) mapper.readTree(trimmed);
                    List<String> out = new ArrayList<>();
                    for (JsonNode node : arr) out.add(node.isNull() ? null : node.asText());
                    return out;
                }
                // Dự phòng: CSV
                String[] parts = trimmed.split(",");
                List<String> out = new ArrayList<>();
                for (String p : parts) {
                    if (p == null) continue;
                    String token = p.trim();
                    if (token.startsWith("\"") && token.endsWith("\"")) {
                        token = token.substring(1, token.length() - 1);
                      }
                    if (!token.isEmpty()) out.add(token);
                }
                return out;
            }
            // Tổng quát: serialize sang JSON rồi parse nếu là mảng
            JsonNode node = mapper.valueToTree(v);
            if (node != null && node.isArray()) {
                ArrayNode arr = (ArrayNode) node;
                List<String> out = new ArrayList<>();
                for (JsonNode i : arr) {
                    if (i.isNull()) {
                        out.add(null);
                    } else if (i.isTextual()) {
                        out.add(i.asText());
                    } else {
                        // Chuyển JsonNode về lại chuỗi JSON
                        out.add(mapper.writeValueAsString(i));
                    }
                }
                return out;
            }
            // Giá trị đơn - serialize sang JSON nếu là object
            try {
                return List.of(mapper.writeValueAsString(v));
            } catch (Exception e) {
                return List.of(String.valueOf(v));
            }
        } catch (Exception e) {
            // Dự phòng best-effort
            return List.of(String.valueOf(v));
        }
    }

    @GetMapping("/list-old")
    public Map<String, Object> listPagedOld(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Long companyId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo,
            @RequestParam(required = false) Integer declarationType
    ) {
        permission("register-invoice-list");
        UserEntity user = currentUser();
        Long actorCompanyId = user != null ? user.getCompanyId() : null;
        companyId = actorCompanyId;

        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RegisterInvoiceEntity> p;

        // Nếu companyId vẫn null (không có phạm vi), trả về phân trang rỗng
        if (companyId == null) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("data", List.of());
            empty.put("total", 0);
            empty.put("per_page", size);
            empty.put("current_page", page);
            empty.put("last_page", 1);
            empty.put("from", 0);
            empty.put("to", 0);
            empty.put("prev_page_url", null);
            empty.put("next_page_url", null);
            return empty;
        }

        if (status != null) {
            p = service.pageByCompanyAndStatus(companyId, status, pageable);
        } else {
            p = service.pageByCompany(companyId, pageable);
        }

        if (keyword != null && !keyword.isBlank()) {
            Set<Long> ids = p.getContent().stream().map(RegisterInvoiceEntity::getCompanyId).collect(Collectors.toSet());
            Map<Long, CompanyEntity> map = new HashMap<>();
            if (!ids.isEmpty()) {
                for (CompanyEntity c : companyRepository.findAllById(ids)) {
                    map.put(c.getId(), c);
                }
            }
            String kw = keyword.toLowerCase();
            List<RegisterInvoiceEntity> filtered = p.getContent().stream()
                    .filter(e -> {
                        CompanyEntity c = map.get(e.getCompanyId());
                        String name = c != null && c.getName() != null ? c.getName().toLowerCase() : "";
                        String tax = c != null && c.getTaxcode() != null ? c.getTaxcode().toLowerCase() : "";
                        return name.contains(kw) || tax.contains(kw);
                    })
                    .toList();
            p = new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
        }

        if (declarationType != null) {
            List<RegisterInvoiceEntity> filteredByDecl = p.getContent().stream()
                    .filter(e -> declarationType.equals(e.getDeclarationType()))
                    .toList();
            p = new org.springframework.data.domain.PageImpl<>(filteredByDecl, pageable, filteredByDecl.size());
        }

        try {
            java.time.LocalDate from = (dateFrom != null && !dateFrom.isBlank()) ? java.time.LocalDate.parse(dateFrom) : null;
            java.time.LocalDate to = (dateTo != null && !dateTo.isBlank()) ? java.time.LocalDate.parse(dateTo) : null;
            if (from != null || to != null) {
                List<RegisterInvoiceEntity> filtered = p.getContent().stream()
                        .filter(e -> {
                            java.time.LocalDate d = e.getDeclarationDate();
                            if (d == null) return false;
                            if (from != null && to == null) {
                                return d.equals(from);
                            }
                            if (from == null && to != null) {
                                return d.equals(to);
                            }
                            boolean geFrom = !d.isBefore(from);
                            boolean leTo = !d.isAfter(to);
                            return geFrom && leTo;
                        })
                        .toList();
                p = new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
            }
        } catch (Exception ignored) {}

        return toPaginationResponse(p);
    }

    @GetMapping(value = "/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> getUnsignedXml(@PathVariable Long id) {
        Optional<RegisterInvoiceEntity> e = service.findById(id);
        if (e.isEmpty()) return ResponseEntity.notFound().build();
        UserEntity user = currentUser();
        if (!canAccessRegisterInvoice(user, e.get())) {
            return ResponseEntity.status(403).build();
        }
        String xml = service.buildUnsignedXml(e.get());
        return ResponseEntity.ok(xml);
    }

    @GetMapping(value = "/{id}/download-xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> downloadXml(@PathVariable Long id) {
        Optional<RegisterInvoiceEntity> e = service.findById(id);
        if (e.isEmpty()) return ResponseEntity.notFound().build();
        UserEntity user = currentUser();
        if (!canAccessRegisterInvoice(user, e.get())) {
            return ResponseEntity.status(403).build();
        }
        Optional<String> xmlOpt = service.getXmlForDownload(id);
        return xmlOpt.map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping(value = "/{id}/view", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> viewHtml(@PathVariable Long id) {
        Optional<RegisterInvoiceEntity> declaration = service.findById(id);
        if (declaration.isEmpty()) return ResponseEntity.notFound().build();
        UserEntity user = currentUser();
        if (!canAccessRegisterInvoice(user, declaration.get())) return ResponseEntity.status(403).build();
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML)
                .header("Cache-Control", "no-store")
                .body(documentService.html(declaration.get().getCompanyId(), id));
    }

    @GetMapping(value = "/{id}/download-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        return declarationPdf(id, true);
    }

    private ResponseEntity<byte[]> declarationPdf(Long id, boolean attachment) {
        Optional<RegisterInvoiceEntity> declaration = service.findById(id);
        if (declaration.isEmpty()) return ResponseEntity.notFound().build();
        UserEntity user = currentUser();
        if (!canAccessRegisterInvoice(user, declaration.get())) return ResponseEntity.status(403).build();
        byte[] bytes = documentService.pdf(declaration.get().getCompanyId(), id);
        String disposition = (attachment ? "attachment" : "inline") + "; filename=\"to-khai-" + id + ".pdf\"";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", disposition)
                .header("Cache-Control", "no-store")
                .body(bytes);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        permission("register-invoice-save");
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.status(403).build();
        }
        Optional<RegisterInvoiceEntity> opt = service.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoiceEntity e = opt.get();
        Integer role = user.getRole();
        boolean isRoot = role != null && role == 0;
        if (!isRoot && !user.getCompanyId().equals(e.getCompanyId())) {
            return ResponseEntity.status(403).build();
        }
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/sign-token/prepare")
    public ResponseEntity<Map<String, Object>> prepareUsbTokenSign(@PathVariable Long id) {
        permission("register-invoice-send");
        UserEntity user = currentUser();
        if (user == null) return ResponseEntity.status(403).build();
        Optional<RegisterInvoiceEntity> opt = service.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoiceEntity entity = opt.get();
        if (!canAccessRegisterInvoice(user, entity)) return ResponseEntity.status(403).build();
        if (entity.getStatus() != null && entity.getStatus() != 0) {
            return ResponseEntity.badRequest().body(Map.<String, Object>of("message", "Chỉ được ký tờ khai mới khởi tạo"));
        }

        HashInvoiceEntity hash = new HashInvoiceEntity();
        hash.setCompanyId(entity.getCompanyId());
        hash.setUserId(user.getId());
        hash.setNameUser(user.getUsername());
        hash.setHash(createHash(entity.getCompanyId()));
        hash.setIds(List.of(entity.getId()));
        String documentId = entity.getIdAttr();
        if (documentId == null || documentId.isBlank()) {
            documentId = UUID.randomUUID().toString().replace("-", "").toUpperCase();
            RegisterInvoiceEntity patch = cloneEntityPreserveAll(entity);
            patch.setIdAttr(documentId);
            service.update(id, patch);
        }
        hash.setIdAttr(documentId);
        hash.setSignBy("NNT");
        hash.setType("DKSD");
        hash.setExpiresAt(java.time.LocalDateTime.now().plusMinutes(10));
        hashInvoiceRepository.save(hash);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("hash", hash.getHash());
        resp.put("signBy", "NNT");
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/{id}/sign-token/status")
    public ResponseEntity<Map<String, Object>> usbTokenSignStatus(@PathVariable Long id,
                                                                  @RequestParam("hash") String hash) {
        permission("register-invoice-send");
        UserEntity user = currentUser();
        if (user == null) return ResponseEntity.status(403).build();
        Optional<RegisterInvoiceEntity> opt = service.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        RegisterInvoiceEntity entity = opt.get();
        if (!canAccessRegisterInvoice(user, entity)) return ResponseEntity.status(403).build();

        boolean signed = entity.getStatus() != null && entity.getStatus() > 0
                && entity.getSignedXml() != null && entity.getSignedXml().contains("<Signature");
        boolean pending = hash != null && !hash.isBlank()
                && hashInvoiceRepository.findByHashAndCompanyId(hash, entity.getCompanyId()).isPresent();
        String state = signed ? "signed" : (pending ? "pending" : "failed");
        return ResponseEntity.ok(Map.of("state", state, "signed", signed));
    }

    private String createHash(Long companyId) {
        String raw = "PA@Hash:com" + companyId + "," + System.nanoTime() + "," + java.util.UUID.randomUUID();
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            byte[] bytes = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return java.util.UUID.randomUUID().toString().replace("-", "");
        }
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<HistoryDto>> getHistory(@PathVariable Long id) {
        UserEntity user = currentUser();
        if (user == null || user.getCompanyId() == null) {
            return ResponseEntity.status(403).build();
        }
        if (historyService == null) return ResponseEntity.ok(List.of());
        Optional<RegisterInvoiceEntity> entityOpt = service.findById(id);
        if (entityOpt.isEmpty()) return ResponseEntity.notFound().build();
        if (!canAccessRegisterInvoice(user, entityOpt.get())) {
            return ResponseEntity.status(403).build();
        }
        List<HistoryDto> rows = historyService.listByRegisterInvoice(user.getCompanyId(), id);
        return ResponseEntity.ok(rows);
    }

    private boolean canAccessRegisterInvoice(UserEntity user, RegisterInvoiceEntity entity) {
        if (user == null || entity == null) return false;
        Integer role = user.getRole();
        if (role != null && role == 0) return true;
        return user.getCompanyId() != null && user.getCompanyId().equals(entity.getCompanyId());
    }
}
