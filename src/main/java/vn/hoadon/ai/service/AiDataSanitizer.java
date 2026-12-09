package vn.hoadon.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class AiDataSanitizer {
    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?iu)(password|passwd|mật\\s*khẩu|api[ _-]?key|access[ _-]?token|refresh[ _-]?token|secret)"
                    + "(\\s*[:=]\\s*)([^\\s,;]+)");
    private static final Pattern BEARER_TOKEN = Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+");
    private static final Pattern JWT = Pattern.compile("\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\b");
    private static final Pattern EMAIL = Pattern.compile(
            "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?84|0)(?:[ .-]?\\d){9,10}(?!\\d)");
    private static final Pattern IDENTIFIER = Pattern.compile("(?<!\\d)\\d{10}(?:-?\\d{3})?(?!\\d)");
    private static final Pattern BANK_OR_CARD = Pattern.compile("(?<!\\d)(?:\\d[ -]?){14,19}(?!\\d)");
    private static final Pattern PERSONAL_DATA = Pattern.compile(
            EMAIL.pattern() + "|" + BANK_OR_CARD.pattern() + "|" + IDENTIFIER.pattern() + "|" + PHONE.pattern(),
            Pattern.CASE_INSENSITIVE);

    public String sanitize(String value) {
        if (value == null || value.isBlank()) return value;

        String sanitized = redactSecrets(value);
        sanitized = EMAIL.matcher(sanitized).replaceAll("[EMAIL]");
        sanitized = PHONE.matcher(sanitized).replaceAll("[PHONE]");
        sanitized = BANK_OR_CARD.matcher(sanitized).replaceAll("[ACCOUNT]");
        return IDENTIFIER.matcher(sanitized).replaceAll("[IDENTIFIER]");
    }

    public ProtectedData protect(String value) {
        if (value == null || value.isBlank()) return new ProtectedData(value, Map.of());
        Map<String, String> originals = new LinkedHashMap<>();
        String prefix = "[VALUE_" + UUID.randomUUID().toString().replace("-", "") + "_";
        Matcher matcher = PERSONAL_DATA.matcher(redactSecrets(value));
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            String token = prefix + (originals.size() + 1) + "]";
            originals.put(token, matcher.group());
            matcher.appendReplacement(result, Matcher.quoteReplacement(token));
        }
        matcher.appendTail(result);
        return new ProtectedData(result.toString(), originals);
    }

    private String redactSecrets(String value) {
        String result = SECRET_ASSIGNMENT.matcher(value).replaceAll("$1$2[REDACTED]");
        result = BEARER_TOKEN.matcher(result).replaceAll("Bearer [REDACTED]");
        return JWT.matcher(result).replaceAll("[TOKEN]");
    }

    public record ProtectedData(String prompt, Map<String, String> originals) {
        public ProtectedData {
            originals = Map.copyOf(originals);
        }

        public String restore(String value) {
            if (value == null) return null;
            String result = value;
            for (Map.Entry<String, String> entry : originals.entrySet()) {
                result = result.replace(entry.getKey(), entry.getValue());
            }
            return result;
        }

        public JsonNode restore(JsonNode value) {
            if (value == null) return null;
            if (value.isTextual()) return TextNode.valueOf(restore(value.textValue()));
            if (value instanceof ObjectNode object) {
                ObjectNode copy = object.deepCopy();
                object.fields().forEachRemaining(entry -> copy.set(entry.getKey(), restore(entry.getValue())));
                return copy;
            }
            if (value instanceof ArrayNode array) {
                ArrayNode copy = array.deepCopy();
                for (int i = 0; i < array.size(); i++) copy.set(i, restore(array.get(i)));
                return copy;
            }
            return value.deepCopy();
        }

        @Override
        public String toString() {
            return "ProtectedData[values=" + originals.size() + "]";
        }
    }
}
