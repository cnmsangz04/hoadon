package vn.hoadon.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "company_registration_requests")
public class CompanyRegistrationRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_name", nullable = false, columnDefinition = "NVARCHAR(255)")
    private String companyName;

    @Column(nullable = false, columnDefinition = "NVARCHAR(255)")
    private String taxcode;

    @Column(nullable = false, columnDefinition = "NVARCHAR(255)")
    private String address;

    @Column(nullable = false, columnDefinition = "NVARCHAR(255)")
    private String email;

    @Column(columnDefinition = "NVARCHAR(50)")
    private String phone;

    @Column(name = "contact_name", columnDefinition = "NVARCHAR(255)")
    private String contactName;

    @Column(name = "company_id")
    private Long companyId;

    /** 0 = chờ xác thực email, 1 = đã tạo tài khoản, 2 = bị từ chối, 3 = được chấp nhận */
    @Column(nullable = false)
    private Integer status = 0;

    @Column(name = "challenge_id", length = 64, unique = true)
    private String challengeId;

    @Column(name = "otp_hash", length = 128)
    private String otpHash;

    @Column(name = "otp_generation")
    private Integer otpGeneration = 0;

    @Column(name = "otp_attempts", nullable = false)
    private Integer otpAttempts = 0;

    @Column(name = "otp_request_count", nullable = false)
    private Integer otpRequestCount = 0;

    @Column(name = "otp_window_started_at")
    private LocalDateTime otpWindowStartedAt;

    @Column(name = "otp_expires_at")
    private LocalDateTime otpExpiresAt;

    @Column(name = "resend_available_at")
    private LocalDateTime resendAvailableAt;

    @Column(name = "otp_sent_at")
    private LocalDateTime otpSentAt;

    @Column(name = "email_verified_at")
    private LocalDateTime emailVerifiedAt;

    @Column(name = "last_request_ip", length = 64)
    private String lastRequestIp;

    @Column(columnDefinition = "NVARCHAR(MAX)")
    private String note;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "reviewed_by_id")
    private Long reviewedById;

    @Column(name = "reviewed_by_name", columnDefinition = "NVARCHAR(255)")
    private String reviewedByName;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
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
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public String getChallengeId() { return challengeId; }
    public void setChallengeId(String challengeId) { this.challengeId = challengeId; }
    public String getOtpHash() { return otpHash; }
    public void setOtpHash(String otpHash) { this.otpHash = otpHash; }
    public Integer getOtpGeneration() { return otpGeneration; }
    public void setOtpGeneration(Integer otpGeneration) { this.otpGeneration = otpGeneration; }
    public Integer getOtpAttempts() { return otpAttempts; }
    public void setOtpAttempts(Integer otpAttempts) { this.otpAttempts = otpAttempts; }
    public Integer getOtpRequestCount() { return otpRequestCount; }
    public void setOtpRequestCount(Integer otpRequestCount) { this.otpRequestCount = otpRequestCount; }
    public LocalDateTime getOtpWindowStartedAt() { return otpWindowStartedAt; }
    public void setOtpWindowStartedAt(LocalDateTime otpWindowStartedAt) { this.otpWindowStartedAt = otpWindowStartedAt; }
    public LocalDateTime getOtpExpiresAt() { return otpExpiresAt; }
    public void setOtpExpiresAt(LocalDateTime otpExpiresAt) { this.otpExpiresAt = otpExpiresAt; }
    public LocalDateTime getResendAvailableAt() { return resendAvailableAt; }
    public void setResendAvailableAt(LocalDateTime resendAvailableAt) { this.resendAvailableAt = resendAvailableAt; }
    public LocalDateTime getOtpSentAt() { return otpSentAt; }
    public void setOtpSentAt(LocalDateTime otpSentAt) { this.otpSentAt = otpSentAt; }
    public LocalDateTime getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(LocalDateTime emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public String getLastRequestIp() { return lastRequestIp; }
    public void setLastRequestIp(String lastRequestIp) { this.lastRequestIp = lastRequestIp; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public Long getReviewedById() { return reviewedById; }
    public void setReviewedById(Long reviewedById) { this.reviewedById = reviewedById; }
    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String reviewedByName) { this.reviewedByName = reviewedByName; }
}
