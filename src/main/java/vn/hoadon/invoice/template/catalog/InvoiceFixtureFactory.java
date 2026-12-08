package vn.hoadon.invoice.template.catalog;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import vn.hoadon.entity.*;
import vn.hoadon.util.InvoiceXmlBuilder;
import vn.hoadon.util.ErrorMessageXmlBuilder;
import vn.hoadon.util.RegisterInvoiceXmlBuilder;

import java.time.LocalDate;
import java.util.*;

@Component
public class InvoiceFixtureFactory {
    private final ObjectMapper mapper;
    public InvoiceFixtureFactory(ObjectMapper mapper) { this.mapper = mapper; }

    public String sample(FormInvoiceEntity form, CompanyEntity company, CompanyBankEntity bank, int rows) {
        InvoiceEntity invoice = new InvoiceEntity();
        invoice.setIdAttr("00000000000000000000000000000001");
        boolean stockIssue = Objects.equals(form.getCategory(), 6);
        invoice.setName(stockIssue
                ? (Objects.equals(form.getStockIssueType(), 2) ? "PHIẾU XUẤT KHO HÀNG GỬI BÁN ĐẠI LÝ" : "PHIẾU XUẤT KHO KIÊM VẬN CHUYỂN NỘI BỘ")
                : Objects.equals(form.getCategory(), 2) ? "HÓA ĐƠN BÁN HÀNG" : "HÓA ĐƠN GIÁ TRỊ GIA TĂNG");
        invoice.setNo(1);
        invoice.setDateExport(LocalDate.of(2026, 1, 20));
        invoice.setCurrency("VND");
        invoice.setExchangeRate(1d);
        invoice.setPaymentType((short) 3);
        boolean salesInvoice = Objects.equals(form.getCategory(), 2) || stockIssue;
        invoice.setVatRate(salesInvoice ? null : Short.valueOf((short) 10));
        invoice.setLookupCode("SAMPLE0001");
        invoice.setCodeCqt("MCCQT-MINH-HOA");
        invoice.setAmountInWords("Số tiền bằng chữ dùng để minh họa bố cục hóa đơn.");
        invoice.setDiscountAmount(0d);
        invoice.setCustomer(json(Map.of("name", "Công ty khách hàng minh họa", "taxcode", "0100000000", "address", "Số 10, đường Nguyễn Huệ, Thành phố Hồ Chí Minh", "buyer", "Nguyễn Văn An")));
        if (stockIssue) {
            Map<String, Object> stockInfo = new LinkedHashMap<>();
            stockInfo.put("buyerAddress", "Số 10, đường Nguyễn Huệ, Thành phố Hồ Chí Minh");
            stockInfo.put("receiverName", "Nguyễn Văn An");
            stockInfo.put("senderName", "Trần Văn Cường");
            stockInfo.put("transportName", "Nguyễn Văn Bình");
            stockInfo.put("transportContractNo", "HĐVC-MINH-HỌA");
            stockInfo.put("vehicle", "29C-123.45");
            if (Objects.equals(form.getStockIssueType(), 2)) {
                stockInfo.put("economicContractNo", "HĐKT-MINH-HỌA");
                stockInfo.put("economicContractDate", "2026-01-20");
            } else {
                stockInfo.put("dispatchOrderNo", "LDDN-MINH-HỌA");
            }
            invoice.setOthers(json(stockInfo));
        }
        List<Map<String, Object>> details = new ArrayList<>();
        boolean multiRate = Objects.equals(form.getType(), 2);
        double total = 0d;
        double vatAmount = 0d;
        int[] sampleRates = {5, 10, 8};
        for (int i = 1; i <= rows; i++) {
            int vatRate = salesInvoice ? 0 : (multiRate ? sampleRates[(i - 1) % sampleRates.length] : 10);
            double lineTotal = 100000d;
            double lineVat = salesInvoice ? 0d : lineTotal * vatRate / 100d;
            total += lineTotal;
            vatAmount += lineVat;
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("name", i == 2 ? "Dịch vụ có nội dung mô tả dài để kiểm tra tự xuống dòng, giữ nguyên tiếng Việt và không mất dữ liệu khi phân trang hóa đơn" : "Hàng hóa, dịch vụ minh họa " + i);
            detail.put("unit", "Lần");
            detail.put("num", i);
            detail.put("quantity", 1);
            if (Objects.equals(form.getCategory(), 6) && Objects.equals(form.getStockIssueType(), 1)) {
                detail.put("quantityExport", 1);
                detail.put("quantityImport", 1);
            }
            detail.put("feature", 1);
            detail.put("price", lineTotal);
            detail.put("total", lineTotal);
            detail.put("vatAmount", lineVat);
            detail.put("amount", lineTotal + lineVat);
            detail.put("vatRate", vatRate);
            details.add(detail);
        }
        invoice.setTotal(total);
        invoice.setVatAmount(salesInvoice ? 0d : vatAmount);
        invoice.setAmount(salesInvoice ? total : total + vatAmount);
        invoice.setDetail(json(details));
        if (company == null) {
            company = new CompanyEntity();
            company.setName("CÔNG TY MINH HỌA");
            company.setTaxcode("0100000000");
            company.setAddress("Số 1, đường Trần Hưng Đạo, Hà Nội");
        }
        return InvoiceXmlBuilder.build(invoice, form, company, bank);
    }

    public String sampleErrorNotice(int rows) {
        ErrorMessageEntity notice = new ErrorMessageEntity();
        notice.setIdAttr("TBSS_SAMPLE_001");
        notice.setFormPattern("04/SS-HĐĐT");
        notice.setNotificationType(1);
        notice.setTaxAuthorityCode("00001");
        notice.setTaxAuthorityName("Cơ quan thuế minh họa");
        notice.setTaxCode("0123456789");
        notice.setTaxpayerName("CÔNG TY MINH HỌA");
        notice.setCreatePlace("TP. Hồ Chí Minh");
        notice.setNoticeDate(LocalDate.of(2026, 12, 7));
        List<ErrorMessageInvoiceEntity> lines = new ArrayList<>();
        for (int i = 1; i <= rows; i++) {
            ErrorMessageInvoiceEntity line = new ErrorMessageInvoiceEntity();
            line.setLineNo(i);
            line.setTaxCode(i % 2 == 0 ? "" : "MA-CQT-MINH-HOA");
            line.setFormSymbol(i % 2 == 0 ? "2" : "1");
            line.setSerial(i % 2 == 0 ? "K26TAA" : "C26TAA");
            line.setInvoiceNo(String.format(Locale.ROOT, "%08d", i));
            line.setInvoiceDate(LocalDate.of(2026, 12, Math.min(28, i)));
            line.setInvoiceType(i % 2 == 0 ? 5 : 1);
            line.setReason(i == 2 ? "Giá trị cần kiểm tra & đối chiếu" : "Sai thông tin người mua");
            line.setErrorType(0);
            line.setErrorMessage(notice);
            lines.add(line);
        }
        notice.setInvoices(lines);
        return ErrorMessageXmlBuilder.buildUnsigned(notice);
    }

    public String sampleRegisterInvoice() {
        RegisterInvoiceEntity declaration = new RegisterInvoiceEntity();
        declaration.setIdAttr("TKHAI_SAMPLE_001");
        declaration.setFormPattern("01/ĐKTĐ-HĐĐT");
        declaration.setDeclarationType(1);
        declaration.setDeclarationDate(LocalDate.of(2026, 12, 7));
        declaration.setCreatePlace("Hà Nội");
        declaration.setInvoiceForms(List.of("CMa", "KCMa"));
        declaration.setInvoiceTypes(List.of("HDGTGT", "HDBHang"));
        declaration.setSendMethods(List.of("NNTDBKKhan", "CDLTTDCQT"));
        declaration.setTransferMethods(List.of("CDDu"));
        declaration.setDigitalCertificates(List.of(json(Map.of(
                "orgName", "Tổ chức chứng thực minh họa", "serialNo", "0123456789",
                "fromDate", "2026-01-01T00:00:00", "toDate", "2027-01-01T00:00:00", "sigRegMethod", "1"))));
        declaration.setSolutionProviders(List.of(json(Map.of("name", "Nhà cung cấp giải pháp minh họa", "taxCode", "0100000000", "fromDate", "2026-01-01"))));
        declaration.setTransmitProviders(List.of(json(Map.of("name", "Đơn vị truyền nhận minh họa", "taxCode", "0100000000", "fromDate", "2026-01-01"))));
        declaration.setInvoiceSuspend(List.of(json(Map.of("fromDate", "2026-05-01", "toDate", "2026-05-31", "organName", "Nhà cung cấp minh họa", "organTaxCode", "0100000000"))));
        declaration.setDependentUnits(List.of(json(Map.of("name", "Đơn vị phụ thuộc minh họa", "taxCode", "0100000001", "fromDate", "2026-01-01"))));
        declaration.setAuthorizedLookupUnits(List.of(json(Map.of("name", "Đơn vị được ủy quyền minh họa", "taxCode", "0100000002", "direction", "3", "invoiceFromDate", "2026-01-01", "invoiceToDate", "2026-12-31", "fromDate", "2026-01-01", "toDate", "2026-12-31"))));
        declaration.setIntegratedDocuments(List.of(json(Map.of("invoiceName", "Hóa đơn tích hợp minh họa", "formSymbol", "1", "symbol", "C26TAA", "name", "Tổ chức tích hợp minh họa", "taxCode", "0100000000", "purpose", "Đối soát", "fromDate", "2026-01-01", "toDate", "2026-12-31"))));
        return RegisterInvoiceXmlBuilder.buildUnsigned(declaration, "Nguyễn Văn An", "0900000000", "demo@example.com", "Số 1, Hà Nội", "012345678901", null, "1980-01-01", "1", "00001", "Cơ quan thuế minh họa", "CÔNG TY MINH HỌA", "0100000000", "Hà Nội", null, "VN", "Việt Nam");
    }

    public String sample(int category, int rows) {
        return sample(category, category == 2 ? -1 : category == 6 ? 0 : 1, rows);
    }

    public String sample(int category, int type, int rows) {
        FormInvoiceEntity form = new FormInvoiceEntity();
        form.setCategory(category);
        form.setType(type);
        form.setFormCode(String.valueOf(category));
        if (category == 6) {
            form.setStockIssueType(1);
            form.setSerial("C26NAA");
        } else {
            form.setSerial("C26TAA");
        }
        return sample(form, null, null, rows);
    }

    private String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (Exception ex) { throw new IllegalStateException(ex); }
    }
}
