package vn.hoadon.dto.profile;

import java.time.LocalDate;

public class ProfileDTO {
    public Long companyId;
    public String taxCode;
    public String companyName;
    public String companyBusiness;
    public String companyAddress;
    public String companyLogo;
    public String companyFavicon;

    public String representName;
    public Integer representGender;
    public LocalDate representDateBirth;
    public String representCitizenIdent;
    public String representPassPort;
    public String representNationalityCode;
    public String representNationalityName;
    public String representPhone;
    public String representMail;

    public String invoiceEmail;
    public String invoiceEmailCc;
    public String invoiceEmailBcc;
    public String invoicePhone;
    public String invoiceFax;
    public String invoiceWebsite;

    public String contactName;
    public String contactMail;
    public String contactPhone;
    public String contactAddress;

    public String bankName; // display name
    public String bankAbbreviation; // code used by select
    public String bankNo;
    public String bankAddress;
    public String bankBrand;
    public String bankNameCustom;
    public String bankSeparatorCharacter;

    public Integer taxAuthorityCity;
    public Integer taxAuthorityName;

    public String bladeTaxAuthorityCity;
    public String bladeTaxAuthorityName;
}
