package vn.hoadon.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "form_invoices")
public class FormInvoiceEntity {
    @Column(name = "template_id")
    private Long templateId;

    @Column(name = "template_version_id")
    private Long templateVersionId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id")
    private Long companyId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "name", columnDefinition = "NVARCHAR(255)")
    private String name;

    @Column(name = "serial", columnDefinition = "NVARCHAR(50)")
    private String serial;

    @Column(name = "form_code", columnDefinition = "NVARCHAR(50)")
    private String formCode;

    @Column(name = "photo")
    private String photo;

    @Column(name = "system", columnDefinition = "tinyint")
    private Integer system; // 0: company/customer, 1: system

    @Column(name = "document_type", nullable = false)
    private Integer documentType = 0; // 0: invoice/stock issue, 1: error notice

    @Column(name = "type", columnDefinition = "smallint")
    private Integer type; // -1: sales invoice tax included, 0: no tax rate (stock issue), 1: one rate, 2: multi rate

    @Column(name = "category", columnDefinition = "tinyint")
    private Integer category; // 1: VAT, 2: Sales, 6: stock issue

    @Column(name = "stock_issue_type", columnDefinition = "tinyint")
    private Integer stockIssueType; // 1: internal transport, 2: consignment

    @Column(name = "status", columnDefinition = "tinyint")
    private Integer status; // generic status

    @Column(name = "have_code", columnDefinition = "smallint")
    private Integer haveCode; // 0/1 per UI selection (K->0, C->1)

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // getters/setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }
    public String getFormCode() { return formCode; }
    public void setFormCode(String formCode) { this.formCode = formCode; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getPhoto() { return photo; }
    public void setPhoto(String photo) { this.photo = photo; }
    public Integer getSystem() { return system; }
    public void setSystem(Integer system) { this.system = system; }
    public Integer getDocumentType() { return documentType; }
    public void setDocumentType(Integer documentType) { this.documentType = documentType; }
    public Integer getType() { return type; }
    public void setType(Integer type) { this.type = type; }
    public Integer getCategory() { return category; }
    public void setCategory(Integer category) { this.category = category; }
    public Integer getStockIssueType() { return stockIssueType; }
    public void setStockIssueType(Integer stockIssueType) { this.stockIssueType = stockIssueType; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getHaveCode() { return haveCode; }
    public void setHaveCode(Integer haveCode) { this.haveCode = haveCode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public Long getTemplateVersionId() { return templateVersionId; }
    public void setTemplateVersionId(Long templateVersionId) { this.templateVersionId = templateVersionId; }
}
