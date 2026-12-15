package vn.hoadon.services.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.hoadon.services.TaxCodeLookupService.LookupException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaxCodeLookupServiceImplTest {

    private HttpServer server;
    private final ObjectMapper mapper = new ObjectMapper();
    private boolean sample = true;
    private String cassoTaxCodeOverride;
    private String vietQrTaxCodeOverride;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/oauth/token", exchange -> reply(exchange, "{\"access_token\":\"test-token\"}"));
        server.createContext("/idkit/v1/business/", exchange -> {
            String requested = exchange.getRequestURI().getPath().replace("/idkit/v1/business/", "");
            String returned = cassoTaxCodeOverride == null ? requested : cassoTaxCodeOverride;
            reply(exchange, mapper.writeValueAsString(new CassoResponse(
                    new Company(returned, "Tên doanh nghiệp mẫu"), sample)));
        });
        server.createContext("/idkit/v1/household/", exchange -> reply(exchange,
                "{\"isSample\":true,\"household\":{\"taxCode\":\"123456789012\",\"name\":\"Hộ mẫu\"}}"));
        server.createContext("/v2/business/", exchange -> {
            String requested = exchange.getRequestURI().getPath().replace("/v2/business/", "");
            String returned = vietQrTaxCodeOverride == null ? requested : vietQrTaxCodeOverride;
            String name = switch (requested) {
                case "0101248141" -> "CÔNG TY CỔ PHẦN FPT";
                case "0302431595" -> "CÔNG TY TNHH P.A VIỆT NAM";
                default -> "Doanh nghiệp khác";
            };
            reply(exchange, mapper.writeValueAsString(new VietQrResponse("00", new LegacyCompany(returned, name))));
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void replacesCassoSampleWithMatchingBusinessLookup() {
        TaxCodeLookupServiceImpl service = service("trial-id", "trial-secret");

        assertEquals("CÔNG TY CỔ PHẦN FPT", service.lookup("0101248141").name());
        assertEquals("CÔNG TY TNHH P.A VIỆT NAM", service.lookup("0302431595").name());
        assertEquals("VietQR", service.lookup("0101248141").source());
    }

    @Test
    void acceptsMatchingVerifiedCassoResponse() {
        sample = false;
        var taxpayer = service("real-id", "real-secret").lookup("0101248141");
        assertEquals("Tên doanh nghiệp mẫu", taxpayer.name());
        assertEquals("Casso IDKit", taxpayer.source());
    }

    @Test
    void rejectsSampleHouseholdWithoutVerifiedProvider() {
        LookupException error = assertThrows(LookupException.class,
                () -> service("trial-id", "trial-secret").lookup("123456789012"));
        assertEquals(503, error.getStatus());
    }

    @Test
    void rejectsMismatchedCassoTaxCode() {
        sample = false;
        cassoTaxCodeOverride = "0000000000";
        LookupException error = assertThrows(LookupException.class,
                () -> service("real-id", "real-secret").lookup("0101248141"));
        assertEquals(502, error.getStatus());
    }

    @Test
    void rejectsMismatchedVietQrTaxCode() {
        vietQrTaxCodeOverride = "0000000000";
        LookupException error = assertThrows(LookupException.class,
                () -> service("", "").lookup("0101248141"));
        assertEquals(502, error.getStatus());
    }

    private TaxCodeLookupServiceImpl service(String appId, String appSecret) {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new TaxCodeLookupServiceImpl(mapper, appId, appSecret, base, base + "/v2/business");
    }

    private static void reply(HttpExchange exchange, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var body = exchange.getResponseBody()) {
            body.write(bytes);
        }
    }

    private record CassoResponse(Company business, boolean isSample) {}
    private record Company(String taxCode, String name) {}
    private record VietQrResponse(String code, LegacyCompany data) {}
    private record LegacyCompany(String id, String name) {}
}
