package vn.hoadon.dto.forminvoice;

import java.time.LocalDateTime;

public class FormInvoiceListItemDto {
    private Long id;
    private String name;
    private String serial;
    private Integer category;
    private Integer documentType;
    private Integer stockIssueType;
    private String categoryLabel;
    private Integer type;
    private String typeLabel;
    private Integer status; // added status
    private Long userId;
    private String username;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }
    public Integer getCategory() { return category; }
    public void setCategory(Integer category) { this.category = category; }
    public Integer getDocumentType() { return documentType; }
    public void setDocumentType(Integer documentType) { this.documentType = documentType; }
    public Integer getStockIssueType() { return stockIssueType; }
    public void setStockIssueType(Integer stockIssueType) { this.stockIssueType = stockIssueType; }
    public String getCategoryLabel() { return categoryLabel; }
    public void setCategoryLabel(String categoryLabel) { this.categoryLabel = categoryLabel; }
    public Integer getType() { return type; }
    public void setType(Integer type) { this.type = type; }
    public String getTypeLabel() { return typeLabel; }
    public void setTypeLabel(String typeLabel) { this.typeLabel = typeLabel; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
