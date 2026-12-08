package vn.hoadon.invoice.template.compiler;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import vn.hoadon.invoice.template.catalog.InvoiceFieldCatalog;
import vn.hoadon.invoice.template.catalog.InvoiceCatalogSnapshot;
import vn.hoadon.invoice.template.service.TemplateException;
import vn.hoadon.invoice.template.service.TemplateDocumentType;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
public class JsonLayoutCompiler {
    public static final String SCHEMA_VERSION = "invoice-layout/1";
    public static final String COMPILER_VERSION = "layout-compiler/7";
    private static final Set<String> FORMATTERS = Set.of("plainText", "moneyByCurrency", "decimal", "date", "dateTime", "invoiceNumber");
    private static final Set<String> TYPES = Set.of("stack", "columns", "text", "field", "checkbox", "image", "itemsTable", "taxSummaryTable", "feesTable", "relatedInvoice", "totals", "signatureSummary", "divider", "spacer", "pageBreak", "table", "emptyTable");
    private final InvoiceFieldCatalog catalog;

    public JsonLayoutCompiler(InvoiceFieldCatalog catalog) { this.catalog = catalog; }

    public InvoiceCatalogSnapshot catalogSnapshot(JsonNode layout) {
        int documentType = layout.path("documentType").asInt(TemplateDocumentType.INVOICE);
        return catalog.snapshot(layout.path("fieldCatalogVersion").asText()).forDocumentType(documentType);
    }

    public Set<String> validate(JsonNode layout, boolean publishing) {
        return validate(layout, publishing, null, null);
    }

    public Set<String> validate(JsonNode layout, boolean publishing, Integer category, Integer stockIssueType) {
        properties(layout, Set.of("schemaVersion", "documentType", "fieldCatalogVersion", "page", "theme", "fontFamilies", "assets", "body"));
        int documentType = TemplateDocumentType.require(layout.path("documentType").asInt(TemplateDocumentType.INVOICE));
        if (!SCHEMA_VERSION.equals(layout.path("schemaVersion").asText()) || layout.path("fieldCatalogVersion").asText().isBlank()) {
            fail("Phiên bản layout hoặc danh mục trường không được hỗ trợ");
        }
        var definitions = catalogSnapshot(layout);
        if (documentType == TemplateDocumentType.INVOICE && category != null) definitions = definitions.forInvoiceType(category, stockIssueType);
        JsonNode page = layout.path("page");
        properties(page, Set.of("format", "orientation", "marginMm"));
        choice(page, "format", Set.of("A4", "A5"), "A4");
        choice(page, "orientation", Set.of("portrait", "landscape"), "portrait");
        JsonNode margin = page.path("marginMm");
        properties(margin, Set.of("top", "right", "bottom", "left"));
        for (String side : List.of("top", "right", "bottom", "left")) number(margin, side, 3, 40, 10);
        JsonNode theme = layout.path("theme");
        properties(theme, Set.of("fontAssetFamily", "fontSizePt", "lineHeight", "color"));
        number(theme, "fontSizePt", 7, 32, 10);
        number(theme, "lineHeight", 1, 2, 1.3);
        color(theme, "color");
        if (!Set.of("body", "sans").contains(theme.path("fontAssetFamily").asText("body"))) fail("Font chưa được đăng ký");
        if (!layout.path("assets").isObject()) fail("Danh sách tài nguyên không hợp lệ");
        if (layout.path("assets").size() > 100) fail("Mẫu có quá nhiều tài nguyên");
        layout.path("assets").fields().forEachRemaining(entry -> {
            if (!entry.getKey().matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}")) fail("Tên tài nguyên không hợp lệ");
            properties(entry.getValue(), Set.of("assetId"));
            if (!entry.getValue().path("assetId").canConvertToLong() || entry.getValue().path("assetId").asLong() < 1) fail("Asset ID không hợp lệ");
        });
        JsonNode families = layout.path("fontFamilies");
        if (families.isObject()) {
            families.fields().forEachRemaining(entry -> {
                if (!Set.of("body", "sans").contains(entry.getKey())) fail("Font family không được hỗ trợ");
                properties(entry.getValue(), Set.of("regularAsset", "boldAsset", "italicAsset", "boldItalicAsset"));
                entry.getValue().elements().forEachRemaining(value -> {
                    if (!value.isTextual() || !layout.path("assets").has(value.asText())) fail("Font thiếu tài nguyên");
                });
                if (!entry.getValue().has("regularAsset") || !entry.getValue().has("boldAsset") || !entry.getValue().has("italicAsset") || !entry.getValue().has("boldItalicAsset")) fail("Font tùy chỉnh cần đủ regular, bold, italic và bold-italic");
            });
        } else if (!families.isMissingNode()) fail("Cấu hình font không hợp lệ");
        Set<String> ids = new HashSet<>();
        Set<String> bindings = new HashSet<>();
        validateBlock(layout.path("body"), layout, ids, bindings, "", 0, false, definitions);
        Set<String> required = definitions.fields().stream().filter(InvoiceCatalogSnapshot.Field::active)
                .filter(InvoiceCatalogSnapshot.Field::requiredDisplay).map(InvoiceCatalogSnapshot.Field::key)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (publishing && !bindings.containsAll(required)) {
            Set<String> missing = new TreeSet<>(required);
            missing.removeAll(bindings);
            throw TemplateException.invalid("REQUIRED_DISPLAY_MISSING", "Mẫu thiếu trường hiển thị: " + String.join(", ", missing));
        }
        return bindings;
    }

    private void validateBlock(JsonNode block, JsonNode layout, Set<String> ids, Set<String> bindings, String group,
                               int depth, boolean conditional, InvoiceCatalogSnapshot definitions) {
        if (depth > 16 || ids.size() >= 500) fail("Bố cục vượt giới hạn độ sâu hoặc số khối");
        properties(block, Set.of("id", "type", "children", "style", "position", "headerStyle", "cellStyle", "condition", "text", "prefix", "fieldKey", "formatter", "label", "blankLineMm", "asset", "widthMm", "heightMm", "gapMm", "ratios", "columns", "dataSource", "repeatHeader", "rowSplitPolicy", "signatureRole", "checkedValue", "minDisplayRows", "numberLabel"));
        String id = block.path("id").asText();
        if (!id.matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}") || !ids.add(id)) fail("ID khối thiếu, trùng hoặc không hợp lệ");
        String type = block.path("type").asText();
        if (!TYPES.contains(type)) fail("Loại khối không được hỗ trợ: " + type);
        validateStyle(block.path("style"));
        if (block.has("position")) {
            JsonNode position = block.get("position");
            properties(position, Set.of("xMm", "yMm"));
            number(position, "xMm", -1000, 1000, 0);
            number(position, "yMm", -1000, 1000, 0);
        }
        number(block, "gapMm", 0, 20, 2);
        number(block, "widthMm", 1, 270, 30);
        number(block, "heightMm", 1, 150, 10);
        number(block, "blankLineMm", 10, 240, 100);
        boolean hasCondition = conditional || block.has("condition");
        if (block.has("condition")) validateCondition(block.get("condition"), 0, definitions);
        if (type.equals("field")) {
            String key = block.path("fieldKey").asText();
            validateField(key, group, definitions);
            if (!hasCondition) bindings.add(key);
            validateFormatter(block);
        }
        if (type.equals("checkbox")) {
            validateField(block.path("fieldKey").asText(), group, definitions);
            if (!block.path("text").isTextual() || block.path("text").asText().length() > 5000
                    || (block.has("prefix") && (!block.path("prefix").isTextual() || block.path("prefix").asText().length() > 100))) {
                fail("Nội dung checkbox không hợp lệ");
            }
            if (!block.path("checkedValue").isValueNode()) fail("Giá trị checkbox không hợp lệ");
            if (!hasCondition) bindings.add(block.path("fieldKey").asText());
        }
        if (type.equals("signatureSummary")) {
            String role = block.path("signatureRole").asText("");
            if (definitions.documentType() == TemplateDocumentType.ERROR_NOTICE) {
                if (!Set.of("NNT", "NMua").contains(role)) fail("Vai trò chữ ký thông báo không hợp lệ");
            } else if (definitions.documentType() == TemplateDocumentType.REGISTER_INVOICE) {
                if (!"NNT".equals(role)) fail("Vai trò chữ ký tờ khai không hợp lệ");
            } else if (!role.isBlank()) {
                fail("Vai trò chữ ký chỉ được dùng cho thông báo sai sót");
            }
        }
        if (type.equals("text") && (!block.path("text").isTextual() || block.path("text").asText().length() > 5000)) fail("Nội dung text không hợp lệ");
        if (type.equals("image") && !layout.path("assets").has(block.path("asset").asText())) fail("Ảnh chưa có trong manifest");
        if (type.equals("emptyTable")) {
            validateStyle(block.path("headerStyle"));
            validateStyle(block.path("cellStyle"));
            JsonNode columns = block.path("columns");
            if (!columns.isArray() || columns.isEmpty() || columns.size() > 15) fail("Số cột bảng trống không hợp lệ");
            double total = 0;
            Set<String> columnIds = new HashSet<>();
            for (JsonNode column : columns) {
                properties(column, Set.of("id", "label", "numberLabel", "widthPercent", "style"));
                validateStyle(column.path("style"));
                String columnId = column.path("id").asText();
                if (!columnId.matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}") || !columnIds.add(columnId)) fail("ID cột không hợp lệ");
                if (!column.path("label").isTextual() || !column.path("numberLabel").isTextual()) fail("Tiêu đề cột trống không hợp lệ");
                total += number(column, "widthPercent", 1, 100, 0);
            }
            if (Math.abs(total - 100) > 0.01) fail("Tổng độ rộng cột phải bằng 100%");
            number(block, "minDisplayRows", 1, 100, 1);
        }
        if (!type.equals("emptyTable") && (type.endsWith("Table") || type.equals("table"))) {
            validateStyle(block.path("headerStyle"));
            validateStyle(block.path("cellStyle"));
            String expected = type.equals("table") ? block.path("dataSource").asText() : switch (type) { case "itemsTable" -> "items"; case "feesTable" -> "fees"; default -> "taxGroups"; };
            if (!block.path("dataSource").asText(expected).equals(expected)) fail("Nguồn bảng không khớp loại bảng");
            if (!definitions.isTableGroup(expected))
                fail("Bảng dữ liệu không tồn tại hoặc không có phần tử: " + expected
                        + " (không thuộc cấp hóa đơn)");
            JsonNode columns = block.path("columns");
            if (!columns.isArray() || columns.isEmpty() || columns.size() > 15) fail("Số cột bảng không hợp lệ");
            double total = 0;
            Set<String> columnIds = new HashSet<>();
            for (JsonNode column : columns) {
                properties(column, Set.of("id", "label", "headerGroup", "fieldKey", "widthPercent", "formatter", "style"));
                validateStyle(column.path("style"));
                if (column.has("headerGroup") && (!column.path("headerGroup").isTextual() || column.path("headerGroup").asText().length() > 120)) {
                    fail("Nhóm tiêu đề cột không hợp lệ");
                }
                String columnId = column.path("id").asText();
                if (!columnId.matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}") || !columnIds.add(columnId)) fail("ID cột không hợp lệ");
                validateField(column.path("fieldKey").asText(), expected, definitions);
                validateFormatter(column);
                total += number(column, "widthPercent", 1, 100, 0);
                if (!hasCondition) bindings.add(column.path("fieldKey").asText());
            }
            if (Math.abs(total - 100) > 0.01) fail("Tổng độ rộng cột phải bằng 100%");
            choice(block, "rowSplitPolicy", Set.of("splitIfOversized"), "splitIfOversized");
            number(block, "minDisplayRows", 1, 100, 1);
        }
        JsonNode children = block.path("children");
        if ("signatureSummary".equals(type) && !block.has("children")) return;
        if (Set.of("stack", "columns", "totals", "relatedInvoice", "signatureSummary").contains(type)) {
            if (!children.isArray() || children.size() > 100) fail("Danh sách khối con không hợp lệ");
            for (JsonNode child : children) validateBlock(child, layout, ids, bindings, group, depth + 1, hasCondition, definitions);
            if (type.equals("columns") && children.size() > 6) fail("Tối đa 6 cột trong một vùng");
        } else if (block.has("children")) fail("Loại khối không nhận children");
    }

    private void validateField(String key, String group, InvoiceCatalogSnapshot definitions) {
        var field = definitions.requireField(key);
        if (!group.isEmpty()) {
            String scope = definitions.rowScope(field.dataset());
            if (!group.equals(scope) && !("document".equals(scope) && group.equals(field.group())))
                fail("Phần tử không thuộc bảng " + group + ": " + key);
            return;
        }
        String scope = definitions.rowScope(field.dataset());
        if (!"document".equals(scope) && !scope.equals(group)) fail("Trường lặp phải nằm trong bảng đúng nhóm: " + key);
    }

    private void validateCondition(JsonNode condition, int depth, InvoiceCatalogSnapshot definitions) {
        if (depth > 6) fail("Điều kiện quá sâu");
        properties(condition, Set.of("op", "fieldKey", "value", "values", "conditions", "condition"));
        String op = condition.path("op").asText();
        if (Set.of("hasValue", "equals", "in").contains(op)) {
            validateField(condition.path("fieldKey").asText(), "", definitions);
            if (op.equals("equals") && !condition.path("value").isValueNode()) fail("Giá trị điều kiện không hợp lệ");
            if (op.equals("in") && (!condition.path("values").isArray() || condition.path("values").size() > 30)) fail("Danh sách điều kiện không hợp lệ");
        } else if (Set.of("all", "any").contains(op)) {
            if (!condition.path("conditions").isArray() || condition.path("conditions").size() > 10) fail("Điều kiện không hợp lệ");
            for (JsonNode child : condition.path("conditions")) validateCondition(child, depth + 1, definitions);
        } else if (op.equals("not")) validateCondition(condition.path("condition"), depth + 1, definitions);
        else fail("Phép so sánh không được hỗ trợ");
    }

    private void validateStyle(JsonNode style) {
        if (style.isMissingNode()) return;
        properties(style, Set.of("fontSizePt", "fontWeight", "fontStyle", "textTransform", "textAlign", "color", "backgroundColor", "paddingMm", "borderWidthMm", "borderColor", "marginLeftMm", "offsetTopMm", "wrap"));
        number(style, "fontSizePt", 7, 36, 10);
        number(style, "paddingMm", 0, 10, 0);
        number(style, "borderWidthMm", 0, 2, 0);
        number(style, "marginLeftMm", -100, 270, 0);
        number(style, "offsetTopMm", -150, 150, 0);
        choice(style, "fontWeight", Set.of("400", "700"), "400");
        choice(style, "fontStyle", Set.of("normal", "italic"), "normal");
        choice(style, "textTransform", Set.of("none", "uppercase", "lowercase", "capitalize"), "none");
        choice(style, "textAlign", Set.of("left", "center", "right"), "left");
        choice(style, "wrap", Set.of("expand"), "expand");
        for (String key : List.of("color", "backgroundColor", "borderColor")) color(style, key);
    }

    public String compile(JsonNode layout, Map<String, Object> data) {
        validate(layout, false);
        JsonNode page = layout.path("page");
        JsonNode theme = layout.path("theme");
        String margin = String.join(" ", List.of("top", "right", "bottom", "left").stream().map(s -> page.path("marginMm").path(s).asText("10") + "mm").toList());
        String family = theme.path("fontAssetFamily").asText("body");
        String css = "@page{size:" + page.path("format").asText("A4") + " " + page.path("orientation").asText("portrait") + ";margin:" + margin + "}"
                + "*{box-sizing:border-box}html,body{margin:0;padding:0}body{font-family:'invoice-" + family + "';font-size:" + theme.path("fontSizePt").asText("10") + "pt;line-height:" + theme.path("lineHeight").asText("1.3") + ";color:" + theme.path("color").asText("#000000") + "}"
                + ".block{overflow-wrap:anywhere;min-width:0;transform:translate(var(--block-x,0mm),var(--block-y,0mm))}.text{white-space:pre-wrap}.field-blank-line{display:inline-block;height:.9em;border-bottom:.25mm dotted currentColor;vertical-align:baseline}.stack,.totals{display:flex;flex-direction:column}.columns{display:flex;align-items:stretch}.columns>.block{flex:1}.columns>.block[data-width-fixed]{flex:0 0 auto}.columns>.block[data-height-fixed]{align-self:flex-start}table{width:100%;border-collapse:collapse;table-layout:fixed}th,td{padding:1.5mm;border:.2mm solid #cbd5e1;vertical-align:top;overflow-wrap:anywhere}th:first-child,td:first-child{white-space:nowrap;overflow-wrap:normal}thead{display:table-header-group}tr{break-inside:avoid}tr.oversized{break-inside:auto}.totals,.signature,.signatureSummary{break-inside:avoid}.signature,.signatureSummary{text-align:center}.signature-valid-box{position:relative;display:inline-block;width:100%;height:100%;min-height:100%;margin-top:2mm;border:.25mm solid #174a8b;padding:2mm 3mm;text-align:left;color:#f00;font-size:9pt;line-height:1.35}.signature-valid-box-children{margin-top:0;border:0;padding:0}.signature-valid-box>.block{width:max-content;max-width:100%}.signature-valid-title{margin-bottom:1mm}.signatureSummary:not([style*='width']) .signature-valid-box{width:62mm;height:auto;min-height:0}.signature-valid-check{position:absolute;left:50%;top:50%;width:10mm;height:8mm;display:block;line-height:0;opacity:.72;transform:translate(-50%,-50%)}.signature-valid-check svg{display:block;width:100%;height:100%;overflow:visible}.divider hr{margin:0;border:0;border-top:.25mm solid currentColor}.page-break{break-before:page}img{max-width:100%;object-fit:contain}p{margin:0}";
        boolean landscape = "landscape".equals(page.path("orientation").asText());
        boolean a5 = "A5".equals(page.path("format").asText());
        double shortSide = a5 ? 148 : 210, longSide = a5 ? 210 : 297;
        double width = (landscape ? longSide : shortSide) - page.path("marginMm").path("left").asDouble(10) - page.path("marginMm").path("right").asDouble(10);
        double height = (landscape ? shortSide : longSide) - page.path("marginMm").path("top").asDouble(10) - page.path("marginMm").path("bottom").asDouble(10);
        StringBuilder out = new StringBuilder("<!doctype html><html><head><meta charset=\"UTF-8\"><meta name=\"invoice-printable-width-mm\" content=\"" + width + "\"><meta name=\"invoice-printable-height-mm\" content=\"" + height + "\"><meta name=\"invoice-page-margin-mm\" content=\"" + margin + "\"><style>" + css + "</style></head><body>");
        renderBlock(layout.path("body"), layout, data, out);
        return out.append("</body></html>").toString();
    }

    private void renderBlock(JsonNode block, JsonNode layout, Map<String, Object> data, StringBuilder out) {
        if (block.has("condition") && !matches(block.get("condition"), data)) return;
        String type = block.path("type").asText();
        out.append("<div");
        if (block.has("widthMm")) out.append(" data-width-fixed=\"true\"");
        if (block.has("heightMm")) out.append(" data-height-fixed=\"true\"");
        out.append(" class=\"block ").append(type).append("\" data-block-id=\"").append(escape(block.path("id").asText())).append("\" style=\"").append(style(block.path("style"))).append(positionStyle(block));
        if (Set.of("stack", "columns", "totals").contains(type)) out.append("gap:").append(block.path("gapMm").asText("2")).append("mm;");
        if (block.has("widthMm")) out.append("width:").append(block.path("widthMm").asText()).append("mm;");
        if (block.has("heightMm")) out.append("min-height:").append(block.path("heightMm").asText()).append("mm;");
        out.append("\">");
        switch (type) {
            case "stack", "columns", "totals", "relatedInvoice" -> { for (JsonNode child : block.path("children")) renderBlock(child, layout, data, out); }
            case "text" -> out.append(escape(block.path("text").asText()));
            case "field" -> {
                if (!block.path("label").asText().isBlank()) out.append("<span>").append(escape(block.path("label").asText())).append(": </span>");
                String value = format(data.get(block.path("fieldKey").asText()), block.path("formatter").asText("plainText"));
                if (value.isBlank() && block.has("blankLineMm")) {
                    out.append("<span class=\"field-blank-line\" style=\"width:")
                            .append(block.path("blankLineMm").asText()).append("mm\"></span>");
                } else {
                    out.append(escape(value));
                }
            }
            case "checkbox" -> {
                Object value = data.get(block.path("fieldKey").asText());
                boolean checked = String.valueOf(value).equals(block.path("checkedValue").asText())
                        || (value instanceof Boolean b && b && "1".equals(block.path("checkedValue").asText()));
                out.append(escape(block.path("prefix").asText(""))).append(checked ? "☑ " : "☐ ").append(escape(block.path("text").asText()));
            }
            case "image" -> out.append("<img alt=\"\" src=\"https://invoice-assets.invalid/").append(layout.path("assets").path(block.path("asset").asText()).path("assetId").asLong()).append("\" style=\"width:").append(block.path("widthMm").asText("30")).append("mm;height:").append(block.path("heightMm").asText("15")).append("mm\">");
            case "itemsTable", "taxSummaryTable", "feesTable", "table" -> renderTable(block, data, out);
            case "emptyTable" -> renderEmptyTable(block, out);
            case "divider" -> out.append("<hr>");
            case "spacer" -> out.append("<div style=\"height:").append(block.path("heightMm").asText("5")).append("mm\"></div>");
            case "pageBreak" -> out.append("<div class=\"page-break\"></div>");
            case "signatureSummary" -> renderSignatureSummary(block, layout, data, out);
            default -> throw new IllegalStateException(type);
        }
        out.append("</div>");
    }

    private void renderSignatureSummary(JsonNode block, JsonNode layout, Map<String, Object> data, StringBuilder out) {
        String role = block.path("signatureRole").asText("");
        if (Set.of("NNT", "NMua").contains(role)) {
            String prefix = "NNT".equals(role)
                    ? (data.containsKey("presentation.declarationNntSignaturePresent") ? "presentation.declarationNntSignature" : "presentation.noticeNntSignature")
                    : "presentation.noticeBuyerSignature";
            boolean present = "true".equalsIgnoreCase(String.valueOf(data.getOrDefault(prefix + "Present", "false")));
            if (!present) return;
            boolean verified = "true".equalsIgnoreCase(String.valueOf(data.getOrDefault(prefix + "Verified", "false")));
            String signer = escape(String.valueOf(data.getOrDefault(prefix + "Signer", "")));
            String signedAt = escape(String.valueOf(data.getOrDefault(prefix + "SignedAt", "")));
            out.append("<div class=\"signature-valid-box\"><div class=\"signature-valid-title\">")
                    .append(verified ? "Signature Valid" : "Đã ký số").append("</div>");
            if (!signer.isBlank()) out.append("<div>Ký bởi: ").append(signer).append("</div>");
            if (!signedAt.isBlank()) out.append("<div>Ký ngày: ").append(signedAt).append("</div>");
            if (verified) out.append(signatureValidMark());
            out.append("</div>");
            return;
        }
        JsonNode children = block.path("children");
        if (children.isArray() && !children.isEmpty()) {
            boolean blockHasFrame = block.path("style").path("borderWidthMm").asDouble(0) > 0;
            out.append("<div class=\"signature-valid-box").append(blockHasFrame ? " signature-valid-box-children" : "").append("\">");
            for (JsonNode child : children) renderBlock(child, layout, data, out);
            if ("true".equalsIgnoreCase(String.valueOf(data.getOrDefault("presentation.signatureValid", "")))) {
                out.append(signatureValidMark());
            }
            out.append("</div>");
            return;
        }
        if ("true".equalsIgnoreCase(String.valueOf(data.getOrDefault("presentation.signatureValid", "")))) {
            String signer = escape(String.valueOf(data.getOrDefault("presentation.signatureSigner", "")));
            String signedAt = escape(String.valueOf(data.getOrDefault("presentation.signatureSignedAt", "")));
            out.append("<div class=\"signature-valid-box\"><div class=\"signature-valid-title\">Signature Valid</div>")
                    .append("<div>Ký bởi: ").append(signer).append("</div>")
                    .append("<div>Ký ngày: ").append(signedAt).append("</div>")
                    .append(signatureValidMark()).append("</div>");
        }
    }

    private static String signatureValidMark() {
        return "<span class=\"signature-valid-check\" aria-label=\"Signature Valid\"><svg viewBox=\"0 0 52 40\" aria-hidden=\"true\"><path d=\"M2 17L10 9l13 12L43 1l8 8-28 29z\" fill=\"#3f7008\"/><path d=\"M4 16l6-5 13 12L43 3l5 5-25 25z\" fill=\"#78a92e\"/><path d=\"M10 11l13 12L43 3\" fill=\"none\" stroke=\"#a8cf5b\" stroke-width=\"2\"/></svg></span>";
    }

    @SuppressWarnings("unchecked")
    private void renderTable(JsonNode block, Map<String, Object> data, StringBuilder out) {
        String group = block.path("type").asText().equals("table") ? block.path("dataSource").asText() : switch (block.path("type").asText()) { case "itemsTable" -> "items"; case "feesTable" -> "fees"; default -> "taxGroups"; };
        out.append("<table><colgroup>");
        for (JsonNode column : block.path("columns")) out.append("<col style=\"width:").append(column.path("widthPercent").asText()).append("%\">");
        List<JsonNode> columns = new ArrayList<>();
        block.path("columns").forEach(columns::add);
        Map<String, Integer> headerGroups = new LinkedHashMap<>();
        for (JsonNode column : columns) {
            String groupLabel = column.path("headerGroup").asText("").trim();
            if (!groupLabel.isBlank()) headerGroups.merge(groupLabel, 1, Integer::sum);
        }
        boolean groupedHeader = !headerGroups.isEmpty();
        out.append("</colgroup><thead><tr>");
        Set<String> emittedGroups = new HashSet<>();
        for (JsonNode column : columns) {
            String groupLabel = column.path("headerGroup").asText("").trim();
            if (groupLabel.isBlank()) {
                out.append("<th").append(groupedHeader ? " rowspan=\"2\"" : "").append(" style=\"")
                        .append(style(block.path("headerStyle"))).append("\">")
                        .append(escape(column.path("label").asText())).append("</th>");
            } else if (emittedGroups.add(groupLabel)) {
                out.append("<th colspan=\"").append(headerGroups.get(groupLabel)).append("\" style=\"")
                        .append(style(block.path("headerStyle"))).append("\">")
                        .append(escape(groupLabel)).append("</th>");
            }
        }
        if (groupedHeader) {
            out.append("</tr><tr>");
            for (JsonNode column : columns) {
                String groupLabel = column.path("headerGroup").asText("").trim();
                if (!groupLabel.isBlank()) {
                    out.append("<th style=\"").append(style(block.path("headerStyle"))).append("\">")
                            .append(escape(column.path("label").asText())).append("</th>");
                }
            }
        }
        out.append("</tr></thead><tbody>");
        Object value = data.get(group);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object row : list) if (row instanceof Map<?, ?> map) rows.add((Map<String, Object>) map);
        } else if (value instanceof Map<?, ?> map) {
            rows.add((Map<String, Object>) map);
        } else if (data.keySet().stream().anyMatch(key -> key.startsWith(group + "."))) {
            rows.add(data);
        }
        for (Map<String, Object> values : rows) {
                out.append("<tr>");
                for (JsonNode column : columns) out.append("<td style=\"").append(style(block.path("cellStyle"))).append(style(column.path("style"))).append("\">").append(escape(format(values.get(column.path("fieldKey").asText()), column.path("formatter").asText("plainText")))).append("</td>");
                out.append("</tr>");
        }
        int minRows = block.path("minDisplayRows").asInt(1);
        for (int i = rows.size(); i < minRows; i++) {
            out.append("<tr>");
            for (JsonNode column : columns) out.append("<td style=\"").append(style(block.path("cellStyle"))).append(style(column.path("style"))).append("\">&nbsp;</td>");
            out.append("</tr>");
        }
        out.append("</tbody></table>");
    }

    private void renderEmptyTable(JsonNode block, StringBuilder out) {
        out.append("<table><colgroup>");
        for (JsonNode column : block.path("columns")) out.append("<col style=\"width:").append(column.path("widthPercent").asText()).append("%\">");
        out.append("</colgroup><thead><tr>");
        for (JsonNode column : block.path("columns")) {
            out.append("<th style=\"").append(style(block.path("headerStyle"))).append(style(column.path("style"))).append("\">")
                    .append(escape(column.path("label").asText())).append("</th>");
        }
        out.append("</tr><tr>");
        for (JsonNode column : block.path("columns")) {
            out.append("<th style=\"").append(style(block.path("headerStyle"))).append(style(column.path("style"))).append("font-weight:400;\">")
                    .append(escape(column.path("numberLabel").asText())).append("</th>");
        }
        out.append("</tr></thead><tbody><tr>");
        for (JsonNode column : block.path("columns")) out.append("<td style=\"").append(style(block.path("cellStyle"))).append(style(column.path("style"))).append("\">&nbsp;</td>");
        out.append("</tr></tbody></table>");
    }

    private boolean matches(JsonNode node, Map<String, Object> data) {
        String value = String.valueOf(data.getOrDefault(node.path("fieldKey").asText(), ""));
        return switch (node.path("op").asText()) {
            case "hasValue" -> !value.isBlank();
            case "equals" -> value.equals(node.path("value").asText());
            case "in" -> { boolean found = false; for (JsonNode v : node.path("values")) found |= value.equals(v.asText()); yield found; }
            case "all" -> { boolean yes = true; for (JsonNode c : node.path("conditions")) yes &= matches(c, data); yield yes; }
            case "any" -> { boolean yes = false; for (JsonNode c : node.path("conditions")) yes |= matches(c, data); yield yes; }
            case "not" -> !matches(node.path("condition"), data);
            default -> false;
        };
    }

    private static String style(JsonNode node) {
        StringBuilder css = new StringBuilder();
        Map<String, String> names = Map.of("fontSizePt", "font-size", "fontWeight", "font-weight", "fontStyle", "font-style", "textTransform", "text-transform", "textAlign", "text-align", "color", "color", "backgroundColor", "background-color", "paddingMm", "padding", "borderColor", "border-color");
        names.forEach((key, name) -> { if (node.has(key)) css.append(name).append(':').append(node.get(key).asText()).append(key.endsWith("Pt") ? "pt" : key.endsWith("Mm") ? "mm" : "").append(';'); });
        if (node.path("borderWidthMm").asDouble() > 0) css.append("border-style:solid;border-width:").append(node.get("borderWidthMm").asText()).append("mm;");
        return css.toString();
    }

    private static String positionStyle(JsonNode block) {
        JsonNode position = block.path("position");
        JsonNode legacy = block.path("style");
        String x = block.has("position") ? position.path("xMm").asText("0") : legacy.path("marginLeftMm").asText("0");
        String y = block.has("position") ? position.path("yMm").asText("0") : legacy.path("offsetTopMm").asText("0");
        return "--block-x:" + x + "mm;--block-y:" + y + "mm;";
    }

    static String format(Object value, String formatter) {
        String text = value == null ? "" : String.valueOf(value);
        if (text.isBlank()) return "";
        try {
            if (formatter.equals("moneyByCurrency") || formatter.equals("decimal")) {
                var symbols = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("vi-VN"));
                return new DecimalFormat("#,##0.####################", symbols).format(new BigDecimal(text));
            }
            if (formatter.equals("date")) return LocalDate.parse(text).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            if (formatter.equals("dateTime")) {
                try { return OffsetDateTime.parse(text).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")); }
                catch (RuntimeException ignored) { }
                try { return Instant.parse(text).atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")); }
                catch (RuntimeException ignored) { }
                try { return LocalDateTime.parse(text).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")); }
                catch (RuntimeException ignored) { }
                return LocalDate.parse(text).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            }
        } catch (RuntimeException ex) { throw TemplateException.invalid("INVALID_FIELD_VALUE", "Dữ liệu không đúng định dạng " + formatter); }
        return text;
    }

    private static void validateFormatter(JsonNode node) { if (!FORMATTERS.contains(node.path("formatter").asText("plainText"))) fail("Formatter không được hỗ trợ"); }
    private static void properties(JsonNode node, Set<String> allowed) {
        if (!node.isObject()) fail("Cấu trúc layout phải là object");
        node.fieldNames().forEachRemaining(name -> { if (!allowed.contains(name)) fail("Thuộc tính không được hỗ trợ: " + name); });
    }
    private static double number(JsonNode node, String key, double min, double max, double fallback) {
        if (!node.has(key)) return fallback;
        JsonNode value = node.get(key);
        if (!value.isNumber() || !Double.isFinite(value.asDouble()) || value.asDouble() < min || value.asDouble() > max) fail("Giá trị " + key + " ngoài giới hạn");
        return value.asDouble();
    }
    private static void choice(JsonNode node, String key, Set<String> values, String fallback) { if (!values.contains(node.path(key).asText(fallback))) fail("Giá trị " + key + " không hợp lệ"); }
    private static void color(JsonNode node, String key) { if (node.has(key) && !node.get(key).asText().matches("#[0-9a-fA-F]{6}")) fail("Màu không hợp lệ: " + key); }
    private static void fail(String message) { throw TemplateException.invalid("INVALID_LAYOUT", message); }
    public static String escape(String text) { return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;"); }
}
