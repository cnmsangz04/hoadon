package vn.hoadon.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;
import vn.hoadon.dto.auth.AuthRequest;
import vn.hoadon.dto.auth.AuthResponse;
import vn.hoadon.entity.CompanyEntity;
import vn.hoadon.entity.CompanyRegistrationRequestEntity;
import vn.hoadon.entity.LoginSessionEntity;
import vn.hoadon.entity.LoginHistoryEntity;
import vn.hoadon.entity.UserEntity;
import vn.hoadon.messaging.MailJobMessage;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.CompanyRegistrationRequestRepository;
import vn.hoadon.repositories.LoginHistoryRepository;
import vn.hoadon.repositories.LoginSessionRepository;
import vn.hoadon.repositories.UserRepository;
import vn.hoadon.security.JwtUtil;
import vn.hoadon.services.CompanyIpSecurityService;
import vn.hoadon.services.CompanyService;
import vn.hoadon.services.MailQueueService;
import vn.hoadon.services.TaxCodeLookupService;
import vn.hoadon.services.UserService;
import vn.hoadon.util.ClientIpUtil;

import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/v1/auth")
public class Auth {

    @Autowired private UserService userService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private UserRepository userRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private CompanyRegistrationRequestRepository companyRegistrationRequestRepository;
    @Autowired private MailQueueService mailQueueService;
    @Autowired private LoginHistoryRepository loginHistoryRepository;
    @Autowired private LoginSessionRepository loginSessionRepository;
    @Autowired private CompanyIpSecurityService companyIpSecurityService;
    @Autowired private TaxCodeLookupService taxCodeLookupService;
    @Autowired private CompanyService companyService;

    @Value("${app.registration.otp-secret}")
    private String registrationOtpSecret;

    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int OTP_MAX_ATTEMPTS = 5;
    private static final int OTP_RESEND_COOLDOWN_SECONDS = 60;
    private static final int OTP_MAX_REQUESTS_PER_HOUR = 10;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest req, HttpServletRequest httpReq) {
        Optional<UserEntity> uOpt = Optional.empty();
        if (req.getUsername() != null && !req.getUsername().isBlank()) {
            uOpt = userService.findByUsername(req.getUsername().trim());
        }
        if (uOpt.isEmpty()) {
            return ResponseEntity.status(401).body("Invalid credentials");
        }

        UserEntity user = uOpt.get();
        if (user.getStatus() == null || user.getStatus() == 0) {
            return ResponseEntity.status(403).body("Account inactive");
        }

        if (user.getCompanyId() == null || companyRepository.findById(user.getCompanyId())
                .map(company -> company.getDeletedAt() != null
                        || Integer.valueOf(0).equals(company.getStatus())
                        || Integer.valueOf(-1).equals(company.getStatus()))
                .orElse(true)) {
            return ResponseEntity.status(403).body("Công ty không còn hoạt động");
        }

        boolean passwordMatch = passwordEncoder.matches(req.getPassword(), user.getPassword());
        if (!passwordMatch) {
            return ResponseEntity.status(401).body("Invalid credentials");
        }

        String ipAddress = ClientIpUtil.resolve(httpReq);
        if (!companyIpSecurityService.isAllowed(user, ipAddress)) {
            return ResponseEntity.status(403).body("IP đăng nhập chưa được phép truy cập");
        }

        String sessionId = UUID.randomUUID().toString().replaceAll("-", "");
        LoginSessionEntity session = createSession(user, httpReq, ipAddress, "USER", sessionId);
        String token = jwtUtil.generateToken(user, sessionId, Boolean.TRUE.equals(req.getRemember()));
        session.setExpiresAt(jwtUtil.getExpiration(token));
        loginSessionRepository.save(session);
        recordLogin(user, httpReq, ipAddress, "USER");
        return ResponseEntity.ok(new AuthResponse(token, "Bearer", user.getId(), user.getRole()));
    }

    @PostMapping("/login-admin")
    public ResponseEntity<?> loginAdmin(@RequestBody AuthRequest req, HttpServletRequest httpReq) {
        Optional<UserEntity> uOpt = Optional.empty();
        if (req.getUsername() != null && !req.getUsername().isBlank()) {
            uOpt = userService.findByUsername(req.getUsername().trim());
        }
        if (uOpt.isEmpty()) {
            return ResponseEntity.status(401).body("Invalid credentials");
        }

        UserEntity user = uOpt.get();
        if (user.getStatus() == null || user.getStatus() == 0) {
            return ResponseEntity.status(403).body("Account inactive");
        }

        if (user.getCompanyId() == null || companyRepository.findById(user.getCompanyId())
                .map(company -> company.getDeletedAt() != null
                        || Integer.valueOf(0).equals(company.getStatus())
                        || Integer.valueOf(-1).equals(company.getStatus()))
                .orElse(true)) {
            return ResponseEntity.status(403).body("Công ty không còn hoạt động");
        }

        if (!user.canAccessAdminArea()) {
            return ResponseEntity.status(403).body("Tài khoản không có quyền vào khu Quản trị");
        }

        if (user.getAdminPassword() == null || user.getAdminPassword().isEmpty()) {
            return ResponseEntity.status(403).body("Tài khoản chưa được cấu hình mật khẩu quản trị");
        }

        boolean adminPasswordMatch = passwordEncoder.matches(req.getPassword(), user.getAdminPassword());
        if (!adminPasswordMatch) {
            return ResponseEntity.status(401).body("Thông tin đăng nhập quản trị không hợp lệ");
        }

        String ipAddress = ClientIpUtil.resolve(httpReq);
        if (!companyIpSecurityService.isAllowed(user, ipAddress)) {
            return ResponseEntity.status(403).body("IP đăng nhập chưa được phép truy cập");
        }

        String sessionId = UUID.randomUUID().toString().replaceAll("-", "");
        LoginSessionEntity session = createSession(user, httpReq, ipAddress, "ADMIN", sessionId);
        String token = jwtUtil.generateToken(user, sessionId, Boolean.TRUE.equals(req.getRemember()));
        session.setExpiresAt(jwtUtil.getExpiration(token));
        loginSessionRepository.save(session);
        recordLogin(user, httpReq, ipAddress, "ADMIN");
        return ResponseEntity.ok(new AuthResponse(token, "Bearer", user.getId(), user.getRole()));
    }

    @PostMapping("/forgot")
    public ResponseEntity<?> forgot(@RequestBody ForgotRequest req, HttpServletRequest httpReq) {
        if (req == null || req.getUsername() == null || req.getEmail() == null) {
            return ResponseEntity.badRequest().body("Thiếu thông tin yêu cầu");
        }

        String username = req.getUsername().trim();
        String email = req.getEmail().trim();
        Optional<UserEntity> uOpt = userRepository.findByUsername(username);
        if (uOpt.isEmpty()) {
            return ResponseEntity.status(404).body("Tài khoản không tồn tại");
        }

        UserEntity user = uOpt.get();
        String userEmail = user.getEmail() != null ? user.getEmail().trim() : null;
        if (userEmail == null || !userEmail.equalsIgnoreCase(email)) {
            return ResponseEntity.status(400).body("Email không khớp với email của tài khoản");
        }

        String token = UUID.randomUUID().toString().replaceAll("-", "");
        user.setForgetToken(token);
        user.setTimeReset(LocalDateTime.now().plusMinutes(5));
        userRepository.save(user);

        String resetLink = buildResetLink(token);
        boolean mailOk = enqueueResetPasswordMail(user, resetLink);
        return ResponseEntity.ok(new ForgotResponse(token, mailOk));
    }

    @PostMapping("/register")
    @Transactional
    public ResponseEntity<?> register(@RequestBody RegisterRequest req, HttpServletRequest httpReq) {
        if (req == null || isBlank(req.getCompanyName()) || isBlank(req.getTaxcode())
                || isBlank(req.getAddress()) || isBlank(req.getEmail())) {
            return ResponseEntity.badRequest().body("Vui lòng nhập đầy đủ thông tin đăng ký");
        }

        String email = req.getEmail().trim().toLowerCase();
        String taxcode = normalizeTaxcode(req.getTaxcode());

        if (companyRepository.existsByTaxcodeAndStatusIn(taxcode, java.util.List.of(0, 1))) {
            return ResponseEntity.status(400).body("Mã số thuế đã được sử dụng");
        }
        if (companyRegistrationRequestRepository
                .findFirstByTaxcodeAndEmailAndStatusOrderByIdDesc(taxcode, email, 0).isPresent()) {
            return ResponseEntity.badRequest().body("Thông tin đã đăng ký trước đó");
        }
        if (companyRegistrationRequestRepository
                .findFirstByTaxcodeAndEmailAndStatusOrderByIdDesc(taxcode, email, 2).isPresent()) {
            return ResponseEntity.badRequest().body("Thông tin đăng ký không hợp lệ.");
        }
        CompanyRegistrationRequestEntity request = new CompanyRegistrationRequestEntity();
        request.setStatus(0);
        request.setChallengeId(UUID.randomUUID().toString().replace("-", ""));

        request.setCompanyName(req.getCompanyName().trim());
        request.setTaxcode(taxcode);
        request.setAddress(req.getAddress().trim());
        request.setEmail(email);
        request.setPhone(trimToNull(req.getPhone()));
        request.setContactName(trimToNull(req.getContactName()));
        request.setStatus(0);
        request.setCompanyId(null);
        request.setEmailVerifiedAt(null);
        issueOtp(request, httpReq);
        request = companyRegistrationRequestRepository.save(request);

        Map<String, Object> resp = new HashMap<>();
        resp.put("message", "Đã tiếp nhận thông tin. Mã xác thực đã được đưa vào hàng đợi gửi email.");
        resp.put("requestId", request.getChallengeId());
        resp.put("expiresAt", request.getOtpExpiresAt());
        resp.put("resendAvailableAt", request.getResendAvailableAt());
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/register/verify-otp")
    @Transactional
    public ResponseEntity<?> verifyRegistrationOtp(@RequestBody VerifyOtpRequest req) {
        if (req == null || isBlank(req.getRequestId()) || isBlank(req.getOtp())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Thiếu mã xác thực hoặc phiên đăng ký"));
        }
        CompanyRegistrationRequestEntity request = companyRegistrationRequestRepository
                .lockByChallengeId(req.getRequestId().trim()).orElse(null);
        if (request == null) return ResponseEntity.status(404).body(Map.of("message", "Phiên đăng ký không tồn tại"));
        if (Integer.valueOf(1).equals(request.getStatus())) {
            return ResponseEntity.ok(Map.of("message", "Tài khoản đã được tạo", "companyId", request.getCompanyId()));
        }
        LocalDateTime now = LocalDateTime.now();
        if (!Integer.valueOf(0).equals(request.getStatus()) || request.getOtpExpiresAt() == null
                || request.getOtpExpiresAt().isBefore(now) || request.getOtpHash() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Mã xác thực đã hết hạn, vui lòng gửi lại mã mới"));
        }
        int attempts = request.getOtpAttempts() != null ? request.getOtpAttempts() : 0;
        if (attempts >= OTP_MAX_ATTEMPTS) {
            return ResponseEntity.status(429).body(Map.of("message", "Bạn đã nhập sai quá số lần cho phép"));
        }
        String expected = otpHash(req.getOtp().trim(), request);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), request.getOtpHash().getBytes(StandardCharsets.UTF_8))) {
            request.setOtpAttempts(attempts + 1);
            companyRegistrationRequestRepository.saveAndFlush(request);
            return ResponseEntity.badRequest().body(Map.of("message", "Mã xác thực không đúng"));
        }

        CompanyService.RegistrationCompletion completion = companyService.completeRegistration(request, now);
        return ResponseEntity.ok(Map.of(
                "message", "Xác thực thành công. Tài khoản quản trị đã được tạo.",
                "companyId", completion.company().getId(),
                "username", completion.username() == null ? "" : completion.username()
        ));
    }

    @PostMapping("/register/resend-otp")
    @Transactional
    public ResponseEntity<?> resendRegistrationOtp(@RequestBody ResendOtpRequest req, HttpServletRequest httpReq) {
        if (req == null || isBlank(req.getRequestId())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Thiếu phiên đăng ký"));
        }
        CompanyRegistrationRequestEntity request = companyRegistrationRequestRepository
                .lockByChallengeId(req.getRequestId().trim()).orElse(null);
        if (request == null) return ResponseEntity.status(404).body(Map.of("message", "Phiên đăng ký không tồn tại"));
        if (Integer.valueOf(1).equals(request.getStatus())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Tài khoản đã được tạo"));
        }
        LocalDateTime now = LocalDateTime.now();
        if (request.getResendAvailableAt() != null && request.getResendAvailableAt().isAfter(now)) {
            return ResponseEntity.status(429).body(Map.of("message", "Vui lòng chờ trước khi gửi lại mã", "resendAvailableAt", request.getResendAvailableAt()));
        }
        if (request.getOtpAttempts() != null && request.getOtpAttempts() >= OTP_MAX_ATTEMPTS) {
            return ResponseEntity.status(429).body(Map.of("message", "Phiên đăng ký đã vượt quá số lần nhập mã; vui lòng đăng ký lại"));
        }
        issueOtp(request, httpReq);
        companyRegistrationRequestRepository.save(request);
        return ResponseEntity.ok(registerResponse(request));
    }

    private Map<String, Object> registerResponse(CompanyRegistrationRequestEntity request) {
        Map<String, Object> response = new HashMap<>();
        response.put("message", "Mã xác thực đã được đưa vào hàng đợi gửi email");
        response.put("requestId", request.getChallengeId());
        response.put("expiresAt", request.getOtpExpiresAt());
        response.put("resendAvailableAt", request.getResendAvailableAt());
        return response;
    }

    private void issueOtp(CompanyRegistrationRequestEntity request, HttpServletRequest httpReq) {
        if (registrationOtpSecret == null || registrationOtpSecret.isBlank()) {
            throw new IllegalStateException("APP_REGISTRATION_OTP_SECRET chưa được cấu hình");
        }
        if (registrationOtpSecret.length() < 32) {
            throw new IllegalStateException("APP_REGISTRATION_OTP_SECRET phải có ít nhất 32 ký tự");
        }
        LocalDateTime now = LocalDateTime.now();
        String requestIp = ClientIpUtil.resolve(httpReq);
        if (requestIp != null && !requestIp.isBlank()
                && companyRegistrationRequestRepository.countByLastRequestIpAndOtpSentAtAfter(
                requestIp, now.minusHours(1)) >= OTP_MAX_REQUESTS_PER_HOUR * 2L) {
            throw new IllegalStateException("Địa chỉ IP đã yêu cầu quá nhiều mã xác thực trong một giờ");
        }
        if (request.getOtpWindowStartedAt() == null
                || request.getOtpWindowStartedAt().plusHours(1).isBefore(now)) {
            request.setOtpWindowStartedAt(now);
            request.setOtpRequestCount(0);
        }
        int requestCount = request.getOtpRequestCount() == null ? 0 : request.getOtpRequestCount();
        if (requestCount >= OTP_MAX_REQUESTS_PER_HOUR) {
            throw new IllegalStateException("Phiên đăng ký đã yêu cầu quá nhiều mã xác thực trong một giờ");
        }
        request.setOtpRequestCount(requestCount + 1);
        String otp = String.format("%06d", new java.security.SecureRandom().nextInt(1_000_000));
        int generation = request.getOtpGeneration() == null ? 1 : request.getOtpGeneration() + 1;
        request.setOtpGeneration(generation);
        request.setOtpHash(otpHash(otp, request));
        request.setOtpSentAt(now);
        request.setOtpExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
        request.setResendAvailableAt(now.plusSeconds(OTP_RESEND_COOLDOWN_SECONDS));
        request.setLastRequestIp(requestIp);

        Map<String, String> variables = new HashMap<>();
        variables.put("NAME", request.getCompanyName());
        variables.put("OTP", otp);
        variables.put("EXPIRE_MINUTES", String.valueOf(OTP_EXPIRY_MINUTES));
        variables.put("REQUEST_ID", request.getChallengeId());
        variables.put("OTP_GENERATION", String.valueOf(generation));
        MailJobMessage message = new MailJobMessage("REGISTER_OTP_MAIL", 1L,
                request.getEmail(), request.getCompanyName(), variables);
        mailQueueService.enqueue(message);
    }

    private String otpHash(String otp, CompanyRegistrationRequestEntity request) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(registrationOtpSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String data = request.getChallengeId() + "|" + request.getEmail().trim().toLowerCase()
                    + "|REGISTER_EMAIL|" + (request.getOtpGeneration() == null ? 0 : request.getOtpGeneration()) + "|" + otp;
            return java.util.HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Không thể tạo mã xác thực", e);
        }
    }

    private String normalizeTaxcode(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", "").toUpperCase();
    }

    @GetMapping("/tax-code-lookup/{taxCode}")
    public ResponseEntity<?> lookupTaxCode(@PathVariable String taxCode) {
        try {
            return ResponseEntity.ok(taxCodeLookupService.lookup(taxCode));
        } catch (TaxCodeLookupService.LookupException ex) {
            HttpStatus status = HttpStatus.resolve(ex.getStatus());
            return ResponseEntity.status(status != null ? status : HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/forgot/resend")
    public ResponseEntity<?> resend(@RequestBody ResendRequest req, HttpServletRequest httpReq) {
        final String initialToken = req != null ? req.getRequestId() : null;
        String token = initialToken;
        UserEntity user = null;

        if (initialToken != null && !initialToken.isBlank()) {
            user = userRepository.findAll().stream()
                    .filter(u -> initialToken.equals(u.getForgetToken()))
                    .findFirst()
                    .orElse(null);
        }

        if (user == null) {
            if (req == null || req.getUsername() == null || req.getEmail() == null) {
                return ResponseEntity.badRequest().body("Thiếu thông tin yêu cầu");
            }

            Optional<UserEntity> uOpt = userRepository.findByUsername(req.getUsername().trim());
            if (uOpt.isEmpty()) {
                return ResponseEntity.status(404).body("Tài khoản không tồn tại");
            }

            user = uOpt.get();
            String userEmail = user.getEmail() != null ? user.getEmail().trim() : null;
            if (userEmail == null || !userEmail.equalsIgnoreCase(req.getEmail().trim())) {
                return ResponseEntity.status(400).body("Email không khớp với email của tài khoản");
            }

            if (user.getForgetToken() == null || user.getTimeReset() == null
                    || user.getTimeReset().isBefore(LocalDateTime.now())) {
                token = UUID.randomUUID().toString().replaceAll("-", "");
                user.setForgetToken(token);
                user.setTimeReset(LocalDateTime.now().plusMinutes(5));
                userRepository.save(user);
            } else {
                token = user.getForgetToken();
            }
        }

        String resetLink = buildResetLink(token);
        boolean mailOk = enqueueResetPasswordMail(user, resetLink);
        return ResponseEntity.ok(new ForgotResponse(token, mailOk));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest req) {
        if (req == null || req.getToken() == null || req.getPassword() == null) {
            return ResponseEntity.badRequest().body("Thiếu thông tin yêu cầu");
        }

        String token = req.getToken().trim();
        UserEntity user = userRepository.findAll().stream()
                .filter(u -> token.equals(u.getForgetToken()))
                .findFirst()
                .orElse(null);
        if (user == null) {
            return ResponseEntity.status(404).body("Token không hợp lệ");
        }
        if (user.getTimeReset() == null || user.getTimeReset().isBefore(LocalDateTime.now())) {
            return ResponseEntity.status(400).body("Token đã hết hạn");
        }

        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setForgetToken(null);
        user.setTimeReset(null);
        userRepository.save(user);
        return ResponseEntity.ok("Cập nhật mật khẩu thành công");
    }

    private String buildResetLink(String token) {
        return frontendUrl.trim().replaceAll("/+$", "") + "/auth/reset-password/" + token;
    }

    private boolean enqueueResetPasswordMail(UserEntity user, String resetLink) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return false;
        }

        try {
            CompanyEntity company = user.getCompanyId() != null
                    ? companyRepository.findById(user.getCompanyId()).orElse(null)
                    : null;
            String name = user.getName() != null && !user.getName().isBlank()
                    ? user.getName()
                    : user.getUsername();

            Map<String, String> vars = new HashMap<>();
            vars.put("SUBJECT", "Đặt lại mật khẩu");
            vars.put("NAME", name != null ? name : "");
            vars.put("USERNAME", user.getUsername() != null ? user.getUsername() : "");
            vars.put("EMAIL", user.getEmail());
            vars.put("LINK", resetLink != null ? resetLink : "");
            vars.put("COMPANY", company != null && company.getName() != null ? company.getName() : "");
            vars.put("COM_NAME", vars.get("COMPANY"));

            MailJobMessage msg = new MailJobMessage();
            msg.setTemplateKey("RESET_PASSWORD_MAIL");
            msg.setCompanyId(user.getCompanyId());
            msg.setToEmail(user.getEmail().trim());
            msg.setToName(name);
            msg.setVariables(vars);
            mailQueueService.enqueue(msg);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void recordLogin(UserEntity user, HttpServletRequest request, String ipAddress, String loginType) {
        try {
            LoginHistoryEntity entity = new LoginHistoryEntity();
            entity.setCompanyId(user.getCompanyId());
            entity.setUserId(user.getId());
            entity.setUsername(user.getUsername());
            entity.setIpAddress(ipAddress);
            entity.setUserAgent(request != null ? request.getHeader("User-Agent") : null);
            entity.setLoginType(loginType);
            entity.setLoginAt(LocalDateTime.now());
            loginHistoryRepository.save(entity);
        } catch (Exception ignored) {
            // Không để lỗi ghi lịch sử làm gián đoạn đăng nhập.
        }
    }

    private LoginSessionEntity createSession(
            UserEntity user,
            HttpServletRequest request,
            String ipAddress,
            String loginType,
            String sessionId) {
        LoginSessionEntity session = new LoginSessionEntity();
        session.setSessionId(sessionId);
        session.setUserId(user.getId());
        session.setCompanyId(user.getCompanyId());
        session.setUsername(user.getUsername());
        session.setLoginType(loginType);
        session.setIpAddress(ipAddress);
        session.setUserAgent(request != null ? request.getHeader("User-Agent") : null);
        session.setIssuedAt(LocalDateTime.now());
        session.setLastSeenAt(LocalDateTime.now());
        return loginSessionRepository.save(session);
    }

    public static class ForgotRequest {
        private String username;
        private String email;
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
    }

    public static class ResendRequest {
        private String requestId;
        private String username;
        private String email;
        public String getRequestId() { return requestId; }
        public void setRequestId(String requestId) { this.requestId = requestId; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
    }

    public static class VerifyOtpRequest {
        private String requestId;
        private String otp;
        public String getRequestId() { return requestId; }
        public void setRequestId(String requestId) { this.requestId = requestId; }
        public String getOtp() { return otp; }
        public void setOtp(String otp) { this.otp = otp; }
    }

    public static class ResendOtpRequest {
        private String requestId;
        public String getRequestId() { return requestId; }
        public void setRequestId(String requestId) { this.requestId = requestId; }
    }

    public static class ResetPasswordRequest {
        private String token;
        private String password;
        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }

    public static class RegisterRequest {
        private String companyName;
        private String taxcode;
        private String address;
        private String email;
        private String phone;
        private String contactName;
        private String username;
        private String password;

        public String getCompanyName() { return companyName; }
        public void setCompanyName(String companyName) { this.companyName = companyName; }
        public String getTaxcode() { return taxcode; }
        public void setTaxcode(String taxcode) { this.taxcode = taxcode; }
        public String getAddress() { return address; }
        public void setAddress(String address) { this.address = address; }
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getPhone() { return phone; }
        public void setPhone(String phone) { this.phone = phone; }
        public String getContactName() { return contactName; }
        public void setContactName(String contactName) { this.contactName = contactName; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }

    public static class ForgotResponse {
        private String requestId;
        private boolean mailSent;
        public ForgotResponse(String requestId, boolean mailSent) {
            this.requestId = requestId;
            this.mailSent = mailSent;
        }
        public String getRequestId() { return requestId; }
        public boolean isMailSent() { return mailSent; }
    }
}
