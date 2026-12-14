package vn.hoadon.services.impl;

import org.junit.jupiter.api.Test;
import vn.hoadon.config.VnpayProperties;
import vn.hoadon.services.VnpayPaymentService;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class VnpayPaymentServiceImplTest {

    private static final DateTimeFormatter VNPAY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Test
    void formatsPaymentTimeAsGmtPlusSevenEvenWhenServerUsesUtc() {
        LocalDateTime vietnamTime = VnpayPaymentServiceImpl.vnpayLocalTime(
                Instant.parse("2026-12-14T10:37:00Z"));

        assertThat(vietnamTime.format(VNPAY_TIME)).isEqualTo("20261214173700");
    }

    @Test
    void createsPaymentUrlWithFutureExpiryInVietnamTime() {
        VnpayProperties properties = new VnpayProperties();
        properties.setTmnCode("TEST1234");
        properties.setHashSecret("test-secret");
        VnpayPaymentServiceImpl service = new VnpayPaymentServiceImpl(properties);

        LocalDateTime before = VnpayPaymentServiceImpl.vnpayLocalTime(Instant.now());
        String url = service.createPaymentUrl(new VnpayPaymentService.CreatePaymentRequest(
                "test-ref", 10000, "Test payment", "127.0.0.1", "https://example.com/return"))
                .payUrl();
        LocalDateTime after = VnpayPaymentServiceImpl.vnpayLocalTime(Instant.now());

        LocalDateTime created = LocalDateTime.parse(queryParam(url, "vnp_CreateDate"), VNPAY_TIME);
        LocalDateTime expires = LocalDateTime.parse(queryParam(url, "vnp_ExpireDate"), VNPAY_TIME);

        assertThat(created).isBetween(before.minusSeconds(1), after.plusSeconds(1));
        assertThat(expires).isEqualTo(created.plusMinutes(15));
    }

    private String queryParam(String url, String name) {
        return Arrays.stream(URI.create(url).getRawQuery().split("&"))
                .filter(param -> param.startsWith(name + "="))
                .findFirst()
                .orElseThrow()
                .substring(name.length() + 1);
    }
}
