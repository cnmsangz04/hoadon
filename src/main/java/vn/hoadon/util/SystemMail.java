package vn.hoadon.util;

import java.util.Set;

public final class SystemMail {

    public static final long COMPANY_ID = 1L;

    private static final Set<String> COMPANY_ONE_KEYS = Set.of(
            "ISSUE_INVOICE_MAIL",
            "ACCOUNT_INFO_MAIL",
            "LOGIN_INFO_MAIL",
            "REGISTER_OTP_MAIL",
            "RESET_PASSWORD_MAIL",
            "BUY_INVOICE_MAIL",
            "DAILY_INVOICE_REPORT_MAIL"
    );

    private SystemMail() {
    }

    public static boolean usesCompanyOne(String templateKey) {
        return templateKey != null && COMPANY_ONE_KEYS.contains(templateKey);
    }

    public static boolean containsCredentials(String templateKey) {
        return "REGISTER_OTP_MAIL".equals(templateKey)
                || "LOGIN_INFO_MAIL".equals(templateKey)
                || "RESET_PASSWORD_MAIL".equals(templateKey)
                || "ACCOUNT_INFO_MAIL".equals(templateKey);
    }

    public static Long resolveCompanyId(String templateKey, Long fallbackCompanyId) {
        return usesCompanyOne(templateKey) ? COMPANY_ID : fallbackCompanyId;
    }
}
