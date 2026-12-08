package vn.hoadon.invoice.template.service;

public final class TemplateDocumentType {
    public static final int INVOICE = 0;
    public static final int ERROR_NOTICE = 1;
    public static final int REGISTER_INVOICE = 2;

    private TemplateDocumentType() {
    }

    public static int require(Integer value) {
        int type = value == null ? INVOICE : value;
        if (type != INVOICE && type != ERROR_NOTICE && type != REGISTER_INVOICE) {
            throw new IllegalArgumentException("Loại chứng từ không hợp lệ");
        }
        return type;
    }

    public static String root(int type) {
        return switch (require(type)) {
            case ERROR_NOTICE -> "/TBao";
            case REGISTER_INVOICE -> "/TKhai";
            default -> "/HDon";
        };
    }

    public static boolean isErrorNotice(Integer value) {
        return Integer.valueOf(ERROR_NOTICE).equals(value);
    }

    public static boolean isRegisterInvoice(Integer value) {
        return Integer.valueOf(REGISTER_INVOICE).equals(value);
    }
}
