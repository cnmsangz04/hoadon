package vn.hoadon.services.patvan;

import vn.hoadon.invoice.template.service.InvoiceTemplateBindingService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.ErrorMessageEntity;
import vn.hoadon.entity.HistoryEntity;
import vn.hoadon.entity.InvoiceEntity;
import vn.hoadon.entity.RegisterInvoiceEntity;
import vn.hoadon.entity.SignatureAuthoritiesTaxEntity;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.ErrorMessageRepository;
import vn.hoadon.repositories.FormInvoiceRepository;
import vn.hoadon.repositories.HistoryRepository;
import vn.hoadon.repositories.InvoiceRepository;
import vn.hoadon.repositories.RegisterInvoiceRepository;
import vn.hoadon.repositories.SignatureAuthoritiesTaxRepository;
import vn.hoadon.services.CompanyService;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.StringReader;
import java.io.StringWriter;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Xử lý thông điệp CQT do PATVAN chuyển tiếp về hệ thống hóa đơn. */
@Service
public class PatvanCallbackService {
    private static final Logger log = LoggerFactory.getLogger(PatvanCallbackService.class);

    private static final String TYPE_PATH = "string((//*[local-name()='TTChung']/*[local-name()='MLTDiep'])[1])";
    private static final String REFERENCE_PATH = "string((//*[local-name()='TTChung']/*[local-name()='MTDTChieu'])[1])";
    private static final String NOTICE_PATH = "(//*[local-name()='DLTBao'])[1]";
    private static final String AUTO_ACCEPT_TAX_CODE = "0302431595";
    private static final long AUTO_ACCEPT_DELAY_SECONDS = 3L;
    private final InvoiceRepository invoiceRepository;
    private final RegisterInvoiceRepository registerInvoiceRepository;
    private final ErrorMessageRepository errorMessageRepository;
    private final CompanyRepository companyRepository;
    private final FormInvoiceRepository formInvoiceRepository;
    private final HistoryRepository historyRepository;
    private final SignatureAuthoritiesTaxRepository signatureAuthoritiesTaxRepository;
    private final CompanyService companyService;
    private final TaskScheduler taskScheduler;
    private final TransactionTemplate transactionTemplate;
    public PatvanCallbackService(InvoiceRepository invoiceRepository,
                                 RegisterInvoiceRepository registerInvoiceRepository,
                                 ErrorMessageRepository errorMessageRepository,
                                 CompanyRepository companyRepository,
                                 FormInvoiceRepository formInvoiceRepository,
                                 HistoryRepository historyRepository,
                                 SignatureAuthoritiesTaxRepository signatureAuthoritiesTaxRepository,
                                 CompanyService companyService,
                                 TaskScheduler taskScheduler,
                                 PlatformTransactionManager transactionManager) {
        this.invoiceRepository = invoiceRepository;
        this.registerInvoiceRepository = registerInvoiceRepository;
        this.errorMessageRepository = errorMessageRepository;
        this.companyRepository = companyRepository;
        this.formInvoiceRepository = formInvoiceRepository;
        this.historyRepository = historyRepository;
        this.signatureAuthoritiesTaxRepository = signatureAuthoritiesTaxRepository;
        this.companyService = companyService;
        this.taskScheduler = taskScheduler;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public Result process(String providerTaxCode, String taxpayerTaxCode, String xml) {
        requireText(providerTaxCode, "Thiếu mst của đơn vị truyền nhận");
        requireText(xml, "Thiếu XML callback");

        Document document = parse(xml);
        int messageType = parseMessageType(text(document, TYPE_PATH));
        String reference = text(document, REFERENCE_PATH);
        requireText(reference, "Thông điệp callback thiếu MTDTChieu");

        CompanyEntity company = resolveCompany(reference, taxpayerTaxCode, messageType);
        long companyId = company.getId();

        log.info("PATVAN_CALLBACK_MESSAGE_PARSED type={} reference={} companyId={}",
                messageType, reference, companyId);

        switch (messageType) {
            case 102 -> processRegisterReceiveAndAutoAccept(document, xml, reference, company);
            case 110 -> processRegisterReceive(document, xml, reference, companyId, messageType);
            case 103, 111 -> processRegisterAccept(document, xml, reference, companyId, messageType);
            case 202 -> processInvoiceAccepted(document, xml, reference, companyId, messageType);
            case 204, 213 -> processNotice(document, xml, reference, companyId, messageType);
            case 301 -> processErrorMessage301(document, xml, reference, companyId, messageType);
            case -1 -> processGeneralError(document, xml, reference, companyId, messageType);
            default -> log.info("PATVAN callback type {} is acknowledged without application-state mutation, reference={}",
                    messageType, reference);
        }

        return new Result(200, "success", messageType, reference, companyId);
    }

    private void processRegisterReceiveAndAutoAccept(Document document, String xml, String reference,
                                                     CompanyEntity company) {
        long companyId = company.getId();
        RegisterInvoiceEntity register = findRegister(reference, companyId);

        if (isAutoAcceptanceTaxCode(company.getTaxcode())
                && Integer.valueOf(6).equals(register.getStatus())) {
            log.info("PATVAN_CALLBACK_AUTO_ACCEPT_ALREADY_PROCESSED reference={} companyId={}",
                    reference, companyId);
            return;
        }

        boolean received = processRegisterReceive(document, xml, reference, companyId, 102);

        if (!received || !isAutoAcceptanceTaxCode(company.getTaxcode())) return;
        scheduleAutoAcceptance(companyId, reference);
        log.info("PATVAN_CALLBACK_AUTO_ACCEPT_SCHEDULED reference={} companyId={} delaySeconds={}",
                reference, companyId, AUTO_ACCEPT_DELAY_SECONDS);
    }

    private void scheduleAutoAcceptance(long companyId, String reference) {
        Runnable schedule = () -> taskScheduler.schedule(
                () -> runAutoAcceptance(companyId, reference), Instant.now().plusSeconds(AUTO_ACCEPT_DELAY_SECONDS));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    schedule.run();
                }
            });
            return;
        }
        schedule.run();
    }

    private void runAutoAcceptance(long companyId, String reference) {
        try {
            transactionTemplate.executeWithoutResult(transactionStatus -> {
                CompanyEntity company = companyRepository.findById(companyId).orElse(null);
                if (company == null) return;

                RegisterInvoiceEntity register = findRegister(reference, companyId);
                if (Integer.valueOf(6).equals(register.getStatus())) return;

                String acceptedXml = buildAutoAcceptedXml(company, register, reference);
                processRegisterAccept(parse(acceptedXml), acceptedXml, reference, companyId, 103);
                log.info("PATVAN_CALLBACK_AUTO_ACCEPT_PROCESSED reference={} companyId={} registerInvoiceId={}",
                        reference, companyId, register.getId());
            });
        } catch (Exception e) {
            log.error("PATVAN_CALLBACK_AUTO_ACCEPT_FAILED reference={} companyId={} error={}",
                    reference, companyId, e.getMessage(), e);
        }
    }

    private void processInvoiceAccepted(Document document, String xml, String reference,
                                        long companyId, int messageType) {
        InvoiceEntity invoice = findInvoice(reference, companyId);
        String cqtCode = firstText(document,
                "string((//*[local-name()='DLieu']/*[local-name()='HDon']/*[local-name()='MCCQT'])[1])",
                "string((//*[local-name()='DLieu']/*[local-name()='HDon']//*[local-name()='MCCQT'])[1])");
        String title = firstText(document,
                "string((//*[local-name()='DLTBao']/*[local-name()='Ten'])[1])",
                "string((//*[local-name()='TTChung']/*[local-name()='TDiep'])[1])");
        if (title.isBlank()) title = "Cơ quan thuế đã xử lý hóa đơn";

        invoice.setStatus((short) 3);
        if (!cqtCode.isBlank()) invoice.setCodeCqt(cqtCode);
        invoice.setUpdatedAt(LocalDateTime.now());
        invoiceRepository.save(invoice);

        Node returnedInvoice = node(document, "(//*[local-name()='DLieu']/*[local-name()='HDon'])[1]");
        if (returnedInvoice != null) saveAuthorityTaxXml(invoice, serialize(returnedInvoice));

        upsertHistory(companyId, invoice.getUserId().longValue(), "invoices", invoice.getId(),
                messageType, title, cqtCode, xml);
    }

    private void processNotice(Document document, String xml, String reference,
                               long companyId, int messageType) {
        String noticeType = text(document, "string((" + NOTICE_PATH + "/*[local-name()='LTBao'])[1])");
        String title = text(document, "string((" + NOTICE_PATH + "/*[local-name()='Ten'])[1])");
        if (title.isBlank()) title = "Thông báo kết quả xử lý của cơ quan thuế";

        Optional<ErrorMessageEntity> errorMessage = errorMessageRepository
                .findFirstByMessageCodeAndCompanyIdOrderByIdDesc(reference, companyId);
        if (errorMessage.isPresent()) {
            processErrorNotice(document, xml, errorMessage.get(), messageType, noticeType, title);
            return;
        }

        InvoiceEntity invoice = findInvoice(reference, companyId);
        boolean accepted = "2".equals(noticeType);
        boolean hasCode = formInvoiceRepository.findById(invoice.getFormId().longValue())
                .map(form -> InvoiceTemplateBindingService.frozenForm(invoice, form).getHaveCode()).orElse(0) == 1;
        String rejection = firstNonBlank(invoiceRejectionDescription(document), firstText(document,
                "string((" + NOTICE_PATH + "/*[local-name()='LHDKMa'])[1])",
                "string((" + NOTICE_PATH + "/*[local-name()='LHDMTTien']/*[local-name()='DSLDo'])[1])",
                "string((" + NOTICE_PATH + "/*[local-name()='LCTu']/*[local-name()='DSCTu']/*[local-name()='CTu'])[1])",
                "string((" + NOTICE_PATH + "/*[local-name()='KHLKhac'])[1])"),
                "Cơ quan thuế từ chối hóa đơn");
        String description = accepted
                ? text(document, "string((" + NOTICE_PATH + "/*[local-name()='CCu'])[1])")
                : rejection;

        // 204 + LCMa là từ chối cấp mã, kể cả khi LTBao không được gửi kèm.
        boolean hasCodeError = node(document, "(" + NOTICE_PATH + "/*[local-name()='LCMa'])[1]") != null;
        short status = (short) (accepted && !hasCodeError ? 3 : 7);
        invoice.setStatus(status);
        if (status == 7 || !hasCode) invoice.setCodeCqt(null);
        invoice.setUpdatedAt(LocalDateTime.now());
        invoiceRepository.save(invoice);

        if (description.isBlank()) {
            description = status == 3 ? "Cơ quan thuế đã chấp nhận hóa đơn" : "Cơ quan thuế từ chối hóa đơn";
        }
        upsertHistory(companyId, invoice.getUserId().longValue(), "invoices", invoice.getId(),
                messageType, title, description, xml);
    }

    private void processErrorNotice(Document document, String xml, ErrorMessageEntity entity,
                                    int messageType, String noticeType, String title) {
        boolean accepted = "2".equals(noticeType);
        entity.setStatus(accepted ? 3 : 4);
        String responseNumber = text(document, "string((" + NOTICE_PATH + "/*[local-name()='So'])[1])");
        if (!responseNumber.isBlank()) entity.setTaxResponseNumber(responseNumber);
        entity.setUpdatedAt(LocalDateTime.now());
        errorMessageRepository.save(entity);

        String description = accepted
                ? text(document, "string((" + NOTICE_PATH + "/*[local-name()='CCu'])[1])")
                : firstText(document,
                    "string((" + NOTICE_PATH + "/*[local-name()='KHLKhac'])[1])",
                    "string((" + NOTICE_PATH + "/*[local-name()='LCTu']/*[local-name()='DSCTu']/*[local-name()='CTu'])[1])");
        upsertHistory(entity.getCompanyId(), entity.getUserId(), "error_messages", entity.getId(),
                messageType, title, description, xml);
    }

    private boolean processRegisterReceive(Document document, String xml, String reference,
                                           long companyId, int messageType) {
        RegisterInvoiceEntity register = findRegister(reference, companyId);
        String result = text(document, "string((//*[local-name()='DLTBao']/*[local-name()='THop'])[1])");
        boolean accepted = "1".equals(result) || "3".equals(result);
        register.setStatus(accepted ? 4 : 3);
        register.setResponseReceiveFile(text(document,
                "string((//*[local-name()='DLTBao']/*[local-name()='MSo'])[1])"));
        register.setUpdatedAt(LocalDateTime.now());
        registerInvoiceRepository.save(register);

        String title = text(document, "string((//*[local-name()='DLTBao']/*[local-name()='Ten'])[1])");
        String description = accepted
                ? "Cơ quan thuế đã tiếp nhận tờ khai"
                : firstNonBlank(registerErrorDescription(document), firstText(document,
                    "string((//*[local-name()='DLTBao']/*[local-name()='KHLKhac'])[1])",
                    "string((//*[local-name()='DLTBao']/*[local-name()='LCTu']//*[local-name()='CTu'])[1])",
                    "string((//*[local-name()='DLTBao']/*[local-name()='MTLoi'])[1])"),
                    "Cơ quan thuế chưa tiếp nhận tờ khai");
        upsertHistory(companyId, register.getUserId(), "register_invoices", register.getId(), messageType,
                title.isBlank() ? "Thông báo tiếp nhận tờ khai" : title,
                description, xml);
        return accepted;
    }

    private void processRegisterAccept(Document document, String xml, String reference,
                                       long companyId, int messageType) {
        RegisterInvoiceEntity register = findRegister(reference, companyId);
        boolean accepted = "1".equals(text(document,
                "string((//*[local-name()='DLTBao']/*[local-name()='TTXNCQT'])[1])"));
        register.setStatus(accepted ? 6 : 5);
        register.setResponseAcceptFile(firstText(document,
                "string((//*[local-name()='DLTBao']/*[local-name()='STBao']/*[local-name()='So'])[1])",
                "string((//*[local-name()='DLTBao']/*[local-name()='MSo'])[1])"));
        if (accepted && register.getEffectiveDate() == null) register.setEffectiveDate(LocalDateTime.now());
        register.setUpdatedAt(LocalDateTime.now());
        registerInvoiceRepository.save(register);

        if (accepted && messageType == 103) {
            companyService.activateAfterTaxAcceptance(companyId, register.getId());
        }

        String title = text(document, "string((//*[local-name()='DLTBao']/*[local-name()='Ten'])[1])");
        String description = accepted
                ? "Cơ quan thuế đã chấp nhận tờ khai"
                : firstNonBlank(registerErrorDescription(document), firstText(document,
                    "string((//*[local-name()='DLTBao']/*[local-name()='KHLKhac'])[1])",
                    "string((//*[local-name()='DLTBao']/*[local-name()='LCTu']//*[local-name()='CTu'])[1])",
                    "string((//*[local-name()='DLTBao']/*[local-name()='MTLoi'])[1])"),
                    "Cơ quan thuế không chấp nhận tờ khai");
        upsertHistory(companyId, register.getUserId(), "register_invoices", register.getId(), messageType,
                title.isBlank() ? "Thông báo kết quả tờ khai" : title, description, xml);
    }

    private static boolean isAutoAcceptanceTaxCode(String taxcode) {
        if (!hasText(taxcode)) return false;
        String normalized = taxcode.trim().replaceAll("\\s+", "").toUpperCase();
        return normalized.matches(AUTO_ACCEPT_TAX_CODE + "(?:-.+)?");
    }

    private static String buildAutoAcceptedXml(CompanyEntity company, RegisterInvoiceEntity register,
                                               String reference) {
        LocalDateTime now = LocalDateTime.now();
        String noticeNumber = "AUTO103-" + register.getId();
        String taxpayerTaxCode = escapeXml(company.getTaxcode());
        String companyName = escapeXml(firstNonBlank(company.getName(), company.getContactName(), ""));
        String escapedReference = escapeXml(reference);
        String responseDate = now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<TBao><TTChung>"
                + "<MLTDiep>103</MLTDiep>"
                + "<MTDTChieu>" + escapedReference + "</MTDTChieu>"
                + "<MST>" + taxpayerTaxCode + "</MST>"
                + "<TNNT>" + companyName + "</TNNT>"
                + "<NLap>" + responseDate + "</NLap>"
                + "</TTChung><DLTBao>"
                + "<Ten>Cơ quan thuế đã chấp nhận tờ khai</Ten>"
                + "<TTXNCQT>1</TTXNCQT>"
                + "<STBao><So>" + noticeNumber + "</So></STBao>"
                + "<MSo>" + noticeNumber + "</MSo>"
                + "<DNgay>" + responseDate + "</DNgay>"
                + "</DLTBao></TBao>";
    }

    private static String escapeXml(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static String registerErrorDescription(Document document) {
        try {
            NodeList errors = (NodeList) XPathFactory.newInstance().newXPath().evaluate(
                    "//*[local-name()='DLTBao']/*[local-name()='DSLDKCNhan']/*[local-name()='LDo']",
                    document, XPathConstants.NODESET);
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < errors.getLength(); i++) {
                Node error = errors.item(i);
                String code = text(error, "string(./*[local-name()='MLoi'][1])");
                String message = text(error, "string(./*[local-name()='MTa'][1])");
                if (message.isBlank()) message = error.getTextContent().trim();
                if (message.isBlank()) continue;
                if (result.length() > 0) result.append("; ");
                if (!code.isBlank()) result.append("Mã lỗi ").append(code).append(": ");
                result.append(message);
            }
            return result.toString();
        } catch (Exception e) {
            throw new CallbackException("Không đọc được lỗi tờ khai từ XML callback: " + e.getMessage());
        }
    }

    private static String invoiceRejectionDescription(Document document) {
        try {
            NodeList errors = (NodeList) XPathFactory.newInstance().newXPath().evaluate(
                    "(" + NOTICE_PATH + "/*[local-name()='LCMa']/*[local-name()='DSLDo']/*[local-name()='LDo'])",
                    document, XPathConstants.NODESET);
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < errors.getLength(); i++) {
                Node error = errors.item(i);
                String code = text(error, "string(./*[local-name()='MLoi'][1])");
                String message = firstNonBlank(
                        text(error, "string(./*[local-name()='MTLoi'][1])"),
                        text(error, "string(./*[local-name()='MTa'][1])"),
                        error.getTextContent().trim());
                String handling = text(error, "string(./*[local-name()='HDXLy'][1])");
                if (message.isBlank()) continue;
                if (result.length() > 0) result.append("; ");
                if (!code.isBlank()) result.append("Mã lỗi ").append(code).append(": ");
                result.append(message);
                if (!handling.isBlank()) result.append(". Hướng xử lý: ").append(handling);
            }
            return result.length() > 0 ? result.toString()
                    : text(document, "string((" + NOTICE_PATH + "/*[local-name()='LCMa']/*[local-name()='DSLDo'])[1])");
        } catch (Exception e) {
            throw new CallbackException("Không đọc được lỗi hóa đơn từ XML callback: " + e.getMessage());
        }
    }

    private static String text(Node node, String expression) {
        try {
            String value = (String) XPathFactory.newInstance().newXPath()
                    .evaluate(expression, node, XPathConstants.STRING);
            return value == null ? "" : value.trim();
        } catch (Exception e) {
            throw new CallbackException("Không đọc được XML callback: " + e.getMessage());
        }
    }

    private void processErrorMessage301(Document document, String xml, String reference,
                                        long companyId, int messageType) {
        ErrorMessageEntity entity = errorMessageRepository
                .findFirstByMessageCodeAndCompanyIdOrderByIdDesc(reference, companyId)
                .orElseThrow(() -> new CallbackException("Không tìm thấy thông báo sai sót theo MTDTChieu " + reference));
        entity.setStatus(5);
        String responseNumber = text(document,
                "string((//*[local-name()='TBao']/*[local-name()='STBao']/*[local-name()='So'])[1])");
        if (!responseNumber.isBlank()) entity.setTaxResponseNumber(responseNumber);
        entity.setUpdatedAt(LocalDateTime.now());
        errorMessageRepository.save(entity);

        String title = text(document, "string((//*[local-name()='DLTBao']/*[local-name()='Ten'])[1])");
        upsertHistory(companyId, entity.getUserId(), "error_messages", entity.getId(), messageType,
                title.isBlank() ? "Cơ quan thuế đã nhận thông báo sai sót" : title,
                responseNumber, xml);
    }

    private void processGeneralError(Document document, String xml, String reference,
                                     long companyId, int messageType) {
        String description = firstText(document,
                "string((//*[local-name()='DLTBao']/*[local-name()='MTLoi'])[1])",
                "string((//*[local-name()='DLTBao']/*[local-name()='MTLoiChitiet'])[1])",
                "string((//*[local-name()='DLTBao'])[1])");
        Optional<InvoiceEntity> invoice = invoiceRepository
                .findFirstByCodeAndCompanyIdOrderByIdDesc(reference, Math.toIntExact(companyId));
        if (invoice.isPresent()) {
            InvoiceEntity entity = invoice.get();
            entity.setStatus((short) 7);
            entity.setUpdatedAt(LocalDateTime.now());
            invoiceRepository.save(entity);
            upsertHistory(companyId, entity.getUserId().longValue(), "invoices", entity.getId(), messageType,
                    "Cơ quan thuế trả về lỗi xử lý", description, xml);
            return;
        }
        throw new CallbackException("Không tìm thấy dữ liệu theo MTDTChieu " + reference);
    }

    private CompanyEntity resolveCompany(String reference, String taxpayerTaxCode, int messageType) {
        Set<Long> matchedCompanyIds = new LinkedHashSet<>();
        invoiceRepository.findByCode(reference).stream()
                .map(InvoiceEntity::getCompanyId).filter(id -> id != null)
                .map(Integer::longValue).forEach(matchedCompanyIds::add);
        registerInvoiceRepository.findByCode(reference).stream()
                .map(RegisterInvoiceEntity::getCompanyId).filter(id -> id != null).forEach(matchedCompanyIds::add);
        registerInvoiceRepository.findByDeclarationCode(reference).stream()
                .map(RegisterInvoiceEntity::getCompanyId).filter(id -> id != null).forEach(matchedCompanyIds::add);
        errorMessageRepository.findByMessageCode(reference).stream()
                .map(ErrorMessageEntity::getCompanyId).filter(id -> id != null).forEach(matchedCompanyIds::add);

        CompanyEntity byTaxCode = hasText(taxpayerTaxCode)
                ? companyRepository.findByTaxcodeOrderByIdDesc(taxpayerTaxCode.trim()).stream()
                    .filter(company -> matchedCompanyIds.isEmpty() || matchedCompanyIds.contains(company.getId()))
                    .findFirst().orElse(null)
                : null;
        if (byTaxCode != null) {
            return requireCompanyForCallback(byTaxCode, reference, messageType);
        }
        if (matchedCompanyIds.size() == 1) {
            CompanyEntity company = companyRepository.findById(matchedCompanyIds.iterator().next())
                    .orElseThrow(() -> new CallbackException("Không tìm thấy công ty nhận callback"));
            return requireCompanyForCallback(company, reference, messageType);
        }
        if (matchedCompanyIds.isEmpty()) {
            throw new CallbackException("Không tìm thấy dữ liệu theo MTDTChieu " + reference);
        }
        throw new CallbackException("MTDTChieu trùng giữa nhiều công ty; cần mstNnt hợp lệ");
    }

    private CompanyEntity requireActiveCompany(CompanyEntity company) {
        if (!Integer.valueOf(1).equals(company.getStatus())) {
            throw new CallbackException("Công ty nhận callback không hoạt động");
        }
        return company;
    }

    private CompanyEntity requireCompanyForCallback(CompanyEntity company, String reference, int messageType) {
        if (Integer.valueOf(1).equals(company.getStatus())) return company;
        if (Integer.valueOf(2).equals(company.getStatus()) && (messageType == 102 || messageType == 103)) {
            return company;
        }
        return requireActiveCompany(company);
    }

    private InvoiceEntity findInvoice(String reference, long companyId) {
        return invoiceRepository.findFirstByCodeAndCompanyIdOrderByIdDesc(reference, Math.toIntExact(companyId))
                .orElseThrow(() -> new CallbackException("Không tìm thấy hóa đơn theo MTDTChieu " + reference));
    }

    private RegisterInvoiceEntity findRegister(String reference, long companyId) {
        return registerInvoiceRepository.findFirstByCodeAndCompanyIdOrderByIdDesc(reference, companyId)
                .or(() -> registerInvoiceRepository.findFirstByDeclarationCodeAndCompanyIdOrderByIdDesc(reference, companyId))
                .orElseThrow(() -> new CallbackException("Không tìm thấy tờ khai theo MTDTChieu " + reference));
    }

    private void saveAuthorityTaxXml(InvoiceEntity invoice, String returnedInvoiceXml) {
        SignatureAuthoritiesTaxEntity signature = signatureAuthoritiesTaxRepository
                .findTopByInvoiceIdAndCompanyIdOrderByIdDesc(invoice.getId().intValue(), invoice.getCompanyId())
                .orElseGet(SignatureAuthoritiesTaxEntity::new);
        LocalDateTime now = LocalDateTime.now();
        signature.setCompanyId(invoice.getCompanyId());
        signature.setInvoiceId(invoice.getId().intValue());
        signature.setXml(returnedInvoiceXml);
        if (signature.getCreatedAt() == null) signature.setCreatedAt(now);
        signature.setUpdatedAt(now);
        signatureAuthoritiesTaxRepository.save(signature);
    }

    private void upsertHistory(long companyId, long userId, String tableName, long tableId,
                               int type, String title, String description, String xml) {
        HistoryEntity history = new HistoryEntity();
        history.setCompanyId(companyId);
        history.setUserId(userId);
        history.setTableName(tableName);
        history.setTableId(tableId);
        history.setType(type);
        history.setTitle(title);
        history.setDescription(description);
        history.setShowNotify(1);
        history.setStatus(1);
        history.setXmlData(xml);
        HistoryEntity saved = historyRepository.save(history);
        if (saved == null) {
            saved = history;
        }
        historyRepository.flush();
        log.info("PATVAN_CALLBACK_HISTORY_SAVED type={} referenceTable={} companyId={} tableId={} historyId={}",
                type, tableName, companyId, tableId, saved.getId());
    }

    private static Document parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
            setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception e) {
            throw new CallbackException("XML callback không đúng định dạng: " + e.getMessage());
        }
    }

    private static void setFeature(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (Exception ignored) {
            // Trình phân tích XML có thể không hỗ trợ toàn bộ các cờ bảo mật.
        }
    }

    private static String text(Document document, String expression) {
        try {
            XPath xpath = XPathFactory.newInstance().newXPath();
            String value = (String) xpath.evaluate(expression, document, XPathConstants.STRING);
            return value == null ? "" : value.trim();
        } catch (Exception e) {
            throw new CallbackException("Không đọc được XML callback: " + e.getMessage());
        }
    }

    private static Node node(Document document, String expression) {
        try {
            return (Node) XPathFactory.newInstance().newXPath()
                    .evaluate(expression, document, XPathConstants.NODE);
        } catch (Exception e) {
            throw new CallbackException("Không đọc được XML callback: " + e.getMessage());
        }
    }

    private static String firstText(Document document, String... expressions) {
        for (String expression : expressions) {
            String value = text(document, expression);
            if (!value.isBlank()) return value;
        }
        return "";
    }

    private static String firstNonBlank(String first, String second, String fallback) {
        if (first != null && !first.isBlank()) return first;
        if (second != null && !second.isBlank()) return second;
        return fallback;
    }

    private static String serialize(Node node) {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            try {
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            } catch (Exception ignored) {
                // Không phải TransformerFactory nào cũng hỗ trợ tất cả thuộc tính.
            }
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(node), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new CallbackException("Không lưu được XML CQT: " + e.getMessage());
        }
    }

    private static int parseMessageType(String value) {
        requireText(value, "Thông điệp callback thiếu MLTDiep");
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new CallbackException("MLTDiep không hợp lệ: " + value);
        }
    }

    private static void requireText(String value, String message) {
        if (!hasText(value)) throw new CallbackException(message);
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    public record Result(int status, String message, int messageType, String messageReference, long companyId) {}

    public static class CallbackException extends RuntimeException {
        public CallbackException(String message) {
            super(message);
        }
    }
}
