package vn.hoadon.controllers;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.FormInvoiceEntity;
import vn.hoadon.entity.InvoiceEntity;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.FormInvoiceRepository;
import vn.hoadon.repositories.InvoiceRepository;
import vn.hoadon.services.PublicCaptchaService;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/v1/public/invoices")
public class PublicInvoiceLookupController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final InvoiceRepository invoiceRepository;
    private final CompanyRepository companyRepository;
    private final FormInvoiceRepository formInvoiceRepository;
    private final PublicCaptchaService captchaService;

    public PublicInvoiceLookupController(InvoiceRepository invoiceRepository,
                                         CompanyRepository companyRepository,
                                         FormInvoiceRepository formInvoiceRepository,
                                         PublicCaptchaService captchaService) {
        this.invoiceRepository = invoiceRepository;
        this.companyRepository = companyRepository;
        this.formInvoiceRepository = formInvoiceRepository;
        this.captchaService = captchaService;
    }

    @GetMapping("/captcha")
    public Map<String, Object> captcha() {
        PublicCaptchaService.Challenge challenge = captchaService.create();
        return Map.of(
                "token", challenge.token(),
                "image", challenge.image(),
                "expiresInSeconds", challenge.expiresInSeconds()
        );
    }

    @PostMapping("/lookup")
    public ResponseEntity<?> lookup(@RequestBody(required = false) LookupRequest request) {
        String lookupCode = trim(request != null ? request.code() : null);
        String sellerTaxcode = trim(request != null ? request.taxcode() : null);
        if (lookupCode == null || sellerTaxcode == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng nhập mã tra cứu và mã số thuế"));
        }
        String captchaToken = trim(request.captchaToken());
        String captchaAnswer = trim(request.captchaAnswer());
        if (captchaToken == null || captchaAnswer == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Vui lòng nhập mã xác nhận"));
        }
        if (!captchaService.verify(captchaToken, captchaAnswer)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mã xác nhận không đúng hoặc đã hết hạn"));
        }

        InvoiceEntity invoice = invoiceRepository.findByLookupCode(lookupCode).orElse(null);
        if (invoice == null) {
            return ResponseEntity.status(404).body(Map.of("message", "Không tìm thấy hóa đơn"));
        }

        Long invoiceCompanyId = invoice.getCompanyId() != null ? invoice.getCompanyId().longValue() : null;
        CompanyEntity company = invoiceCompanyId == null ? null : companyRepository.findById(invoiceCompanyId).orElse(null);
        if (company == null || !normalizeTaxcode(company.getTaxcode()).equals(normalizeTaxcode(sellerTaxcode))) {
            return ResponseEntity.status(404).body(Map.of("message", "Không tìm thấy hóa đơn phù hợp với mã số thuế"));
        }

        FormInvoiceEntity form = invoice.getFormId() != null
                ? formInvoiceRepository.findById(invoice.getFormId().longValue()).orElse(null)
                : null;

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("lookupCode", invoice.getLookupCode());
        data.put("invoiceNo", invoice.getNo());
        data.put("invoiceCode", invoice.getCode());
        data.put("codeCqt", invoice.getCodeCqt());
        data.put("dateExport", invoice.getDateExport());
        data.put("amount", invoice.getAmount());
        data.put("currency", invoice.getCurrency());
        data.put("status", invoice.getStatus());
        data.put("statusText", statusText(invoice.getStatus()));
        data.put("companyName", company.getName());
        data.put("companyTaxcode", company.getTaxcode());
        data.put("companyAddress", company.getAddress());
        data.put("customerName", readCustomerName(invoice.getCustomer()));
        data.put("formCode", form != null ? form.getFormCode() : null);
        data.put("serial", form != null ? form.getSerial() : null);
        data.put("viewUrl", publicInvoiceUrl(lookupCode, company.getTaxcode(), "/view"));
        data.put("pdfUrl", publicInvoiceUrl(lookupCode, company.getTaxcode(), "/download-pdf"));
        data.put("xmlUrl", publicInvoiceUrl(lookupCode, company.getTaxcode(), "/download-xml"));
        return ResponseEntity.ok(data);
    }

    private String publicInvoiceUrl(String lookupCode, String sellerTaxcode, String suffix) {
        return "/v1/invoices/" + encodePath(lookupCode) + suffix + "?taxcode=" + encodeQuery(sellerTaxcode);
    }

    private String encodePath(String value) {
        return encodeQuery(value).replace("+", "%20");
    }

    private String encodeQuery(String value) {
        if (value == null) return "";
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String trim(String value) {
        if (value == null) return null;
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private String normalizeTaxcode(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", "").toUpperCase();
    }

    private String readCustomerName(String customerJson) {
        if (customerJson == null || customerJson.isBlank()) return null;
        try {
            Map<String, Object> map = JSON.readValue(customerJson, new TypeReference<>() {});
            Object value = firstValue(map, "name", "buyer_name", "customer_name", "cus_name");
            return value != null ? String.valueOf(value) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return value;
            }
        }
        return null;
    }

    private String statusText(Short status) {
        if (status == null) return "Không xác định";
        return switch (status) {
            case 0 -> "Mới khởi tạo";
            case 1 -> "Đã ký";
            case 2 -> "Đã gửi thuế";
            case 3 -> "Đã phát hành";
            case 4 -> "Bị thay thế";
            case 5 -> "Bị điều chỉnh";
            case 6 -> "Đã hủy";
            case 7 -> "Không đủ điều kiện cấp mã";
            default -> "Không xác định";
        };
    }

    public record LookupRequest(String code, String taxcode, String captchaToken, String captchaAnswer) {}
}
