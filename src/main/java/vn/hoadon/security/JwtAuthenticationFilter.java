package vn.hoadon.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import vn.hoadon.entity.UserEntity;
import vn.hoadon.repositories.CompanyRepository;
import vn.hoadon.repositories.LoginSessionRepository;
import vn.hoadon.services.UserService;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtUtil jwtUtil;
    private final UserService userService;
    private final CompanyRepository companyRepository;
    private final LoginSessionRepository loginSessionRepository;

    public JwtAuthenticationFilter(
            JwtUtil jwtUtil,
            UserService userService,
            CompanyRepository companyRepository,
            LoginSessionRepository loginSessionRepository) {
        this.jwtUtil = jwtUtil;
        this.userService = userService;
        this.companyRepository = companyRepository;
        this.loginSessionRepository = loginSessionRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException {

        String uri = request.getRequestURI();
        String method = request.getMethod();
        String header = request.getHeader("Authorization");

        log.debug("Request URI: {}, Method: {}, Authorization Header Present: {}", uri, method, StringUtils.hasText(header));

        if (!StringUtils.hasText(header)) {
            log.debug("No Authorization header found, skipping JWT filter");
            chain.doFilter(request, response);
            return;
        }

        if (!header.startsWith("Bearer ")) {
            log.warn("Invalid Authorization header format for {} {}", method, uri);
            unauthorized(response, "INVALID_HEADER",
                    "Authorization header must start with Bearer");
            return;
        }

        String token = header.substring(7);
        try {
            String username = jwtUtil.getUsername(token);
            log.debug("Decoded username from JWT: {}", username);

            Optional<UserEntity> userOpt = userService.findByUsername(username);
            if (userOpt.isEmpty()) {
                log.warn("User not found: {}", username);
                unauthorized(response, "USER_NOT_FOUND", "User does not exist");
                return;
            }

            UserEntity user = userOpt.get();
            log.debug("User found: id={}, username={}, status={}", user.getId(), user.getUsername(), user.getStatus());

            if (user.getStatus() == null || user.getStatus() != 1) {
                log.warn("User is disabled or inactive: {}", username);
                unauthorized(response, "USER_DISABLED", "User is inactive or disabled");
                return;
            }

            var userCompany = user.getCompanyId() == null ? Optional.<vn.hoadon.entity.CompanyEntity>empty()
                    : companyRepository.findById(user.getCompanyId());
            if (userCompany.map(company -> Integer.valueOf(-1).equals(company.getStatus())).orElse(false)) {
                forbidden(response, "COMPANY_DISABLED", "Công ty đã bị vô hiệu");
                return;
            }

            if (isBusinessApi(uri)) {
                var company = userCompany;
                if (company.isEmpty() || company.get().getDeletedAt() != null
                        || Integer.valueOf(0).equals(company.get().getStatus())) {
                    forbidden(response, "COMPANY_INACTIVE", "Công ty không còn hoạt động");
                    return;
                }
                if (isPendingCompany(user) && !isAllowedWhenCompanyPending(uri)) {
                    log.warn("Company is pending activation, blocked API access: user={}, uri={}", username, uri);
                    forbidden(response, "COMPANY_PENDING_ACTIVATION", "Công ty đang chờ cơ quan thuế xác nhận");
                    return;
                }
            }

            String sessionId = jwtUtil.getSessionId(token);
            if (StringUtils.hasText(sessionId)) {
                var sessionOpt = loginSessionRepository.findBySessionId(sessionId);
                if (sessionOpt.isEmpty()) {
                    unauthorized(response, "SESSION_NOT_FOUND", "Phiên đăng nhập không tồn tại");
                    return;
                }
                var session = sessionOpt.get();
                if (session.getUserId() == null || !session.getUserId().equals(user.getId())) {
                    unauthorized(response, "SESSION_USER_MISMATCH", "Phiên đăng nhập không khớp người dùng");
                    return;
                }
                if (session.getRevokedAt() != null) {
                    unauthorized(response, "SESSION_REVOKED", "Phiên đăng nhập đã bị đăng xuất");
                    return;
                }
                if (session.getExpiresAt() != null && session.getExpiresAt().isBefore(LocalDateTime.now())) {
                    unauthorized(response, "SESSION_EXPIRED", "Phiên đăng nhập đã hết hạn");
                    return;
                }
                session.setLastSeenAt(LocalDateTime.now());
                loginSessionRepository.save(session);
            }

            List<SimpleGrantedAuthority> authorities = mapAuthorities(user.getRole());
            log.debug("Mapped authorities for user {}: {}", username, authorities);

            Authentication authentication = new UsernamePasswordAuthenticationToken(
                    user,
                    null,
                    authorities
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);
            log.debug("User {} authenticated successfully", username);

        } catch (ExpiredJwtException e) {
            SecurityContextHolder.clearContext();
            log.warn("JWT token expired: {}", e.getMessage());
            unauthorized(response, "TOKEN_EXPIRED", "JWT token has expired");
            return;

        } catch (JwtException e) {
            SecurityContextHolder.clearContext();
            log.warn("Invalid JWT token: {}", e.getMessage());
            unauthorized(response, "INVALID_TOKEN", "JWT token is invalid");
            return;

        } catch (Exception e) {
            SecurityContextHolder.clearContext();
            log.error("Unexpected authentication error", e);
            unauthorized(response, "AUTH_ERROR", "Authentication error");
            return;
        }

        chain.doFilter(request, response);
    }

    private List<SimpleGrantedAuthority> mapAuthorities(Integer role) {
        List<SimpleGrantedAuthority> list = new ArrayList<>();

        if (role == null) {
            list.add(new SimpleGrantedAuthority("ROLE_USER"));
            return list;
        }

        switch (role) {
            case UserRoles.ROOT -> {
                list.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                list.add(new SimpleGrantedAuthority("ROLE_USER"));
            }
            case UserRoles.SYSTEM_ADMIN -> list.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
            case UserRoles.COMPANY_MANAGER, UserRoles.COMPANY_STAFF -> list.add(new SimpleGrantedAuthority("ROLE_USER"));
            default -> list.add(new SimpleGrantedAuthority("ROLE_USER"));
        }

        return list;
    }

    private void unauthorized(HttpServletResponse response,
                              String error,
                              String message) throws IOException {

        log.debug("Responding unauthorized: error={}, message={}", error, message);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("""
            {
              "error": "%s",
              "message": "%s"
            }
            """.formatted(error, message));
    }

    private void forbidden(HttpServletResponse response,
                           String error,
                           String message) throws IOException {

        log.debug("Responding forbidden: error={}, message={}", error, message);
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("""
            {
              "error": "%s",
              "message": "%s"
            }
            """.formatted(error, message));
    }

    private boolean isBusinessApi(String uri) {
        return uri != null && uri.startsWith("/v1/") && !uri.startsWith("/v1/auth/");
    }

    private boolean isAllowedWhenCompanyPending(String uri) {
        return uri != null && (uri.startsWith("/v1/register-invoices")
                || uri.startsWith("/v1/provinces"));
    }

    private boolean isPendingCompany(UserEntity user) {
        Long companyId = user.getCompanyId();
        if (companyId == null) {
            return false;
        }
        return companyRepository.findById(companyId)
                .map(company -> Integer.valueOf(2).equals(company.getStatus()))
                .orElse(false);
    }

}
