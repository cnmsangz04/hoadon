package vn.hoadon.ai.provider;

public class AiProviderException extends RuntimeException {
    private final String code;

    public AiProviderException(String code, String message) {
        this(code, message, null);
    }

    public AiProviderException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() { return code; }
}
