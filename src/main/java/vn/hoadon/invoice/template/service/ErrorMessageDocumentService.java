package vn.hoadon.invoice.template.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import vn.hoadon.entity.ErrorMessageEntity;
import vn.hoadon.entity.FormInvoiceEntity;
import vn.hoadon.invoice.template.catalog.InvoiceViewModelMapper;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateEntity;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateRepository;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateVersionEntity;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateVersionRepository;
import vn.hoadon.invoice.template.render.TemplateRenderService;
import vn.hoadon.repositories.ErrorMessageRepository;
import vn.hoadon.repositories.FormInvoiceRepository;
import vn.hoadon.services.impl.ErrorMessageServiceImpl;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class ErrorMessageDocumentService {
    private final ErrorMessageRepository messages;
    private final FormInvoiceRepository forms;
    private final InvoiceTemplateVersionRepository versions;
    private final InvoiceTemplateRepository templates;
    private final TemplateRenderService renderer;
    private final ErrorMessageServiceImpl messageService;

    public ErrorMessageDocumentService(ErrorMessageRepository messages, FormInvoiceRepository forms,
                                       InvoiceTemplateVersionRepository versions, TemplateRenderService renderer,
                                       InvoiceTemplateRepository templates, ErrorMessageServiceImpl messageService) {
        this.messages = messages;
        this.forms = forms;
        this.versions = versions;
        this.templates = templates;
        this.renderer = renderer;
        this.messageService = messageService;
    }

    @Transactional
    public String html(Long companyId, Long id) {
        RenderInput input = resolve(companyId, id);
        return renderer.renderDocumentHtml(input.layout(), input.xml(), input.version().getManifestJson(),
                "SYSTEM", null, input.context());
    }

    @Transactional
    public byte[] pdf(Long companyId, Long id) {
        RenderInput input = resolve(companyId, id);
        return renderer.renderDocumentPdf(input.layout(), input.xml(), input.version().getManifestJson(),
                "SYSTEM", null, input.context());
    }

    private RenderInput resolve(Long companyId, Long id) {
        ErrorMessageEntity message = messages.findByIdAndCompanyId(id, companyId).orElseThrow(TemplateException::missing);
        InvoiceTemplateVersionEntity version = versionFor(message);
        var layout = readLayout(version.getSourceContent());
        String xml = message.getSignedXml() != null && !message.getSignedXml().isBlank()
                ? message.getSignedXml() : messageService.buildUnsignedXml(message);
        return new RenderInput(layout, xml, version, context(message, xml));
    }

    private InvoiceTemplateVersionEntity versionFor(ErrorMessageEntity message) {
        if (message.getTemplateVersionId() != null) {
            InvoiceTemplateVersionEntity version = versions.findById(message.getTemplateVersionId()).orElseThrow(TemplateException::missing);
            return requireNoticeVersion(version);
        }
        FormInvoiceEntity form = forms.findTopBySystemAndDocumentTypeAndStatusOrderByUpdatedAtDesc(
                1, TemplateDocumentType.ERROR_NOTICE, 1)
                .orElseThrow(() -> TemplateException.invalid("ERROR_NOTICE_TEMPLATE_MISSING", "Chưa kích hoạt mẫu thông báo sai sót"));
        if (form.getTemplateVersionId() == null) {
            throw TemplateException.invalid("ERROR_NOTICE_TEMPLATE_MISSING", "Mẫu thông báo sai sót chưa có phiên bản đã phát hành");
        }
        InvoiceTemplateVersionEntity version = requireNoticeVersion(
                versions.findById(form.getTemplateVersionId()).orElseThrow(TemplateException::missing));
        message.setTemplateVersionId(version.getId());
        messages.saveAndFlush(message);
        return version;
    }

    private InvoiceTemplateVersionEntity requireNoticeVersion(InvoiceTemplateVersionEntity version) {
        InvoiceTemplateEntity template = templates.findById(version.getTemplateId()).orElseThrow(TemplateException::missing);
        if (!"SYSTEM".equals(template.getScope()) || !Objects.equals(template.getDocumentType(), TemplateDocumentType.ERROR_NOTICE)) {
            throw TemplateException.invalid("TEMPLATE_BINDING_INVALID", "Phiên bản mẫu thông báo không hợp lệ");
        }
        return version;
    }

    private Map<String, String> context(ErrorMessageEntity message, String xml) {
        Map<String, String> context = new LinkedHashMap<>();
        context.put("noticeType", String.valueOf(message.getNotificationType() == null ? 1 : message.getNotificationType()));
        context.put("noticeDate", message.getNoticeDate() == null ? "" : message.getNoticeDate().toString());
        boolean signed = message.getSignedXml() != null && !message.getSignedXml().isBlank();
        SignatureState nnt = signatureState(xml, "NNT", signed, message.getSignatureInfo());
        SignatureState buyer = signatureState(xml, "NMua", signed, message.getSignatureInfo());
        put(context, "noticeNntSignature", nnt);
        put(context, "noticeBuyerSignature", buyer);
        return context;
    }

    private void put(Map<String, String> context, String prefix, SignatureState state) {
        context.put(prefix + "Present", Boolean.toString(state.present()));
        context.put(prefix + "Verified", Boolean.toString(state.verified()));
        context.put(prefix + "Signer", state.signer());
        context.put(prefix + "SignedAt", state.signedAt());
    }

    private SignatureState signatureState(String xml, String role, boolean signed, String signatureInfo) {
        if (!signed) return new SignatureState(false, false, "", "");
        try {
            org.w3c.dom.Document document = InvoiceViewModelMapper.parse(xml);
            List<Element> roots = find(document.getDocumentElement(), List.of("DSCKS", role, "Signature"));
            if (roots.isEmpty()) return new SignatureState(false, false, "", "");
            Element signature = roots.getFirst();
            String time = text(find(signature, List.of("Object", "SignatureProperties", "SignatureProperty", "SigningTime")));
            return new SignatureState(true, false, signatureSigner(signatureInfo), formatSigningTime(time));
        } catch (RuntimeException ex) {
            return new SignatureState(false, false, "", "");
        }
    }

    private String signatureSigner(String signatureInfo) {
        if (signatureInfo == null || signatureInfo.isBlank()) return "";
        String value = signatureInfo.trim();
        if (!value.startsWith("{")) return value;
        try {
            JsonNode info = new ObjectMapper().readTree(value);
            for (String key : List.of("name", "signerName", "subjectName", "commonName", "subject")) {
                JsonNode node = info.get(key);
                if (node != null && node.isValueNode() && !node.asText().isBlank()) return node.asText().trim();
            }
            JsonNode signer = info.get("signer");
            if (signer != null && signer.isObject()) {
                JsonNode name = signer.get("name");
                if (name != null && name.isValueNode() && !name.asText().isBlank()) return name.asText().trim();
            }
        } catch (Exception ignored) { }
        return "";
    }

    private static List<Element> find(Element root, List<String> path) {
        List<Element> current = List.of(root);
        for (String part : path) {
            List<Element> next = new ArrayList<>();
            for (Element item : current) {
                for (Node child = item.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (child instanceof Element element && name(element).equals(part)) next.add(element);
                }
            }
            current = next;
        }
        return current;
    }

    private static String text(List<Element> elements) {
        return elements.isEmpty() ? "" : elements.getFirst().getTextContent();
    }

    private static String name(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
    }

    private static String formatSigningTime(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh"))
                    .format(DateTimeFormatter.ofPattern("dd / MM / yyyy"));
        } catch (RuntimeException ignored) { }
        return value;
    }

    private static com.fasterxml.jackson.databind.JsonNode readLayout(String source) {
        try { return new com.fasterxml.jackson.databind.ObjectMapper().readTree(source); }
        catch (Exception ex) { throw TemplateException.invalid("INVALID_LAYOUT", "Không đọc được mẫu thông báo"); }
    }

    private record RenderInput(com.fasterxml.jackson.databind.JsonNode layout, String xml,
                               InvoiceTemplateVersionEntity version, Map<String, String> context) { }
    private record SignatureState(boolean present, boolean verified, String signer, String signedAt) { }
}
