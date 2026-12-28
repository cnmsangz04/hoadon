package vn.hoadon.services.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.hoadon.services.TaxCodeLookupService;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class TaxCodeLookupServiceImpl implements TaxCodeLookupService {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String legacyBaseUrl;

    public TaxCodeLookupServiceImpl(
            ObjectMapper objectMapper,
            @Value("${tax-lookup.legacy-base-url:https://api.vietqr.io/v2/business}") String legacyBaseUrl
    ) {
        this.objectMapper = objectMapper;
        this.legacyBaseUrl = stripTrailingSlash(legacyBaseUrl);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(7))
                .build();
    }

    @Override
    public Taxpayer lookup(String rawTaxCode) {
        String taxCode = normalizeTaxCode(rawTaxCode);
        if (!taxCode.matches("(?:\\d{10}(?:-\\d{3})?|\\d{12})")) {
            throw new LookupException(400, "Mã số thuế phải gồm 10 số, 10 số-3 số chi nhánh hoặc 12 số");
        }

        return lookupLegacy(taxCode);
    }

    private Taxpayer lookupLegacy(String taxCode) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(legacyBaseUrl + "/" + taxCode))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw providerError(response.statusCode(), response.body());
            }

            JsonNode root = objectMapper.readTree(response.body());
            if (!"00".equals(root.path("code").asText())) {
                String message = firstNotBlank(root.path("desc").asText(), "Không tìm thấy mã số thuế " + taxCode);
                throw new LookupException("51".equals(root.path("code").asText()) ? 400 : 404, message);
            }
            JsonNode data = root.path("data");
            String returnedTaxCode = normalizeTaxCode(text(data, "id"));
            if (!taxCode.equals(returnedTaxCode) || text(data, "name").isBlank()) {
                throw new LookupException(502, "Dịch vụ tra cứu trả về thông tin không khớp mã số thuế " + taxCode);
            }
            return new Taxpayer(
                    returnedTaxCode,
                    text(data, "name"),
                    text(data, "address"),
                    text(data, "status"),
                    "",
                    "VietQR"
            );
        } catch (LookupException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LookupException(502, "Tra cứu mã số thuế bị gián đoạn", ex);
        } catch (Exception ex) {
            throw new LookupException(502, "Không thể kết nối dịch vụ tra cứu mã số thuế", ex);
        }
    }

    private LookupException providerError(int providerStatus, String responseBody) {
        int clientStatus = switch (providerStatus) {
            case 400 -> 400;
            case 404 -> 404;
            case 429 -> 429;
            default -> 502;
        };
        return new LookupException(clientStatus, providerMessage(responseBody));
    }

    private String providerMessage(String responseBody) {
        String defaultMessage = "Dịch vụ tra cứu mã số thuế tạm thời không phản hồi";
        try {
            JsonNode json = objectMapper.readTree(responseBody == null ? "{}" : responseBody);
            return firstNotBlank(
                    json.path("message").asText(),
                    json.path("error_description").asText(),
                    json.path("error").path("message").asText(),
                    json.path("desc").asText(),
                    defaultMessage
            );
        } catch (Exception ignored) {
            return defaultMessage;
        }
    }

    private String normalizeTaxCode(String value) {
        String taxCode = trim(value).replaceAll("\\s+", "");
        if (taxCode.matches("\\d{13}")) {
            return taxCode.substring(0, 10) + "-" + taxCode.substring(10);
        }
        return taxCode;
    }

    private static String text(JsonNode node, String field) {
        return node == null ? "" : trim(node.path(field).asText(""));
    }

    private static String firstNotBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value.trim();
        }
        return "";
    }

    private static String stripTrailingSlash(String value) {
        return trim(value).replaceAll("/+$", "");
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
