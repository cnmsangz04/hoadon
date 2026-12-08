package vn.hoadon.invoice.template.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import vn.hoadon.entity.FormInvoiceEntity;
import vn.hoadon.entity.RegisterInvoiceEntity;
import vn.hoadon.invoice.template.catalog.InvoiceViewModelMapper;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateEntity;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateRepository;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateVersionEntity;
import vn.hoadon.invoice.template.persistence.InvoiceTemplateVersionRepository;
import vn.hoadon.invoice.template.render.TemplateRenderService;
import vn.hoadon.repositories.FormInvoiceRepository;
import vn.hoadon.repositories.RegisterInvoiceRepository;
import vn.hoadon.services.RegisterInvoiceService;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class RegisterInvoiceDocumentService {
    private final RegisterInvoiceRepository declarations;
    private final RegisterInvoiceService registerService;
    private final FormInvoiceRepository forms;
    private final InvoiceTemplateVersionRepository versions;
    private final InvoiceTemplateRepository templates;
    private final TemplateRenderService renderer;
    private final ObjectMapper mapper;

    public RegisterInvoiceDocumentService(RegisterInvoiceRepository declarations,
                                          RegisterInvoiceService registerService,
                                          FormInvoiceRepository forms,
                                          InvoiceTemplateVersionRepository versions,
                                          InvoiceTemplateRepository templates,
                                          TemplateRenderService renderer,
                                          ObjectMapper mapper) {
        this.declarations = declarations;
        this.registerService = registerService;
        this.forms = forms;
        this.versions = versions;
        this.templates = templates;
        this.renderer = renderer;
        this.mapper = mapper;
    }

    @Transactional
    public byte[] pdf(Long companyId, Long id) {
        RenderInput input = resolve(companyId, id);
        return renderer.renderDocumentPdf(input.layout(), input.xml(), input.version().getManifestJson(), "SYSTEM", null, input.context());
    }

    @Transactional
    public String html(Long companyId, Long id) {
        RenderInput input = resolve(companyId, id);
        return renderer.renderDocumentHtml(input.layout(), input.xml(), input.version().getManifestJson(), "SYSTEM", null, input.context());
    }

    private RenderInput resolve(Long companyId, Long id) {
        RegisterInvoiceEntity declaration = declarations.findByIdAndCompanyId(id, companyId)
                .orElseThrow(TemplateException::missing);
        boolean signed = declaration.getSignedXml() != null && !declaration.getSignedXml().isBlank();
        InvoiceTemplateVersionEntity version = versionFor(declaration, signed);
        String xml = signed ? declaration.getSignedXml() : registerService.buildUnsignedXml(declaration);
        return new RenderInput(readLayout(version.getSourceContent()), xml, version, context(declaration, xml));
    }

    private InvoiceTemplateVersionEntity versionFor(RegisterInvoiceEntity declaration, boolean signed) {
        if (declaration.getTemplateVersionId() != null) {
            return requireVersion(versions.findById(declaration.getTemplateVersionId()).orElseThrow(TemplateException::missing));
        }
        FormInvoiceEntity form = forms.findTopBySystemAndDocumentTypeAndStatusOrderByUpdatedAtDesc(
                1, TemplateDocumentType.REGISTER_INVOICE, 1)
                .orElseThrow(() -> TemplateException.invalid("REGISTER_INVOICE_TEMPLATE_MISSING", "Chưa kích hoạt mẫu tờ khai"));
        if (form.getTemplateVersionId() == null) {
            throw TemplateException.invalid("REGISTER_INVOICE_TEMPLATE_MISSING", "Mẫu tờ khai chưa có phiên bản đã phát hành");
        }
        InvoiceTemplateVersionEntity version = requireVersion(
                versions.findById(form.getTemplateVersionId()).orElseThrow(TemplateException::missing));
        if (signed) {
            declaration.setTemplateVersionId(version.getId());
            declarations.saveAndFlush(declaration);
        }
        return version;
    }

    private InvoiceTemplateVersionEntity requireVersion(InvoiceTemplateVersionEntity version) {
        InvoiceTemplateEntity template = templates.findById(version.getTemplateId()).orElseThrow(TemplateException::missing);
        if (!"SYSTEM".equals(template.getScope()) || !Objects.equals(template.getDocumentType(), TemplateDocumentType.REGISTER_INVOICE)) {
            throw TemplateException.invalid("TEMPLATE_BINDING_INVALID", "Phiên bản mẫu tờ khai không hợp lệ");
        }
        return version;
    }

    private Map<String, String> context(RegisterInvoiceEntity declaration, String xml) {
        Map<String, String> context = new LinkedHashMap<>();
        boolean signed = declaration.getSignedXml() != null && !declaration.getSignedXml().isBlank();
        SignatureState state = signatureState(xml, signed, declaration.getSignatureInfo());
        context.put("declarationNntSignaturePresent", Boolean.toString(state.present()));
        context.put("declarationNntSignatureVerified", Boolean.toString(state.verified()));
        context.put("declarationNntSignatureSigner", state.signer());
        context.put("declarationNntSignatureSignedAt", state.signedAt());
        return context;
    }

    private SignatureState signatureState(String xml, boolean signed, String signatureInfo) {
        if (!signed) return new SignatureState(false, false, "", "");
        try {
            org.w3c.dom.Document document = InvoiceViewModelMapper.parse(xml);
            List<Element> signatures = find(document.getDocumentElement(), List.of("DSCKS", "NNT", "Signature"));
            if (signatures.isEmpty()) return new SignatureState(false, false, "", "");
            Element signature = signatures.getFirst();
            String time = text(find(signature, List.of("Object", "SignatureProperties", "SignatureProperty", "SigningTime")));
            String signer = signatureSigner(signatureInfo);
            return new SignatureState(true, false, signer, formatSigningTime(time));
        } catch (RuntimeException ex) {
            return new SignatureState(false, false, "", "");
        }
    }

    private String signatureSigner(String signatureInfo) {
        if (signatureInfo == null || signatureInfo.isBlank()) return "";
        String value = signatureInfo.trim();
        if (!value.startsWith("{")) return value;
        try {
            JsonNode info = mapper.readTree(value);
            for (String key : List.of("name", "signerName", "subjectName", "commonName", "subject")) {
                JsonNode node = info.get(key);
                if (node != null && node.isValueNode() && !node.asText().isBlank()) return node.asText().trim();
            }
            JsonNode signer = info.get("signer");
            if (signer != null && signer.isObject()) {
                JsonNode name = signer.get("name");
                if (name != null && name.isValueNode() && !name.asText().isBlank()) return name.asText().trim();
            }
        } catch (Exception ignored) {
            return "";
        }
        return "";
    }

    private static List<Element> find(Element root, List<String> path) {
        List<Element> current = List.of(root);
        for (String part : path) {
            List<Element> next = new ArrayList<>();
            for (Element item : current) for (Node child = item.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element element && name(element).equals(part)) next.add(element);
            }
            current = next;
        }
        return current;
    }

    private static String text(List<Element> elements) { return elements.isEmpty() ? "" : elements.getFirst().getTextContent(); }
    private static String name(Element element) { return element.getLocalName() != null ? element.getLocalName() : element.getTagName(); }
    private static String formatSigningTime(String value) {
        if (value == null || value.isBlank()) return "";
        try { return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("dd / MM / yyyy HH:mm:ss")); }
        catch (RuntimeException ignored) { return value; }
    }
    private JsonNode readLayout(String source) {
        try { return mapper.readTree(source); }
        catch (Exception ex) { throw TemplateException.invalid("INVALID_LAYOUT", "Không đọc được mẫu tờ khai"); }
    }
    private record RenderInput(JsonNode layout, String xml, InvoiceTemplateVersionEntity version, Map<String, String> context) { }
    private record SignatureState(boolean present, boolean verified, String signer, String signedAt) { }
}
