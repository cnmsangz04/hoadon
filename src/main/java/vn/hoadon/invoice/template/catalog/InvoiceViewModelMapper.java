package vn.hoadon.invoice.template.catalog;

import org.springframework.stereotype.Component;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import vn.hoadon.invoice.template.service.TemplateException;
import vn.hoadon.invoice.template.service.TemplateDocumentType;

import java.io.StringReader;
import java.util.*;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

@Component
public class InvoiceViewModelMapper {
    private final InvoiceFieldCatalog catalog;

    public InvoiceViewModelMapper(InvoiceFieldCatalog catalog) {
        this.catalog = catalog;
    }

    public Map<String, Object> map(String xml, Map<String, String> context) {
        return map(xml, context, catalog.latest());
    }

    public Map<String, Object> map(
            String xml, Map<String, String> context, InvoiceCatalogSnapshot snapshot) {
        Document document = parse(xml);
        if (snapshot.datasets().stream().anyMatch(dataset -> dataset.parent() != null))
            return mapLegacyHierarchy(document, context, snapshot);

        Map<String, Object> result = new LinkedHashMap<>();
        addPresentationContext(result, context);
        int[] count = {0};
        int documentType = snapshot.documentType() == null ? TemplateDocumentType.INVOICE : snapshot.documentType();
        String rootPath = TemplateDocumentType.root(documentType);
        var roots = elements(document, rootPath);
        if (roots.size() != 1) {
            throw TemplateException.invalid(
                    "DATASET_ROOT_INVALID", documentType == TemplateDocumentType.ERROR_NOTICE
                            ? "XML thông báo phải có đúng một phần tử /TBao"
                            : "XML hóa đơn phải có đúng một phần tử /HDon");
        }
        for (var group : snapshot.groups()) {
            if ("document".equals(group.code()) || !group.active()) continue;
            var groupFields = snapshot.fields().stream()
                    .filter(field -> group.code().equals(field.group()))
                    .filter(InvoiceCatalogSnapshot.Field::active)
                    .toList();
            if (groupFields.isEmpty()) continue;
            var groupRoots = elements(document, group.rootPath());
            if ("MANY".equals(group.cardinality())) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (var root : groupRoots) rows.add(mapGroupRow(root, group, groupFields, context, count));
                result.put(group.code(), rows);
                continue;
            }
            if (groupRoots.size() > 1) {
                throw TemplateException.invalid(
                        "DATASET_CARDINALITY", "Bảng dữ liệu đơn có nhiều dòng: " + group.code());
            }
            result.putAll(mapGroupRow(groupRoots.isEmpty() ? null : groupRoots.getFirst(), group, groupFields, context, count));
        }
        if (documentType == TemplateDocumentType.ERROR_NOTICE) {
            deriveNoticeValues(result);
            Object rows = result.get("noticeRows");
            if (rows instanceof List<?> list) {
                String noticeType = Objects.toString(result.get("notice.Loai"), "");
                String noticeDate = Objects.toString(result.get("notice.NTBao"), "");
                for (Object value : list) {
                    if (value instanceof Map<?, ?> row) {
                        @SuppressWarnings("unchecked") Map<String, Object> typedRow = (Map<String, Object>) row;
                        typedRow.put("noticeRows.NotificationLabel", "2".equals(noticeType) ? "Giải trình" : "Thông báo");
                        typedRow.put("noticeRows.InvoiceTypeLabel", invoiceTypeLabel(
                                Objects.toString(typedRow.get("noticeRows.LADHDDT"), ""), noticeDate));
                    }
                }
            }
        } else if (documentType == TemplateDocumentType.REGISTER_INVOICE) {
            deriveDeclarationValues(result);
            Object certs = result.get("declarationCerts");
            if (certs instanceof List<?> list) {
                for (Object value : list) if (value instanceof Map<?, ?> row) {
                    @SuppressWarnings("unchecked") Map<String, Object> typedRow = (Map<String, Object>) row;
                    deriveDeclarationCertRow(typedRow);
                }
            }
            deriveDeclarationRows(result, "declarationAuthorized", InvoiceViewModelMapper::deriveAuthorizedRow);
            deriveDeclarationRows(result, "declarationSuspend", InvoiceViewModelMapper::deriveSuspendRow);
            deriveDeclarationRows(result, "declarationIntegrated", InvoiceViewModelMapper::deriveIntegratedRow);
        } else {
            addSignatureDateContext(result, context);
        }
        return Collections.unmodifiableMap(result);
    }

    private Map<String, Object> mapGroupRow(
            Element root,
            InvoiceCatalogSnapshot.Group group,
            List<InvoiceCatalogSnapshot.Field> fields,
            Map<String, String> context,
            int[] count) {
        if (++count[0] > 100000)
            throw TemplateException.invalid("DATASET_LIMIT", "Dữ liệu lặp vượt giới hạn");
        Map<String, Object> result = new LinkedHashMap<>();
        for (var field : fields) {
            if ("DERIVED".equals(field.sourceType())) continue;
            String value = root == null ? "" : relativeText(root, field.sourcePath());
            if ("invoice.DSCKS.NBan.Signature.SignedAt".equals(field.key())) value = formatSignatureDate(value);
            result.put(field.key(), typed(field, value));
        }
        deriveNoticeRowValues(result, context);
        deriveDeclarationRowValues(result);
        return result;
    }

    private static void deriveDeclarationValues(Map<String, Object> result) {
        String citizen = Objects.toString(result.get("declaration.CCCDan"), "").trim();
        String passport = Objects.toString(result.get("declaration.SHChieu"), "").trim();
        result.put("declaration.Identity", citizen.isBlank() ? passport : citizen);
        String place = Objects.toString(result.get("declaration.DDanh"), "").trim();
        String date = Objects.toString(result.get("declaration.NLap"), "").trim();
        result.put("declaration.DateLine", declarationDateLine(place, date));
        result.put("declarationSend.CodedRoute", anyEquals(result, "declarationSend.NNTDBKKhan", "1") || anyEquals(result, "declarationSend.CQXLTSCong", "1") ? "1" : "0");
        result.put("declarationSend.UncodedRoute", anyEquals(result, "declarationSend.CDLTTDCQT", "1") || anyEquals(result, "declarationSend.CDLQTCTN", "1") || anyEquals(result, "declarationSend.TCNNgoai", "1") ? "1" : "0");
    }

    private static String declarationDateLine(String place, String date) {
        if (date.isBlank()) return place;
        try { return (place.isBlank() ? "" : place + ", ") + java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("'ngày' dd 'tháng' MM 'năm' yyyy")); }
        catch (RuntimeException ex) { return place.isBlank() ? date : place + ", " + date; }
    }

    private static boolean anyEquals(Map<String, Object> values, String key, String expected) {
        return expected.equals(Objects.toString(values.get(key), ""));
    }

    private static void deriveDeclarationRowValues(Map<String, Object> row) {
        String method = Objects.toString(row.get("declarationCerts.HThuc"), "");
        if (!method.isBlank()) row.put("declarationCerts.MethodLabel", switch (method) {
            case "1" -> "Thêm mới";
            case "2" -> "Gia hạn";
            case "3" -> "Ngừng sử dụng";
            default -> method;
        });
    }

    private static void deriveDeclarationCertRow(Map<String, Object> row) { deriveDeclarationRowValues(row); }

    private static void deriveAuthorizedRow(Map<String, Object> row) {
        String value = Objects.toString(row.get("declarationAuthorized.HDBRMVao"), "");
        row.put("declarationAuthorized.DirectionLabel", switch (value) {
            case "1" -> "Bán ra";
            case "2" -> "Mua vào";
            case "3" -> "Bán ra và mua vào";
            default -> value;
        });
    }

    private static void deriveSuspendRow(Map<String, Object> row) {
        String name = Objects.toString(row.get("declarationSuspend.TTCGP"), "");
        String tax = Objects.toString(row.get("declarationSuspend.MSTTCGP"), "");
        row.put("declarationSuspend.ProviderDisplay", tax.isBlank() ? name : name + " (MST: " + tax + ")");
    }

    private static void deriveIntegratedRow(Map<String, Object> row) {
        String name = Objects.toString(row.get("declarationIntegrated.Ten"), "");
        String tax = Objects.toString(row.get("declarationIntegrated.MST"), "");
        row.put("declarationIntegrated.OrganizationDisplay", tax.isBlank() ? name : name + " (MST: " + tax + ")");
        String from = Objects.toString(row.get("declarationIntegrated.TNgay"), "");
        String to = Objects.toString(row.get("declarationIntegrated.DNgay"), "");
        row.put("declarationIntegrated.PeriodDisplay", from.isBlank() && to.isBlank() ? "" : from + " - " + to);
    }

    private static void deriveDeclarationRows(Map<String, Object> result, String key, java.util.function.Consumer<Map<String, Object>> consumer) {
        Object value = result.get(key);
        if (value instanceof List<?> list) for (Object row : list) if (row instanceof Map<?, ?> map) {
            @SuppressWarnings("unchecked") Map<String, Object> typed = (Map<String, Object>) map;
            consumer.accept(typed);
        }
    }

    private static void deriveNoticeValues(Map<String, Object> result) {
        String place = Objects.toString(result.get("notice.DDanh"), "").trim();
        String date = Objects.toString(result.get("notice.NTBao"), "").trim();
        if (date.isBlank()) {
            result.put("notice.DateLine", place);
            return;
        }
        try {
            result.put("notice.DateLine", (place.isBlank() ? "" : place + ", ")
                    + java.time.LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("'ngày' dd 'tháng' MM 'năm' yyyy")));
        } catch (RuntimeException ex) {
            result.put("notice.DateLine", place.isBlank() ? date : place + ", " + date);
        }
    }

    private static void deriveNoticeRowValues(Map<String, Object> row, Map<String, String> context) {
        String notificationType = Objects.toString(context == null ? "" : context.get("noticeType"), "");
        if (notificationType.isBlank()) notificationType = Objects.toString(row.get("notice.Loai"), "");
        row.put("noticeRows.NotificationLabel", "2".equals(notificationType) ? "Giải trình" : "Thông báo");
        String code = Objects.toString(row.get("noticeRows.LADHDDT"), "");
        row.put("noticeRows.InvoiceTypeLabel", invoiceTypeLabel(code, Objects.toString(context == null ? "" : context.get("noticeDate"), "")));
    }

    private static String invoiceTypeLabel(String code, String noticeDate) {
        boolean old = false;
        try { old = !noticeDate.isBlank() && java.time.LocalDate.parse(noticeDate).isBefore(java.time.LocalDate.of(2026, 7, 1)); }
        catch (RuntimeException ignored) { }
        return switch (code) {
            case "1" -> old ? "Hóa đơn điện tử theo Nghị định 123/2020/NĐ-CP, Nghị định 70/2025/NĐ-CP" : "Hóa đơn điện tử theo Nghị định 254/2026/NĐ-CP";
            case "2" -> "Hóa đơn có mã xác thực của CQT theo Nghị định số 51/2010/NĐ-CP và Nghị định số 04/2014/NĐ-CP";
            case "3" -> "Các loại hóa đơn theo Nghị định số 51/2010/NĐ-CP và Nghị định số 04/2014/NĐ-CP (Trừ hóa đơn điện tử có mã xác thực)";
            case "4" -> old ? "Hóa đơn đặt in theo Nghị định 123/2020/NĐ-CP" : "Hóa đơn đặt in theo Nghị định 254/2026/NĐ-CP";
            case "5" -> "Hóa đơn đặt in theo Nghị định 254/2026/NĐ-CP";
            default -> code;
        };
    }

    private Map<String, Object> mapLegacyHierarchy(
            Document document,
            Map<String, String> context,
            InvoiceCatalogSnapshot snapshot) {
        Map<String, Object> result = new LinkedHashMap<>();
        addPresentationContext(result, context);
        int[] count = {0};
        for (var dataset : snapshot.datasets()) {
            if (dataset.parent() != null) continue;
            var roots = elements(document, dataset.rootPath());
            if (!"ONE".equals(dataset.cardinality()) || roots.size() != 1) {
                throw TemplateException.invalid(
                        "DATASET_ROOT_INVALID",
                        "Root hóa đơn phải chứa đúng một phần tử: " + dataset.code());
            }
            result.putAll(mapRow(roots.getFirst(), dataset, snapshot, context, count, 0));
        }
        addSignatureDateContext(result, context);
        return Collections.unmodifiableMap(result);
    }

    private Map<String, Object> mapRow(
            Element root,
            InvoiceCatalogSnapshot.Dataset dataset,
            InvoiceCatalogSnapshot snapshot,
            Map<String, String> context,
            int[] count,
            int depth) {
        if (depth > 16 || ++count[0] > 100000)
            throw TemplateException.invalid("DATASET_LIMIT", "Dữ liệu lặp vượt giới hạn");
        Map<String, Object> result = new LinkedHashMap<>();
        for (var field : snapshot.fields()) {
            if (!dataset.code().equals(field.dataset())) continue;
            String value = relativeText(root, field.sourcePath());
            if ("invoice.DSCKS.NBan.Signature.SignedAt".equals(field.key())) value = formatSignatureDate(value);
            result.put(field.key(), typed(field, value));
        }
        for (var child : snapshot.datasets()) {
            if (!dataset.code().equals(child.parent())) continue;
            var nodes = descendants(root, Arrays.asList(child.rootPath().split("/")));
            if ("ONE".equals(child.cardinality())) {
                if (nodes.size() > 1)
                    throw TemplateException.invalid(
                            "DATASET_CARDINALITY", "Dữ liệu đơn có nhiều dòng: " + child.code());
                if (!nodes.isEmpty())
                    result.putAll(
                            mapRow(nodes.getFirst(), child, snapshot, context, count, depth + 1));
            } else {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (var node : nodes)
                    rows.add(mapRow(node, child, snapshot, context, count, depth + 1));
                result.put(child.code(), rows);
            }
        }
        return result;
    }

    private static void addPresentationContext(Map<String, Object> result, Map<String, String> context) {
        if (context == null) return;
        for (String key : List.of("sampleMarker", "signatureSigner", "signatureSignedAt", "signatureValid", "statusLabel", "lookupCode", "authorityCode",
                "noticeNntSignaturePresent", "noticeNntSignatureVerified", "noticeNntSignatureSigner", "noticeNntSignatureSignedAt",
                    "noticeBuyerSignaturePresent", "noticeBuyerSignatureVerified", "noticeBuyerSignatureSigner", "noticeBuyerSignatureSignedAt",
                    "declarationNntSignaturePresent", "declarationNntSignatureVerified", "declarationNntSignatureSigner", "declarationNntSignatureSignedAt")) {
            String value = context.get(key);
            if (value != null) result.put("presentation." + key, value);
        }
    }

    private static void addSignatureDateContext(Map<String, Object> result, Map<String, String> context) {
        if (context == null) return;
        String value = context.get("signatureSignedAt");
        Object mapped = result.get("invoice.DSCKS.NBan.Signature.SignedAt");
        if (value != null && !value.isBlank() && (mapped == null || mapped.toString().isBlank())) {
            result.put("invoice.DSCKS.NBan.Signature.SignedAt", value);
        }
    }

    public static String formatSignatureDate(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            return java.time.OffsetDateTime.parse(value).atZoneSameInstant(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd / MM / yyyy"));
        } catch (RuntimeException ignored) { }
        try {
            return java.time.Instant.parse(value).atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd / MM / yyyy"));
        } catch (RuntimeException ignored) { }
        try {
            return java.time.LocalDateTime.parse(value)
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd / MM / yyyy"));
        } catch (RuntimeException ignored) { }
        try {
            return java.time.LocalDate.parse(value)
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd / MM / yyyy"));
        } catch (RuntimeException ignored) {
            return value;
        }
    }

    private static String relativeText(Element root, String selector) {
        var values = descendants(root, Arrays.asList(selector.split("/")));
        if (values.size() > 1)
            throw TemplateException.invalid(
                    "FIELD_CARDINALITY", "Trường đơn có nhiều giá trị: " + selector);
        return values.isEmpty() ? "" : text(values.getFirst());
    }

    private static Object typed(InvoiceCatalogSnapshot.Field field, String value) {
        if (value == null || value.isBlank()) return "";
        try {
            return switch (field.valueType()) {
                case "DECIMAL" -> new java.math.BigDecimal(value);
                case "INTEGER" -> {
                    new java.math.BigInteger(value);
                    yield value;
                }
                case "DATE" -> java.time.LocalDate.parse(value).toString();
                case "BOOLEAN" -> {
                    if (!Set.of("0", "1", "true", "false").contains(value))
                        throw new IllegalArgumentException();
                    yield value.equals("1") || value.equals("true");
                }
                default -> value;
            };
        } catch (IllegalArgumentException | java.time.DateTimeException ex) {
            throw TemplateException.invalid(
                    "INVALID_FIELD_VALUE",
                    "Dữ liệu không đúng kiểu " + field.valueType() + ": " + field.key());
        }
    }

    public static Document parse(String xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) {
            throw TemplateException.invalid("INVALID_XML", "Dữ liệu XML hóa đơn không hợp lệ");
        }
    }

    private static List<Element> elements(Document document, String path) {
        List<String> parts = Arrays.stream(path.split("/")).filter(p -> !p.isBlank()).toList();
        Element root = document.getDocumentElement();
        if (parts.isEmpty() || !name(root).equals(parts.getFirst())) return List.of();
        return descendants(root, parts.subList(1, parts.size()));
    }

    private static List<Element> descendants(Element parent, List<String> parts) {
        List<Element> current = List.of(parent);
        for (String part : parts) {
            PathSegment segment = PathSegment.parse(part);
            List<Element> next = new ArrayList<>();
            for (Element node : current) {
                for (Node child = node.getFirstChild();
                        child != null;
                        child = child.getNextSibling()) {
                    if (child instanceof Element element
                            && name(element).equals(segment.name())
                            && segment.matches(element))
                        next.add(element);
                }
            }
            current = next;
        }
        return current;
    }

    /** Supports a small XML path predicate for repeated TTin nodes. */
    private record PathSegment(String name, String filterName, String filterValue) {
        static PathSegment parse(String value) {
            int open = value.indexOf('[');
            if (open < 1 || !value.endsWith("]")) return new PathSegment(value, null, null);
            String name = value.substring(0, open);
            String expression = value.substring(open + 1, value.length() - 1);
            int equals = expression.indexOf('=');
            if (equals < 1 || equals == expression.length() - 1)
                return new PathSegment(value, null, null);
            String filterValue = expression.substring(equals + 1).trim();
            if (filterValue.length() < 2
                    || !((filterValue.startsWith("'") && filterValue.endsWith("'"))
                    || (filterValue.startsWith("\"") && filterValue.endsWith("\""))))
                return new PathSegment(value, null, null);
            return new PathSegment(
                    name,
                    expression.substring(0, equals).trim(),
                    filterValue.substring(1, filterValue.length() - 1));
        }

        boolean matches(Element element) {
            if (filterName == null) return true;
            for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element candidate
                        && InvoiceViewModelMapper.name(candidate).equals(filterName)
                        && text(candidate).equals(filterValue)) return true;
            }
            return false;
        }
    }

    private static String name(Element element) {
        return element.getLocalName() != null ? element.getLocalName() : element.getTagName();
    }

    private static String text(Element element) {
        return element == null ? "" : element.getTextContent();
    }
}
