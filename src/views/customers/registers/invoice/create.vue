<template>
  <div class="container-fluid py-3 register-invoice-create">
    <!-- Tiêu đề -->
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
      <div class="d-flex align-items-center">
        <h4 class="mb-0 font-weight-bold">{{ $t('registerInvoice.title') }}</h4>
        <b-badge class="ml-2" variant="light">{{ isCopyMode ? $t('registerInvoice.copyBadge') : (frmData.action === 'update' ? $t('registerInvoice.updateBadge') : $t('registerInvoice.newBadge')) }}</b-badge>
      </div>
      <div class="register-import-actions">
        <b-button size="sm" variant="outline-warning" class="mr-2" @click="openDeclarationProfileModal">
          <i class="fas fa-user-edit mr-1"></i> {{ $t('registerInvoice.addProfile') }}
        </b-button>
        <input
          ref="registerImport"
          type="file"
          class="d-none"
          accept=".xlsx,.xls"
          @change="onRegisterImportFile"
        />
        <b-button size="sm" variant="outline-primary" :disabled="registerTemplateDownloading" @click="downloadRegisterTemplate">
          <b-spinner v-if="registerTemplateDownloading" small class="mr-1"></b-spinner>
          <i class="fas fa-download mr-1"></i> {{ $t('registerInvoice.downloadTemplate') }}
        </b-button>
        <b-button size="sm" variant="outline-secondary" @click="chooseRegisterImport">
          <i class="fas fa-folder-open mr-1"></i> {{ $t('registerInvoice.chooseExcel') }}
        </b-button>
        <b-button size="sm" variant="primary" :disabled="!registerImportFile || registerImporting" @click="importRegisterExcel">
          <b-spinner v-if="registerImporting" small class="mr-1"></b-spinner>
          <i v-else class="fas fa-file-upload mr-1"></i>
          {{ registerImporting ? $t('registerInvoice.importingExcel') : $t('registerInvoice.importExcel') }}
        </b-button>
      </div>
    </div>

    <b-card class="shadow-sm">
      <b-alert v-if="formErrorList.length" show variant="danger" class="mb-3">
        <div v-for="msg in formErrorList" :key="msg">{{ msg }}</div>
      </b-alert>

      <!-- Khối: Thông tin tờ khai -->
      <b-card no-body class="mb-3">
        <b-card-header class="bg-light font-weight-bold">Thông tin tờ khai</b-card-header>
        <b-card-body>
          <!-- Hình thức tờ khai -->
          <b-form-group label="Hình thức tờ khai" label-class="font-weight-bold">
            <b-form-radio-group v-model.number="frmData.declaration_type" :options="declarationTypeOptions" switches />
          </b-form-group>

          <b-row>
            <b-col cols="12" md="6">
              <b-form-group label="Mẫu số tờ khai" label-class="font-weight-bold">
                <div class="form-control-plaintext font-weight-bold">{{ frmData.form_pattern }}</div>
              </b-form-group>
            </b-col>
            <b-col cols="12" md="6">
              <b-form-group label="Ngày lập" label-class="font-weight-bold">
                <manual-date-picker v-model="frmData.declaration_date" :state="state('declaration_date')" />
                <b-form-invalid-feedback :state="state('declaration_date')">{{ invalidFeedback('declaration_date') }}</b-form-invalid-feedback>
              </b-form-group>
            </b-col>
          </b-row>
        </b-card-body>
      </b-card>

      <!-- Khối: Thông tin người nộp thuế -->
      <b-card no-body class="mb-3">
        <b-card-header class="bg-light font-weight-bold">Thông tin người nộp thuế</b-card-header>
        <b-card-body>
          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Tên người nộp thuế:</span> <span>{{ company.name }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Mã số thuế:</span> <span>{{ company.tax_code }}</span></div>
            </b-col>
          </b-row>

          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Cơ quan thuế quản lý:</span> <span>{{ frmData.tax_authority_name }}</span></div>
            </b-col>
          </b-row>
        </b-card-body>
      </b-card>

      <!-- Khối: Người đại diện pháp luật -->
      <b-card no-body class="mb-3">
        <b-card-header class="bg-light font-weight-bold">Người đại diện pháp luật</b-card-header>
        <b-card-body>
          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Tên người đại diện pháp luật:</span> <span>{{ legalRep.fullname }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Điện thoại người đại diện pháp luật:</span> <span>{{ legalRep.phone }}</span></div>
            </b-col>
          </b-row>

          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Căn cước công dân:</span> <span>{{ legalRep.citizen_id }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Số hộ chiếu:</span> <span>{{ legalRep.passport_no }}</span></div>
            </b-col>
          </b-row>

          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Ngày sinh:</span> <span>{{ formatDate(legalRep.date_of_birth) }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Giới tính:</span> <span>{{ genderText(legalRep.gender) }}</span></div>
            </b-col>
          </b-row>

          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Quốc tịch:</span> <span>{{ legalRep.nationality_name }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Mã quốc tịch:</span> <span>{{ legalRep.nationality_code }}</span></div>
            </b-col>
          </b-row>
        </b-card-body>
      </b-card>

      <!-- Khối: Thông tin liên hệ -->
      <b-card no-body class="mb-3">
        <b-card-header class="bg-light font-weight-bold">Thông tin liên hệ</b-card-header>
        <b-card-body>
          <b-row>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Địa chỉ liên hệ:</span> <span>{{ company.address }}</span></div>
            </b-col>
            <b-col cols="12" md="6">
              <div class="mb-2"><span class="font-weight-bold">Thư điện tử:</span> <span>{{ company.email }}</span></div>
            </b-col>
          </b-row>
        </b-card-body>
      </b-card>

      <!-- Thuyết minh -->
      <b-alert show variant="light" class="mt-2">
        Theo Nghị định số 119/2018/NĐ-CP ngày 12 tháng 09 năm 2018 của Chính phủ, chúng tôi/tôi thuộc đối tượng sử dụng hóa đơn điện tử. Chúng tôi/tôi đăng ký/thay đổi thông tin đã đăng ký với cơ quan thuế về việc sử dụng hóa đơn điện tử như sau:
      </b-alert>

      <!-- 1. Hình thức hóa đơn -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <label class="font-weight-bold">1. Hình thức hóa đơn</label>
          <b-form-checkbox-group class="ml-3" stacked v-model="frmData.invoice_forms">
            <b-form-checkbox class="mb-2" value="CMa">Hóa đơn có mã</b-form-checkbox>
            <b-form-checkbox class="mb-2" value="KCMa">Hóa đơn không có mã</b-form-checkbox>
            <b-form-checkbox class="mb-2" value="CMTMTTien">Hóa đơn có mã từ máy tính tiền</b-form-checkbox>
            <b-form-checkbox value="KCMTMTTien">Hóa đơn không có mã từ máy tính tiền</b-form-checkbox>
          </b-form-checkbox-group>
          <p v-if="!state('invoice_forms')" class="text-danger small mt-2">{{ invalidFeedback('invoice_forms') }}</p>
        </b-col>
      </b-row>

      <!-- 2. Hình thức gửi dữ liệu hóa đơn điện tử -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <label class="font-weight-bold">2. Hình thức gửi dữ liệu hóa đơn điện tử</label>
          <div class="pl-3">
            <div class="pb-2">
              <b-form-checkbox v-model="sendToggleA">
                <b>a.</b> Trương hợp sử dụng hóa đơn điện tử có mã không phải trả tiền dịch vụ theo khoản 1 Điều 14 của Nghị Định:
              </b-form-checkbox>
            </div>
            <b-form-checkbox-group class="pl-3" stacked v-model="frmData.send_methods_a">
              <div class="pl-2">
                <b-form-checkbox class="mb-2" value="NNTDBKKhan">Doanh nghiệp nhỏ và vừa, hợp tác xã, hộ, cá nhân kinh doanh tại địa bàn có điều kiện kinh tế xã hội khó khăn, địa bàn có điều kiện kinh tế xã hội đặc biệt khó khăn</b-form-checkbox>
              </div>
            </b-form-checkbox-group>
            <div class="pb-2">
              <b-form-checkbox v-model="sendToggleB">
                <b>b.</b> Trương hợp sử dụng hóa đơn điện tử không có mã của cơ quan thuế:
              </b-form-checkbox>
            </div>
            <b-form-checkbox-group class="pl-3" stacked v-model="frmData.send_methods_b">
              <div class="pl-2">
                <b-form-checkbox class="mb-2" value="CDLTTDCQT">Chuyển dữ liệu hóa đơn điện tử trực tiếp đến cơ quan thuế (điểm b1, khoản 3, Điều 22 của Nghị định)</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="CDLQTCTN">Thông qua tổ chức cung cấp dịch vụ hóa đơn điện tử (điểm b2, khoản 3, Điều 22 của Nghị định)</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="TCNNgoai">Tổ chức nước ngoài cung cấp dịch vụ thông qua nền tảng thương mại điện tử/nền tảng số khác</b-form-checkbox>
              </div>
            </b-form-checkbox-group>
            <div class="pb-2">
              <b-form-checkbox v-model="sendToggleC">
                <b>c.</b> Cơ quan thuế hoặc cơ quan được giao nhiệm vụ tổ chức, xử lý tài sản công theo quy định pháp luật về quản lý, sử dụng tài sản công (khoản 11 điều 1 Nghị định 70)
              </b-form-checkbox>
            </div>
          </div>
          <p v-if="!state('send_methods')" class="text-danger small mt-2">{{ invalidFeedback('send_methods') }}</p>
        </b-col>
      </b-row>

      <!-- 3. Phương thức chuyển dữ liệu hóa đơn điện tử -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <label class="font-weight-bold">3. Phương thức chuyển dữ liệu hóa đơn điện tử</label>
          <b-form-checkbox-group class="ml-3" stacked v-model="frmData.transfer_methods">
            <b-form-checkbox class="mb-2" value="CDDu">Chuyển đầy đủ nội dung từng hóa đơn</b-form-checkbox>
            <b-form-checkbox class="mb-2" value="CDLTHDThu">Chuyển dữ liệu tổng hợp doanh thu</b-form-checkbox>
            <b-form-checkbox class="mb-2" value="CBTHop">Chuyển theo bảng tổng hợp dữ liệu hóa đơn điện tử (điểm a1, khoản 3, Điều 22 của Nghị định)</b-form-checkbox>
            <b-form-checkbox value="CTTCTGDich">Chuyển thông tin chi tiết giao dịch</b-form-checkbox>
          </b-form-checkbox-group>
          <p v-if="!state('transfer_methods')" class="text-danger small mt-2">{{ invalidFeedback('transfer_methods') }}</p>
        </b-col>
      </b-row>

      <!-- 4. Loại hóa đơn sử dụng -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <label class="font-weight-bold">4. Loại hóa đơn sử dụng</label>
          <b-form-checkbox-group class="ml-3" stacked v-model="frmData.invoice_types">
            <b-row>
              <b-col cols="12" md="6">
                <b-form-checkbox class="mb-2" value="HDGTGT">Hóa đơn GTGT</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDGTGTTHBLai">Hóa đơn GTGT tích hợp biên lai thu thuế, phí, lệ phí</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDBHang">Hóa đơn bán hàng</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="CTu">Phiếu xuất kho</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDBHTHBLai">Hóa đơn bán hàng tích hợp biên lai thu thuế, phí, lệ phí</b-form-checkbox>
              </b-col>
              <b-col cols="12" md="6">
                <b-form-checkbox class="mb-2" value="HDTMai">Hóa đơn thương mại</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDNCCNNgoai">Hóa đơn nhà cung cấp nước ngoài không có cơ sở thường trú tại Việt Nam</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDBTSCong">Hóa đơn bán tài sản công</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDBHDTQGia">Hóa đơn bán hàng dự trữ quốc gia</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="HDKhac">Hóa đơn khác</b-form-checkbox>
                <b-form-checkbox class="mb-2" value="CTu">Các chứng từ được in, phát hành, sử dụng và quản lý như hóa đơn</b-form-checkbox>
              </b-col>
            </b-row>
          </b-form-checkbox-group>
          <p v-if="!state('invoice_types')" class="text-danger small mt-2">{{ invalidFeedback('invoice_types') }}</p>
        </b-col>
      </b-row>

      <!-- 5. Danh sách chứng thư số sử dụng -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <div class="signature-section-heading">
            <label class="font-weight-bold">5. Danh sách chứng thư số sử dụng</label>
            <b-button type="button" variant="link" class="signature-add-btn" @click="showSignatureModal(false)">
              <i class="fas fa-plus mr-1"></i> Thêm chữ ký số
            </b-button>
          </div>
          <div class="signature-table-wrap">
            <b-table-simple class="signature-table" bordered small show-empty empty-text="Không có dữ liệu">
              <b-thead>
                <b-tr>
                  <b-th rowspan="2" class="text-center align-middle signature-col-index">STT</b-th>
                  <b-th rowspan="2" class="text-center align-middle signature-col-org">Tên tổ chức cơ quan chứng thực/cấp/công nhận chữ ký số, chữ ký điện tử</b-th>
                  <b-th rowspan="2" class="text-center align-middle signature-col-serial">Số sê-ri chứng thư</b-th>
                  <b-th colspan="2" class="text-center align-middle signature-col-period">Thời gian sử dụng chứng thư số</b-th>
                  <b-th rowspan="2" class="text-center align-middle signature-col-method">Hình thức đăng ký (Thêm mới, gia hạn, ngừng sử dụng)</b-th>
                  <b-th rowspan="2" class="text-center align-middle signature-col-actions">Thao tác</b-th>
                </b-tr>
                <b-tr>
                  <b-th class="text-center align-middle signature-col-date">Từ ngày</b-th>
                  <b-th class="text-center align-middle signature-col-date">Đến ngày</b-th>
                </b-tr>
              </b-thead>
              <b-tbody>
                <b-tr v-for="(value, index) in frmData.digital_certificates" :key="index">
                  <b-td class="text-center">{{ index + 1 }}</b-td>
                  <b-td class="signature-text-cell">{{ value.orgName }}</b-td>
                  <b-td class="signature-text-cell">{{ value.serialNo }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.signFromDate) }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.signToDate) }}</b-td>
                  <b-td class="text-center">{{ getNameRegMethod(value.sigRegMethod) }}</b-td>
                  <b-td class="text-center">
                    <div class="signature-table-actions">
                      <b-button type="button" variant="link" size="sm" title="Cập nhật" aria-label="Cập nhật chữ ký số" @click="showSignatureModal(index)">
                        <i class="far fa-edit"></i>
                      </b-button>
                      <b-button type="button" variant="link" size="sm" title="Xóa" aria-label="Xóa chữ ký số" @click="onDeleteSignature(index)">
                        <i class="far fa-trash-alt"></i>
                      </b-button>
                    </div>
                  </b-td>
                </b-tr>
                <b-tr v-if="!frmData.digital_certificates || frmData.digital_certificates.length < 1">
                  <b-td colspan="7" class="text-center">Không có dữ liệu</b-td>
                </b-tr>
              </b-tbody>
            </b-table-simple>
          </div>
        </b-col>
      </b-row>

      <!-- 6. Danh sách tổ chức cung cấp giải pháp -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <div class="provider-section-heading">
            <label class="font-weight-bold">6. Danh sách tổ chức cung cấp giải pháp</label>
            <b-button type="button" variant="link" class="provider-add-btn" @click="showProviderModal('solution', false)">
              <i class="fas fa-plus mr-1"></i> Thêm tổ chức cung cấp giải pháp
            </b-button>
          </div>
          <div class="provider-table-wrap">
            <b-table-simple class="provider-table" bordered small show-empty empty-text="Không có dữ liệu để hiển thị">
              <b-thead>
                <b-tr>
                  <b-th rowspan="2" class="text-center align-middle provider-col-index">STT</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-name">Tên tổ chức cung cấp giải pháp</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-tax">Mã số thuế</b-th>
                  <b-th colspan="2" class="text-center align-middle provider-col-period">Thời gian sử dụng</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-actions">Thao tác</b-th>
                </b-tr>
                <b-tr>
                  <b-th class="text-center align-middle provider-col-date">Từ ngày</b-th>
                  <b-th class="text-center align-middle provider-col-date">Đến ngày</b-th>
                </b-tr>
              </b-thead>
              <b-tbody>
                <b-tr v-for="(value, index) in frmData.solution_providers" :key="`solution-${index}`">
                  <b-td class="text-center">{{ index + 1 }}</b-td>
                  <b-td class="provider-text-cell">{{ value.orgName }}</b-td>
                  <b-td class="text-center">{{ value.taxCode }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.fromDate) }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.toDate) }}</b-td>
                  <b-td class="text-center">
                    <div class="provider-table-actions">
                      <b-button type="button" variant="link" size="sm" title="Cập nhật" @click="showProviderModal('solution', index)"><i class="far fa-edit"></i></b-button>
                      <b-button type="button" variant="link" size="sm" title="Xóa" @click="onDeleteProvider('solution', index)"><i class="far fa-trash-alt"></i></b-button>
                    </div>
                  </b-td>
                </b-tr>
                <b-tr v-if="!frmData.solution_providers.length">
                  <b-td colspan="6" class="text-center">Không có dữ liệu để hiển thị</b-td>
                </b-tr>
              </b-tbody>
            </b-table-simple>
          </div>
        </b-col>
      </b-row>

      <!-- 7. Danh sách tổ chức truyền nhận -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <div class="provider-section-heading">
            <label class="font-weight-bold">7. Danh sách tổ chức truyền nhận</label>
            <b-button type="button" variant="link" class="provider-add-btn" @click="showProviderModal('transmit', false)">
              <i class="fas fa-plus mr-1"></i> Thêm tổ chức truyền nhận
            </b-button>
          </div>
          <div class="provider-table-wrap">
            <b-table-simple class="provider-table" bordered small show-empty empty-text="Không có dữ liệu để hiển thị">
              <b-thead>
                <b-tr>
                  <b-th rowspan="2" class="text-center align-middle provider-col-index">STT</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-name">Tên tổ chức truyền nhận</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-tax">Mã số thuế</b-th>
                  <b-th colspan="2" class="text-center align-middle provider-col-period">Thời gian sử dụng</b-th>
                  <b-th rowspan="2" class="text-center align-middle provider-col-actions">Thao tác</b-th>
                </b-tr>
                <b-tr>
                  <b-th class="text-center align-middle provider-col-date">Từ ngày</b-th>
                  <b-th class="text-center align-middle provider-col-date">Đến ngày</b-th>
                </b-tr>
              </b-thead>
              <b-tbody>
                <b-tr v-for="(value, index) in frmData.transmit_providers" :key="`transmit-${index}`">
                  <b-td class="text-center">{{ index + 1 }}</b-td>
                  <b-td class="provider-text-cell">{{ value.orgName }}</b-td>
                  <b-td class="text-center">{{ value.taxCode }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.fromDate) }}</b-td>
                  <b-td class="text-center">{{ formatDate(value.toDate) }}</b-td>
                  <b-td class="text-center">
                    <div class="provider-table-actions">
                      <b-button type="button" variant="link" size="sm" title="Cập nhật" @click="showProviderModal('transmit', index)"><i class="far fa-edit"></i></b-button>
                      <b-button type="button" variant="link" size="sm" title="Xóa" @click="onDeleteProvider('transmit', index)"><i class="far fa-trash-alt"></i></b-button>
                    </div>
                  </b-td>
                </b-tr>
                <b-tr v-if="!frmData.transmit_providers.length">
                  <b-td colspan="6" class="text-center">Không có dữ liệu để hiển thị</b-td>
                </b-tr>
              </b-tbody>
            </b-table-simple>
          </div>
        </b-col>
      </b-row>

      <!-- 8-11. Các nhóm thông tin tùy chọn theo định dạng tờ khai -->
      <template v-for="groupKey in declarationGroupKeys">
        <b-row :key="`${groupKey}-heading`" class="pt-2 pb-2">
          <b-col cols="12">
            <div class="provider-section-heading">
              <label class="font-weight-bold mb-0">{{ declarationGroupConfig(groupKey).title }}</label>
              <b-button type="button" variant="link" class="provider-add-btn" @click="showDeclarationGroupModal(groupKey, false)">
                <i class="fas fa-plus mr-1"></i> {{ declarationGroupConfig(groupKey).addLabel }}
              </b-button>
            </div>
            <b-table-simple bordered small responsive show-empty empty-text="Không có dữ liệu">
              <b-thead>
                <b-tr>
                  <b-th v-for="column in declarationGroupConfig(groupKey).columns" :key="`${groupKey}-${column.key}`" class="text-center align-middle">
                    {{ column.label }}
                  </b-th>
                  <b-th class="text-center align-middle">Thao tác</b-th>
                </b-tr>
              </b-thead>
              <b-tbody>
                <b-tr v-for="(row, rowIndex) in frmData[groupKey]" :key="`${groupKey}-${rowIndex}`">
                  <b-td v-for="column in declarationGroupConfig(groupKey).columns" :key="`${groupKey}-${rowIndex}-${column.key}`" :class="column.center ? 'text-center' : ''">
                    {{ column.key === 'stt' ? rowIndex + 1 : displayDeclarationValue(column, row) }}
                  </b-td>
                  <b-td class="text-center">
                    <b-button type="button" variant="link" size="sm" title="Cập nhật" @click="showDeclarationGroupModal(groupKey, rowIndex)"><i class="far fa-edit"></i></b-button>
                    <b-button type="button" variant="link" size="sm" title="Xóa" @click="deleteDeclarationGroupRow(groupKey, rowIndex)"><i class="far fa-trash-alt"></i></b-button>
                  </b-td>
                </b-tr>
                <b-tr v-if="!frmData[groupKey] || !frmData[groupKey].length">
                  <b-td :colspan="declarationGroupConfig(groupKey).columns.length + 1" class="text-center">Không có dữ liệu</b-td>
                </b-tr>
              </b-tbody>
            </b-table-simple>
          </b-col>
        </b-row>
      </template>

      <!-- Cam kết & nơi lập, ngày hiệu lực -->
      <b-row class="pt-2 pb-2">
        <b-col cols="12">
          <p>
            Chúng tôi cam kết hoàn toàn chịu trách nhiệm trước pháp luật về tính chính xác, trung thực của nội dung nêu trên và thực hiện theo đúng quy định của pháp luật./.
          </p>
        </b-col>
      </b-row>

      <b-row class="pt-2 pb-2">
        <b-col cols="12" md="6">
          <b-form-group label="Nơi lập" label-class="font-weight-bold">
            <v-select
              id="create_place"
              v-model="frmData.create_place"
              :options="app.provinces"
              label="name"
              :reduce="v => v.id"
              placeholder="Chọn nơi lập"
              append-to-body />
            <p v-if="!state('create_place')" class="text-danger small mt-2">{{ invalidFeedback('create_place') }}</p>
          </b-form-group>
        </b-col>
        <b-col cols="12" md="6" class="text-center">
          <p>{{ selectedPlaceName }}, {{ $i18n.locale === 'en' ? 'on' : 'ngày' }} {{ formatDate(new Date()) }}</p>
          <p class="text-uppercase font-weight-bold">Người Nộp thuế</p>
          <p><i>(Chữ ký số, chữ ký điện tử người nộp thuế)</i></p>
          <b-card class="text-center w-75 m-auto bg-light" :border-variant="frmData.action === 'update' ? 'success' : ''">
            <div class="text-danger" v-if="frmData.action === 'update' && frmData.signature">
              <p class="font-weight-bold pb-1 m-0">Signature Valid <i class="fas fa-check text-success"></i></p>
              <p class="font-weight-bold pb-1 m-0">Ký bởi: {{ frmData.signature.name }}</p>
              <p class="font-weight-bold m-0">Ngày ký: {{ formatDate(frmData.date_sign) }}</p>
            </div>
            <div v-else>
              <i class="fas fa-signature"></i>
              <div class="d-inline-block" v-if="frmData.action === 'update'">
                <b-dropdown v-if="!btnSignature" size="sm" variant="link" toggle-class="text-decoration-none" text="Thực hiện ký số" boundary="window">
                  <b-dropdown-item href="#" @click.prevent="onSignature('usb-token')">
                    <i class="fas fa-plug mr-1"></i>
                    Ký USB token
                  </b-dropdown-item>
                </b-dropdown>
                <b-button class="text-decoration-none" variant="link" v-else>Đang thực hiện...</b-button>
              </div>
            </div>
          </b-card>
        </b-col>
      </b-row>

      <!-- Thanh thao tác dưới -->
      <div class="action-bar mt-3 pt-3">
        <div class="d-flex align-items-center justify-content-between">
          <div>
            <b-button size="sm" variant="outline-secondary" class="btn-back" @click="goBack">
              <i class="fas fa-arrow-left"></i> Quay lại
            </b-button>
          </div>
          <div>
            <!-- Chỉ hiển thị Cập nhật nếu status = 0 -->
            <b-button v-if="!btnLoading && (frmData.action === 'create' || frmData.action === 'update' && Number(frmData.status) === 0)" size="sm" variant="primary" class="btn-save" @click="onSubmit">
              <i class="fas fa-save"></i> {{ frmData.action === 'create' ? 'Lưu' : 'Cập nhật' }}
            </b-button>
            <b-button v-else-if="btnLoading" size="sm" class="btn btn-default" disabled>
              <b-spinner small type="grow"></b-spinner>
              Đang lưu...
            </b-button>
            <!-- Cho phép gửi lại nếu tờ khai đã ký nhưng chưa được chấp nhận -->
            <b-button type="button" size="sm" class="ml-2" @click="sendData" v-if="canSendToTaxAuthority">Gửi CQT</b-button>
          </div>
        </div>
      </div>
    </b-card>

    <b-modal ref="declarationProfileModal" size="lg" :title="$t('registerInvoice.profileModalTitle')" hide-header-close>
      <b-form @submit.prevent="saveDeclarationProfile">
        <b-row>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.companyName')">
              <b-form-input v-model.trim="declarationProfile.companyName" :state="profileState('companyName')" />
              <b-form-invalid-feedback>{{ profileError('companyName') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.contactAddress')">
              <b-form-input v-model.trim="declarationProfile.companyAddress" :state="profileState('companyAddress')" />
              <b-form-invalid-feedback>{{ profileError('companyAddress') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.contactEmail')">
              <b-form-input v-model.trim="declarationProfile.companyEmail" type="email" :state="profileState('companyEmail')" />
              <b-form-invalid-feedback>{{ profileError('companyEmail') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.legalName')">
              <b-form-input v-model.trim="declarationProfile.representName" :state="profileState('representName')" />
              <b-form-invalid-feedback>{{ profileError('representName') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.legalPhone')">
              <b-form-input v-model.trim="declarationProfile.representPhone" :state="profileState('representPhone')" />
              <b-form-invalid-feedback>{{ profileError('representPhone') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.citizenId')">
              <b-form-input v-model.trim="declarationProfile.representCitizenIdent" :state="profileState('representCitizenIdent')" />
              <b-form-invalid-feedback>{{ profileError('representCitizenIdent') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.dateOfBirth')">
              <manual-date-picker v-model="declarationProfile.representDateBirth" :state="profileState('representDateBirth')" />
              <b-form-invalid-feedback :state="profileState('representDateBirth')">{{ profileError('representDateBirth') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.gender')">
              <b-form-select v-model="declarationProfile.representGender" :options="genderOptions" :state="profileState('representGender')" />
              <b-form-invalid-feedback>{{ profileError('representGender') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.nationality')">
              <b-form-select
                v-model="declarationProfile.representNationalityName"
                :options="nationalityOptions"
                :state="profileState('representNationalityName')"
                @change="onDeclarationNationalityChange"
              />
              <b-form-invalid-feedback>{{ profileError('representNationalityName') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.nationalityCode')">
              <b-form-input
                :value="nationalityCodeForName(declarationProfile.representNationalityName) || declarationProfile.representNationalityCode"
                :state="profileState('representNationalityCode')"
                readonly
              />
              <b-form-invalid-feedback>{{ profileError('representNationalityCode') }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.taxCity')">
              <v-select v-model="declarationProfile.taxAuthorityCity" :options="taxAuthorityCityOptions" :reduce="option => option.value" label="text" @input="loadDeclarationAuthorities(false)" />
              <div v-if="profileError('taxAuthorityCity')" class="text-danger small">{{ profileError('taxAuthorityCity') }}</div>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group :label="$t('registerInvoice.taxAuthority')">
              <v-select v-model="declarationProfile.taxAuthorityName" :options="taxAuthorityNameOptions" :reduce="option => option.value" label="text" />
              <div v-if="profileError('taxAuthorityName')" class="text-danger small">{{ profileError('taxAuthorityName') }}</div>
            </b-form-group>
          </b-col>
        </b-row>
      </b-form>
      <template #modal-footer>
        <b-button size="sm" variant="light" @click="$refs.declarationProfileModal.hide()">{{ $t('registerInvoice.cancel') }}</b-button>
        <b-button size="sm" variant="primary" :disabled="declarationProfileSaving" @click="saveDeclarationProfile">
          <b-spinner v-if="declarationProfileSaving" small class="mr-1" /> {{ $t('registerInvoice.saveProfile') }}
        </b-button>
      </template>
    </b-modal>

    <!-- Hộp thoại chữ ký số -->
    <b-modal ref="modalSignature" size="lg" no-close-on-esc no-close-on-backdrop hide-header-close @hidden="onSignatureModalHidden">
      <template #modal-title>
        <div class="modal-title">{{ signatureModal.index !== false ? 'Cập nhật chữ ký số' : 'Thêm chữ ký số' }}</div>
      </template>
      <b-form>
        <b-row>
          <b-col cols="12">
            <b-form-group label="Tên tổ chức cơ quan chứng thực/cấp/công nhận chữ ký số, chữ ký điện tử" label-for="orgName" :state="signatureState('orgName')">
              <b-form-input id="orgName" type="text" v-model.trim="signatureModal.orgName" :state="signatureState('orgName')" />
              <b-form-invalid-feedback :state="signatureState('orgName')">{{ signatureErrors.orgName }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
        </b-row>
        <b-row>
          <b-col cols="12">
            <b-form-group label="Số sê-ri chứng thư" label-for="serialNo" :state="signatureState('serialNo')">
              <b-form-input id="serialNo" type="text" v-model.trim="signatureModal.serialNo" :state="signatureState('serialNo')" />
              <b-form-invalid-feedback :state="signatureState('serialNo')">{{ signatureErrors.serialNo }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
        </b-row>
        <b-row>
          <b-col cols="12" md="6">
            <b-form-group label="Thời gian từ ngày" label-for="signFromDate" :state="signatureState('signFromDate')">
              <manual-date-picker id="signFromDate" v-model="signatureModal.signFromDate" :max="signatureModal.signToDate || undefined" :state="signatureState('signFromDate')" />
              <b-form-invalid-feedback :state="signatureState('signFromDate')">{{ signatureErrors.signFromDate }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group label="Thời gian đến ngày" label-for="signToDate" :state="signatureState('signToDate')">
              <manual-date-picker id="signToDate" v-model="signatureModal.signToDate" :min="signatureModal.signFromDate || undefined" :state="signatureState('signToDate')" />
              <b-form-invalid-feedback :state="signatureState('signToDate')">{{ signatureErrors.signToDate }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
        </b-row>
        <b-row>
          <b-col cols="12">
            <b-form-group label="Hình thức đăng ký (Thêm mới, gia hạn, ngừng sử dụng)" label-for="sigRegMethod">
              <v-select id="sigRegMethod" :options="options.sigRegMethod" v-model="signatureModal.sigRegMethod" :reduce="(v) => v.code" />
            </b-form-group>
          </b-col>
        </b-row>
      </b-form>
      <template #modal-footer>
        <div class="modal-footer-actions">
          <b-button size="sm" variant="light" @click="closeSignatureModal">Hủy</b-button>
          <b-button type="button" size="sm" variant="primary" @click="onSubmitSignature">{{ signatureModal.index !== false ? 'Cập nhật' : 'Thêm' }}</b-button>
        </div>
      </template>
    </b-modal>

    <!-- Hộp thoại tổ chức cung cấp giải pháp/truyền nhận -->
    <b-modal ref="modalProvider" size="lg" hide-header-close @hidden="onProviderModalHidden">
      <template #modal-title>
        <div class="modal-title">{{ providerModal.index !== false ? 'Cập nhật' : 'Thêm' }} {{ providerModal.type === 'solution' ? 'tổ chức giải pháp' : 'tổ chức truyền nhận' }}</div>
      </template>
      <b-form>
        <b-row>
          <b-col cols="12" md="8">
            <b-form-group :label="providerModal.type === 'solution' ? 'Tổ chức cung cấp giải pháp' : 'Tổ chức truyền nhận'" label-for="providerSelect" :state="providerState('provider')">
              <v-select
                id="providerSelect"
                v-model="providerModal.provider"
                :options="providerOptionsForModal"
                label="label"
                placeholder="Chọn tổ chức"
                @input="onProviderSelected"
              />
              <b-form-invalid-feedback :state="providerState('provider')">{{ providerErrors.provider }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="4">
            <b-form-group label="Mã số thuế" label-for="providerTaxCode">
              <b-form-input id="providerTaxCode" v-model.trim="providerModal.taxCode" readonly />
            </b-form-group>
          </b-col>
        </b-row>
        <b-row>
          <b-col cols="12" md="6">
            <b-form-group label="Thời gian từ ngày" label-for="providerFromDate" :state="providerState('fromDate')">
              <manual-date-picker id="providerFromDate" v-model="providerModal.fromDate" :max="providerModal.toDate || undefined" :state="providerState('fromDate')" />
              <b-form-invalid-feedback :state="providerState('fromDate')">{{ providerErrors.fromDate }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
          <b-col cols="12" md="6">
            <b-form-group label="Thời gian đến ngày" label-for="providerToDate" :state="providerState('toDate')">
              <manual-date-picker id="providerToDate" v-model="providerModal.toDate" :min="providerModal.fromDate || undefined" :state="providerState('toDate')" />
              <b-form-invalid-feedback :state="providerState('toDate')">{{ providerErrors.toDate }}</b-form-invalid-feedback>
            </b-form-group>
          </b-col>
        </b-row>
      </b-form>
      <template #modal-footer>
        <div class="modal-footer-actions">
          <b-button size="sm" variant="light" @click="closeProviderModal">Hủy</b-button>
          <b-button type="button" size="sm" variant="primary" @click="onSubmitProvider">{{ providerModal.index !== false ? 'Cập nhật' : 'Thêm mới' }}</b-button>
        </div>
      </template>
    </b-modal>

    <!-- Hộp thoại các nhóm dữ liệu tùy chọn của tờ khai -->
    <b-modal ref="modalDeclarationGroup" size="lg" hide-header-close @hidden="onDeclarationGroupModalHidden">
      <template #modal-title>
        <div class="modal-title">{{ modalDeclarationGroup.title }}</div>
      </template>
      <b-form>
        <b-row>
          <b-col v-for="field in modalDeclarationGroup.fields" :key="`declaration-field-${field.key}`" cols="12" :md="field.md || 12">
            <b-form-group :label="field.label" :label-for="`declaration-${field.key}`">
              <b-form-textarea v-if="field.type === 'textarea'" :id="`declaration-${field.key}`" v-model="modalDeclarationGroup.row[field.key]" rows="2" max-rows="4" />
              <manual-date-picker v-else-if="field.type === 'date'" :id="`declaration-${field.key}`" v-model="modalDeclarationGroup.row[field.key]" />
              <v-select
                v-else-if="field.type === 'select'"
                :id="`declaration-${field.key}`"
                v-model="modalDeclarationGroup.row[field.key]"
                :options="field.options"
                label="text"
                :reduce="option => option.value"
                :clearable="false"
                :searchable="false"
                placeholder="Chọn ký hiệu mẫu hóa đơn"
                class="declaration-select" />
              <b-form-input
                v-else
                :id="`declaration-${field.key}`"
                v-model.trim="modalDeclarationGroup.row[field.key]"
                :type="field.type || 'text'"
                :maxlength="field.maxlength || null" />
            </b-form-group>
          </b-col>
        </b-row>
      </b-form>
      <template #modal-footer>
        <div class="modal-footer-actions">
          <b-button size="sm" variant="light" @click="closeDeclarationGroupModal">Hủy</b-button>
          <b-button type="button" size="sm" variant="primary" @click="saveDeclarationGroupRow">{{ modalDeclarationGroup.index !== false ? 'Cập nhật' : 'Thêm' }}</b-button>
        </div>
      </template>
    </b-modal>
  </div>
</template>

<script>
import axios from '@/plugins/axios'
import vSelect from 'vue-select'
import 'vue-select/dist/vue-select.css'
import { firstError, hasErrors, required } from '@/utils/validators'
import { toastError, toastSuccess, toastWarning } from '@/utils/toast'
import { confirmUsbTokenSignature, startSignaturePolling } from '@/utils/pasigner'
import { org_solutions, org_transmits } from '@/utils/registerProviders'
import { NATIONALITY_OPTIONS } from '@/views/settings/profile/nationalities'

const INTEGRATED_DOCUMENT_FORM_NO_OPTIONS = [
  { value: '1', text: 'Phản ánh loại Hóa đơn điện tử giá trị gia tăng' },
  { value: '2', text: 'Phản ánh loại Hóa đơn điện tử bán hàng' },
  { value: '3', text: 'Phản ánh loại Hóa đơn điện tử bán tài sản công' },
  { value: '4', text: 'Phản ánh loại Hóa đơn điện tử bán hàng dự trữ quốc gia' },
  { value: '5', text: 'Phản ánh các loại hóa đơn điện tử khác là tem điện tử, vé điện tử, thẻ điện tử, phiếu thu điện tử hoặc các chứng từ điện tử có tên gọi khác nhưng có nội dung của hóa đơn điện tử theo Điều 10 Nghị định 254/2026/NĐ-CP' },
  { value: '6', text: 'Phản ánh các chứng từ điện tử được sử dụng và quản lý như hóa đơn gồm phiếu xuất kho kiêm vận chuyển nội bộ điện tử, phiếu xuất kho hàng gửi bán đại lý điện tử' },
  { value: '7', text: 'Phản ánh loại Hóa đơn thương mại điện tử' },
  { value: '8', text: 'Phản ánh loại Hóa đơn giá trị gia tăng tích hợp biên lai thu thuế, phí, lệ phí' },
  { value: '9', text: 'Phản ánh loại Hóa đơn bán hàng tích hợp biên lai thu thuế, phí, lệ phí' }
]

export default {
  name: 'RegisterInvoiceCreate',
  components: { 'v-select': vSelect },
  data() {
    const today = new Date()
    const isoToday = today.toISOString().substring(0, 10)
    return {
      btnLoading: false,
      btnSignature: false,
      registerImportFile: null,
      registerImporting: false,
      registerTemplateDownloading: false,
      signaturePollCancel: null,
      sendToggleA: false,
      sendToggleB: false,
      sendToggleC: false,
      dateFmt: { year: 'numeric', month: '2-digit', day: '2-digit' },
      solutionProviderOptions: org_solutions,
      transmitProviderOptions: org_transmits,
      declarationGroupKeys: [
        'invoice_suspend',
        'dependent_units',
        'authorized_lookup_units',
        'integrated_documents'
      ],
      declarationGroups: {
        invoice_suspend: {
          title: '8. Thông tin tạm ngừng sử dụng hóa đơn điện tử',
          addLabel: 'Thêm thông tin tạm ngừng',
          fields: [
            { key: 'organName', label: 'Tên tổ chức cung cấp giải pháp hóa đơn điện tử' },
            { key: 'organTaxCode', label: 'Mã số thuế tổ chức cung cấp giải pháp', md: 6 },
            { key: 'serialNo', label: 'Seri chứng thư số', md: 6 },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', md: 6 },
            { key: 'toDate', label: 'Đến ngày', type: 'date', md: 6 },
            { key: 'note', label: 'Ghi chú', type: 'textarea' }
          ],
          columns: [
            { key: 'stt', label: 'STT', center: true },
            { key: 'organName', label: 'Tổ chức cung cấp giải pháp' },
            { key: 'organTaxCode', label: 'MST', center: true },
            { key: 'serialNo', label: 'Seri', center: true },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', center: true },
            { key: 'toDate', label: 'Đến ngày', type: 'date', center: true },
            { key: 'note', label: 'Ghi chú' }
          ],
          required: ['fromDate', 'toDate', 'organName', 'organTaxCode']
        },
        dependent_units: {
          title: '9. Đơn vị hạch toán phụ thuộc cần cấp quyền tra cứu hóa đơn',
          addLabel: 'Thêm đơn vị hạch toán phụ thuộc',
          fields: [
            { key: 'name', label: 'Tên đơn vị', md: 12 },
            { key: 'taxCode', label: 'MST', md: 6, maxlength: 14 },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', md: 3 },
            { key: 'toDate', label: 'Đến ngày', type: 'date', md: 3 },
            { key: 'note', label: 'Ghi chú', type: 'textarea', md: 12 }
          ],
          columns: [
            { key: 'stt', label: 'STT', center: true },
            { key: 'name', label: 'Tên đơn vị' },
            { key: 'taxCode', label: 'MST', center: true },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', center: true },
            { key: 'toDate', label: 'Đến ngày', type: 'date', center: true },
            { key: 'note', label: 'Ghi chú' }
          ],
          required: ['name', 'taxCode', 'fromDate']
        },
        authorized_lookup_units: {
          title: '10. Đơn vị được ủy quyền tra cứu hóa đơn',
          addLabel: 'Thêm đơn vị được ủy quyền',
          fields: [
            { key: 'name', label: 'Tên đơn vị', md: 12 },
            { key: 'taxCode', label: 'MST', md: 6, maxlength: 14 },
            {
              key: 'invoiceSalePurchase',
              label: 'Bán ra/Mua vào',
              type: 'select',
              md: 6,
              options: [
                { value: null, text: 'Chọn loại hóa đơn' },
                { value: '1', text: '1 - Hóa đơn bán ra' },
                { value: '2', text: '2 - Hóa đơn mua vào' },
                { value: '3', text: '3 - Cả bán ra và mua vào' }
              ]
            },
            { key: 'dataFromDate', label: 'Lập HĐ từ', type: 'date', md: 6 },
            { key: 'dataToDate', label: 'Lập HĐ đến', type: 'date', md: 6 },
            { key: 'authFromDate', label: 'Ủy quyền từ', type: 'date', md: 6 },
            { key: 'authToDate', label: 'Ủy quyền đến', type: 'date', md: 6 },
            { key: 'note', label: 'Ghi chú', type: 'textarea', md: 12 }
          ],
          columns: [
            { key: 'stt', label: 'STT', center: true },
            { key: 'name', label: 'Tên đơn vị' },
            { key: 'taxCode', label: 'MST', center: true },
            { key: 'invoiceSalePurchase', label: 'Bán ra/Mua vào', center: true },
            { key: 'dataFromDate', label: 'Lập HĐ từ', type: 'date', center: true },
            { key: 'dataToDate', label: 'Lập HĐ đến', type: 'date', center: true },
            { key: 'authFromDate', label: 'Ủy quyền từ', type: 'date', center: true },
            { key: 'authToDate', label: 'Ủy quyền đến', type: 'date', center: true }
          ],
          required: ['name', 'taxCode', 'invoiceSalePurchase', 'dataFromDate', 'dataToDate', 'authFromDate', 'authToDate']
        },
        integrated_documents: {
          title: '11. Đăng ký tích hợp hóa đơn điện tử với chứng từ điện tử',
          addLabel: 'Thêm thông tin tích hợp',
          fields: [
            { key: 'invoiceType', label: 'Loại hóa đơn', md: 6 },
            {
              key: 'formNo',
              label: 'Ký hiệu mẫu hóa đơn',
              type: 'select',
              options: INTEGRATED_DOCUMENT_FORM_NO_OPTIONS,
              md: 6
            },
            { key: 'serial', label: 'Ký hiệu', md: 6, maxlength: 6 },
            { key: 'name', label: 'Tên tổ chức', md: 6 },
            { key: 'taxCode', label: 'MST', md: 6, maxlength: 14 },
            { key: 'purpose', label: 'Mục đích', md: 6, maxlength: 255 },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', md: 6 },
            { key: 'toDate', label: 'Đến ngày', type: 'date', md: 6 },
            { key: 'note', label: 'Ghi chú', type: 'textarea', md: 12 }
          ],
          columns: [
            { key: 'stt', label: 'STT', center: true },
            { key: 'invoiceType', label: 'Loại hóa đơn' },
            { key: 'formNo', label: 'Ký hiệu mẫu', center: true },
            { key: 'serial', label: 'Ký hiệu', center: true },
            { key: 'name', label: 'Tên tổ chức' },
            { key: 'taxCode', label: 'MST', center: true },
            { key: 'fromDate', label: 'Từ ngày', type: 'date', center: true },
            { key: 'toDate', label: 'Đến ngày', type: 'date', center: true }
          ],
          required: ['invoiceType', 'formNo', 'serial', 'name', 'taxCode', 'purpose', 'fromDate', 'toDate']
        }
      },
      app: { provinces: [] },
      company: { address: '', email: '', name: '', tax_code: '' },
      legalRep: { fullname: '', phone: '', citizen_id: '', passport_no: '', nationality_code: '', nationality_name: '', date_of_birth: null, gender: null },
      declarationProfile: {
        companyName: '',
        companyAddress: '',
        companyEmail: '',
        representName: '',
        representPhone: '',
        representCitizenIdent: '',
        representNationalityCode: '',
        representNationalityName: '',
        representDateBirth: null,
        representGender: null,
        taxAuthorityCity: null,
        taxAuthorityName: null
      },
      declarationProfileErrors: {},
      declarationProfileSaving: false,
      taxAuthorityCityOptions: [],
      taxAuthorityNameOptions: [],
      nationalityOptions: [
        { value: '', text: '' },
        ...NATIONALITY_OPTIONS
          .slice()
          .sort((a, b) => a.label.localeCompare(b.label, 'vi', { sensitivity: 'base' }))
          .map(item => ({ value: item.label, text: item.label, code: item.code }))
      ],
      errors: {},
      signatureErrors: {},
      options: {
        sigRegMethod: [
          { code: 1, label: 'Thêm mới' },
          { code: 2, label: 'Gia hạn' },
          { code: 3, label: 'Ngừng sử dụng' }
        ]
      },
      frmData: {
        action: 'create', // or 'update'
        declaration_type: 1,
        form_pattern: '01/ĐKTĐ-HĐĐT',
        declaration_date: isoToday,
        tax_authority_name: '',
        tax_authority_code: '',
        invoice_forms: [],
        send_methods_a: [],
        send_methods_b: [],
        transfer_methods: [],
        invoice_types: [],
        digital_certificates: [],
        solution_providers: [],
        transmit_providers: [],
        invoice_suspend: [],
        dependent_units: [],
        authorized_lookup_units: [],
        integrated_documents: [],
        create_place: '',
        signature: null,
        signed_xml: null,
        date_sign: null,
        status: 0
      },
      signatureModal: {
        index: false,
        orgName: '',
        serialNo: '',
        signFromDate: null,
        signToDate: null,
        sigRegMethod: 1 // default: Thêm mới
      },
      providerModal: {
        type: 'solution',
        index: false,
        provider: null,
        orgName: '',
        taxCode: '',
        fromDate: null,
        toDate: null
      },
      modalDeclarationGroup: {
        groupKey: null,
        title: '',
        index: false,
        fields: [],
        row: {}
      },
      providerErrors: {},
      declarationTypeOptions: [
        { value: 1, text: 'Đăng ký mới' },
        { value: 2, text: 'Thay đổi thông tin' }
      ],
      genderOptions: [
        { value: 1, text: 'Nam' },
        { value: 0, text: 'Nữ' }
      ]
    }
  },
  computed: {
    isCopyMode() {
      return !this.$route?.params?.id && !!this.$route?.query?.copyFrom
    },
    selectedPlaceName() {
      const p = this.app.provinces.find(x => x.id === this.frmData.create_place)
      return p ? p.name : ''
    },
    formErrorList() {
      return Object.values(this.errors || {}).filter(Boolean)
    },
    canSendToTaxAuthority() {
      return this.frmData.action === 'update' && [1, 2].includes(Number(this.frmData.status))
    },
    providerOptionsForModal() {
      const options = this.providerModal.type === 'solution'
        ? [...this.solutionProviderOptions]
        : [...this.transmitProviderOptions]
      const current = this.providerModal.provider
      if (current && current.code && !options.some(item => item.code === current.code)) {
        options.unshift(current)
      }
      return options
    }
  },
  created() {
    this.bootstrap()
  },
  beforeDestroy() {
    if (this.signaturePollCancel) this.signaturePollCancel()
  },
  watch: {
    sendToggleA(val) {
      const allA = [
        'NNTDBKKhan'
      ]
      if (val) {
        this.frmData.send_methods_a = Array.from(new Set([...(this.frmData.send_methods_a||[]), ...allA]))
      } else {
        this.frmData.send_methods_a = []
      }
    },
    'frmData.send_methods_a'(val) {
      const hasAny = Array.isArray(val) && val.length > 0
      this.sendToggleA = hasAny
    },
    sendToggleB(val) {
      if (val && !(this.frmData.send_methods_b || []).length) {
        this.frmData.send_methods_b = ['CDLTTDCQT']
      } else if (!val) {
        this.frmData.send_methods_b = []
      }
    },
    'frmData.send_methods_b'(val) {
      const hasAny = Array.isArray(val) && val.length > 0
      this.sendToggleB = hasAny
    },
    '$route.params.id'(id, oldId) {
      if (id && id !== oldId) {
        this.frmData.action = 'update'
        this.loadDetail(id)
      } else if (!id) {
        this.frmData.action = 'create'
        this.loadPrefill()
      }
    }
  },
  methods: {
    chooseRegisterImport() {
      if (this.$refs.registerImport) this.$refs.registerImport.click()
    },
    onRegisterImportFile(event) {
      const file = event.target.files && event.target.files[0]
      this.registerImportFile = file || null
    },
    async downloadRegisterTemplate() {
      this.registerTemplateDownloading = true
      try {
        const response = await axios.get('/register-invoices/template', {
          responseType: 'blob',
          meta: { suppressGlobalErrorToast: true }
        })
        const blob = new Blob([response.data], {
          type: response.headers['content-type'] || 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
        })
        const url = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = url
        link.download = 'mau-import-to-khai.xlsx'
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        window.URL.revokeObjectURL(url)
      } catch (error) {
        const message = error?.response?.data?.message || this.$t('registerInvoice.downloadFailed')
        toastError(message, 'REGISTER_IMPORT_TEMPLATE')
      } finally {
        this.registerTemplateDownloading = false
      }
    },
    async importRegisterExcel() {
      if (!this.registerImportFile || this.registerImporting) return
      this.registerImporting = true
      try {
        const form = new FormData()
        form.append('file', this.registerImportFile)
        const { data } = await axios.post('/register-invoices/import', form, {
          meta: { suppressGlobalErrorToast: true }
        })
        if (!this.app.provinces.length) await this.loadProvinces()
        if (data.createPlace) {
          const place = this.resolveImportPlace(data.createPlace)
          if (place === null) throw new Error(`Nơi lập '${data.createPlace}' không có trong danh mục tỉnh/thành`)
          data.createPlace = place
        }
        this.applyImportedDeclaration(data || {})
        this.registerImportFile = null
        if (this.$refs.registerImport) this.$refs.registerImport.value = ''
        toastSuccess(this.$t('registerInvoice.imported'))
      } catch (error) {
        const body = error?.response?.data
        const message = typeof body === 'string' ? body : body?.message
        toastError(message || error?.message || this.$t('registerInvoice.importFailed'), 'REGISTER_IMPORT')
      } finally {
        this.registerImporting = false
      }
    },
    applyImportedDeclaration(data) {
      if (data.declarationType !== undefined && data.declarationType !== null && data.declarationType !== '') {
        this.frmData.declaration_type = Number(data.declarationType) || this.frmData.declaration_type
      }
      if (data.declarationDate) this.frmData.declaration_date = this.normalizeDateInput(data.declarationDate)
      this.frmData.invoice_forms = this.normalizeInvoiceForms(data.invoiceForms || [])
      this.frmData.send_methods_a = this.normalizeArray(data.sendMethodsA || [])
      this.frmData.send_methods_b = this.normalizeArray(data.sendMethodsB || [])
      this.frmData.transfer_methods = this.normalizeTransferMethods(data.transferMethods || [])
      this.frmData.invoice_types = this.normalizeInvoiceTypes(data.invoiceTypes || [])
      this.sendToggleC = Array.isArray(data.sendMethodsC) && data.sendMethodsC.length > 0
      if (data.createPlace) this.frmData.create_place = this.resolveImportPlace(data.createPlace)
      this.frmData.digital_certificates = this.normalizeDigitalCertificates(data.digitalCertificates || [])
      this.frmData.solution_providers = this.normalizeProviders(data.solutionProviders || [])
      this.frmData.transmit_providers = this.normalizeProviders(data.transmitProviders || [])
      this.frmData.invoice_suspend = this.normalizeDeclarationRows(data.invoiceSuspend || [])
      this.frmData.dependent_units = this.normalizeDeclarationRows(data.dependentUnits || [])
      this.frmData.authorized_lookup_units = this.normalizeDeclarationRows(data.authorizedLookupUnits || [])
      this.frmData.integrated_documents = this.normalizeDeclarationRows(data.integratedDocuments || [])
    },
    resolveImportPlace(value) {
      const raw = String(value).trim()
      const numeric = Number(raw)
      if (Number.isFinite(numeric)) {
        const match = this.app.provinces.find(item => Number(item.id) === numeric)
        return match ? match.id : null
      }
      const normalizeName = name => String(name || '').trim().toLowerCase().replace(/^thành phố\s+/, 'tp ')
      const match = this.app.provinces.find(item => normalizeName(item.name) === normalizeName(raw))
      return match ? match.id : null
    },
    state(field) {
      return this.errors[field] ? false : null
    },
    invalidFeedback(field) {
      return this.errors[field] || ''
    },
    signatureState(field) {
      return this.signatureErrors[field] ? false : null
    },
    validateRegisterForm() {
      const sendMethodCount = [
        ...(this.frmData.send_methods_a || []),
        ...(this.frmData.send_methods_b || []),
        ...(this.sendToggleC ? ['CQXLTSCong'] : []),
      ].length
      this.errors = {
        declaration_date: required(this.frmData.declaration_date, 'Vui lòng chọn ngày lập tờ khai'),
        invoice_forms: (this.frmData.invoice_forms || []).length ? null : 'Vui lòng chọn ít nhất một hình thức hóa đơn',
        send_methods: sendMethodCount ? null : 'Vui lòng chọn hình thức gửi dữ liệu hóa đơn điện tử',
        transfer_methods: (this.frmData.transfer_methods || []).length ? null : 'Vui lòng chọn phương thức chuyển dữ liệu',
        invoice_types: (this.frmData.invoice_types || []).length ? null : 'Vui lòng chọn ít nhất một loại hóa đơn sử dụng',
        create_place: required(this.frmData.create_place, 'Vui lòng chọn nơi lập'),
      }
      Object.assign(this.errors, this.validateDeclarationGroups())
      Object.keys(this.errors).forEach(key => {
        if (!this.errors[key]) delete this.errors[key]
      })
      return !hasErrors(this.errors)
    },
    validateDeclarationProfile() {
      const profile = this.declarationProfile
      this.declarationProfileErrors = {}
      const requiredFields = [
        ['companyName', this.$t('registerInvoice.required.companyName')],
        ['companyAddress', this.$t('registerInvoice.required.contactAddress')],
        ['companyEmail', this.$t('registerInvoice.required.contactEmail')],
        ['representName', this.$t('registerInvoice.required.legalName')],
        ['representPhone', this.$t('registerInvoice.required.legalPhone')],
        ['representCitizenIdent', this.$t('registerInvoice.required.citizenId')],
        ['representNationalityCode', this.$t('registerInvoice.required.nationalityCode')],
        ['representNationalityName', this.$t('registerInvoice.required.nationality')],
        ['representDateBirth', this.$t('registerInvoice.required.dateOfBirth')],
        ['representGender', this.$t('registerInvoice.required.gender')],
        ['taxAuthorityCity', this.$t('registerInvoice.required.taxCity')],
        ['taxAuthorityName', this.$t('registerInvoice.required.taxAuthority')]
      ]
      requiredFields.forEach(([field, message]) => {
        if (profile[field] === null || profile[field] === undefined || String(profile[field]).trim() === '') {
          this.$set(this.declarationProfileErrors, field, message)
        }
      })
      if (profile.representNationalityCode && !/^[A-Z]{2}$/.test(profile.representNationalityCode)) {
        this.$set(this.declarationProfileErrors, 'representNationalityCode', this.$t('registerInvoice.nationalityCodeInvalid'))
      }
      return Object.keys(this.declarationProfileErrors).length === 0
    },
    profileState(field) {
      return this.declarationProfileErrors[field] ? false : null
    },
    profileError(field) {
      return this.declarationProfileErrors[field] || ''
    },
    nationalityCodeForName(name) {
      const option = this.nationalityOptions.find(item => item.value === name)
      return option?.code || ''
    },
    onDeclarationNationalityChange(name) {
      this.declarationProfile.representNationalityCode = this.nationalityCodeForName(name)
    },
    validateDeclarationGroups() {
      const errors = {}
      const valueExists = value => value !== null && value !== undefined && String(value).trim() !== ''
      const datePairs = [
        ['fromDate', 'toDate'],
        ['dataFromDate', 'dataToDate'],
        ['authFromDate', 'authToDate']
      ]
      this.declarationGroupKeys.forEach(groupKey => {
        const config = this.declarationGroupConfig(groupKey)
        const rows = Array.isArray(this.frmData[groupKey]) ? this.frmData[groupKey] : []
        rows.forEach((row, index) => {
          if (!row || !Object.values(row).some(valueExists)) return
          ;(config.required || []).forEach(fieldKey => {
            if (!valueExists(row[fieldKey])) {
              const field = (config.fields || []).find(item => item.key === fieldKey)
              errors[`${groupKey}.${index}.${fieldKey}`] = `${config.title} - dòng ${index + 1}: ${field ? field.label : fieldKey} là bắt buộc`
            }
          })
          datePairs.forEach(([fromKey, toKey]) => {
            if (valueExists(row[fromKey]) && valueExists(row[toKey])) {
              const from = new Date(row[fromKey])
              const to = new Date(row[toKey])
              if (!Number.isNaN(from.getTime()) && !Number.isNaN(to.getTime()) && from > to) {
                errors[`${groupKey}.${index}.${toKey}`] = `${config.title} - dòng ${index + 1}: ngày kết thúc phải sau hoặc bằng ngày bắt đầu`
              }
            }
          })
        })
      })
      return errors
    },
    declarationGroupConfig(groupKey) {
      return this.declarationGroups[groupKey] || { fields: [], columns: [], required: [] }
    },
    validateSignatureForm() {
      const from = this.signatureModal.signFromDate ? new Date(this.signatureModal.signFromDate) : null
      const to = this.signatureModal.signToDate ? new Date(this.signatureModal.signToDate) : null
      this.signatureErrors = {
        orgName: required(this.signatureModal.orgName, 'Vui lòng nhập tên tổ chức chứng thực'),
        serialNo: required(this.signatureModal.serialNo, 'Vui lòng nhập số sê-ri chứng thư'),
        signFromDate: required(this.signatureModal.signFromDate, 'Vui lòng chọn ngày bắt đầu'),
        signToDate: firstError([
          required(this.signatureModal.signToDate, 'Vui lòng chọn ngày kết thúc'),
          from && to && from > to ? 'Ngày kết thúc phải sau ngày bắt đầu' : null,
        ]),
      }
      Object.keys(this.signatureErrors).forEach(key => {
        if (!this.signatureErrors[key]) delete this.signatureErrors[key]
      })
      return !hasErrors(this.signatureErrors)
    },
    bootstrap() {
      this.loadProvinces()
      this.loadDeclarationProfileOptions()
      const id = this.$route?.params?.id
      const copyFrom = this.$route?.query?.copyFrom
      if (id) {
        this.frmData.action = 'update'
        this.loadDetail(id)
      } else if (copyFrom) {
        this.frmData.action = 'create'
        this.loadCopy(copyFrom)
      } else {
        this.loadPrefill()
      }
    },
    formatDate(d) {
      if (!d) return ''
      try {
        const dt = typeof d === 'string' ? new Date(d) : d
        const yyyy = dt.getFullYear()
        const mm = String(dt.getMonth() + 1).padStart(2, '0')
        const dd = String(dt.getDate()).padStart(2, '0')
        return `${dd}/${mm}/${yyyy}`
      } catch (e) {
        return String(d)
      }
    },
    normalizeDateInput(value) {
      if (!value) return null
      const text = String(value).trim()
      const iso = text.match(/^(\d{4})-(\d{2})-(\d{2})/)
      if (iso) return `${iso[1]}-${iso[2]}-${iso[3]}`

      const vietnamese = text.match(/^(\d{1,2})[\\/.\-](\d{1,2})[\\/.\-](\d{4})$/)
      if (vietnamese) {
        return `${vietnamese[3]}-${vietnamese[2].padStart(2, '0')}-${vietnamese[1].padStart(2, '0')}`
      }

      return null
    },
    genderText(v) {
      if (v === null || v === undefined) return ''
      const map = { 'M': 'Nam', 'F': 'Nữ', 'O': 'Khác', 1: 'Nam', 0: 'Nữ' }
      return map[v] || (String(v).toLowerCase() === 'male' ? 'Nam' : String(v).toLowerCase() === 'female' ? 'Nữ' : 'Khác')
    },
    async loadProvinces() {
      try {
        const { data } = await axios.get('/provinces')
        this.app.provinces = Array.isArray(data) ? data : []
      } catch (e) {
        this.app.provinces = []
      }
    },
    async loadDeclarationProfileOptions() {
      try {
        const { data } = await axios.get('/register-invoices/declaration-profile/options')
        this.taxAuthorityCityOptions = Array.isArray(data?.cities) ? data.cities : []
        if (this.declarationProfile.taxAuthorityCity) await this.loadDeclarationAuthorities(true)
      } catch (e) {
        this.taxAuthorityCityOptions = []
        this.taxAuthorityNameOptions = []
      }
    },
    async loadDeclarationAuthorities(keepSelection = false) {
      const selectedAuthority = keepSelection ? this.declarationProfile.taxAuthorityName : null
      this.declarationProfile.taxAuthorityName = null
      this.taxAuthorityNameOptions = []
      if (!this.declarationProfile.taxAuthorityCity) return
      try {
        const { data } = await axios.get('/register-invoices/declaration-profile/authorities', {
          params: { parentCode: this.declarationProfile.taxAuthorityCity }
        })
        this.taxAuthorityNameOptions = Array.isArray(data) ? data : []
        if (selectedAuthority != null && this.taxAuthorityNameOptions.some(item => Number(item.value) === Number(selectedAuthority))) {
          this.declarationProfile.taxAuthorityName = selectedAuthority
        }
      } catch (e) {
        this.taxAuthorityNameOptions = []
      }
    },
    async openDeclarationProfileModal() {
      await this.loadPrefill()
      if (this.declarationProfile.taxAuthorityCity) await this.loadDeclarationAuthorities(true)
      this.declarationProfileErrors = {}
      this.$refs.declarationProfileModal.show()
    },
    async saveDeclarationProfile() {
      if (!this.validateDeclarationProfile()) return
      this.declarationProfileSaving = true
      try {
        await axios.post('/register-invoices/declaration-profile', this.declarationProfile, { successMessage: this.$t('registerInvoice.savedProfile') })
        await this.loadPrefill()
        this.$refs.declarationProfileModal.hide()
      } catch (e) {
        const response = e?.response?.data
        if (e?.response?.status === 422) {
          this.declarationProfileErrors = response?.errors || {}
          toastError(response?.message || 'Thông tin Hồ sơ chưa đầy đủ.', 'REGISTER_PROFILE_INVALID')
        }
      } finally {
        this.declarationProfileSaving = false
      }
    },
    async loadPrefill() {
      try {
        const { data } = await axios.get('/register-invoices/prefill')
        const comp = data.company || {}
        const legal = data.legalRepresentative || data.legalRep || {}
        this.company.address = comp.address || data.contactAddress || ''
        this.company.email = comp.email || data.contactEmail || ''
        this.company.name = comp.name || data.companyName || ''
        this.company.tax_code = comp.taxCode || data.taxCode || ''
        this.legalRep.fullname = legal.fullname || data.legalFullname || ''
        this.legalRep.phone = legal.phone || data.legalPhone || ''
        this.legalRep.citizen_id = legal.citizen_id || legal.citizenId || data.legalCitizenId || ''
        this.legalRep.passport_no = legal.passport_no || legal.passportNo || data.legalPassportNo || ''
        this.legalRep.nationality_code = legal.nationality_code || legal.nationalityCode || data.legalNationalityCode || ''
        this.legalRep.nationality_name = legal.nationality_name || legal.nationalityName || data.legalNationalityName || ''
        this.legalRep.date_of_birth = legal.date_of_birth || legal.dateOfBirth || data.legalDateOfBirth || null
        this.legalRep.gender = legal.gender != null ? legal.gender : (data.legalGender != null ? data.legalGender : null)
        this.frmData.tax_authority_name = data.taxAuthorityName || ''
        this.declarationProfile = {
          companyName: this.company.name,
          companyAddress: this.company.address,
          companyEmail: this.company.email,
          representName: this.legalRep.fullname,
          representPhone: this.legalRep.phone,
          representCitizenIdent: this.legalRep.citizen_id,
          representNationalityName: this.legalRep.nationality_name,
          representNationalityCode: this.nationalityCodeForName(this.legalRep.nationality_name) || this.legalRep.nationality_code,
          representDateBirth: this.legalRep.date_of_birth,
          representGender: this.legalRep.gender,
          taxAuthorityCity: data.taxAuthorityCityCode || null,
          taxAuthorityName: data.taxAuthorityNameCode || null
        }
        if (!this.frmData.create_date) this.frmData.create_date = this.frmData.declaration_date
      } catch (e) {}
    },
    async loadDetail(id) {
      this.btnLoading = true
      try {
        const { data } = await axios.get(`/register-invoices/${id}`)
        this.applyDetail(data)
        // Tải lại dữ liệu gợi ý để hiển thị thông tin pháp lý của công ty hiện tại
        await this.loadPrefill()
      } catch (e) {
        // Lỗi đã được handler toàn cục xử lý
      } finally {
        this.btnLoading = false
      }
    },
    async loadCopy(id) {
      this.btnLoading = true
      try {
        const { data } = await axios.get(`/register-invoices/${id}`)
        this.applyDetail(data)

        // Bản sao phải là một tờ khai mới, không được dùng lại định danh,
        // chữ ký hoặc trạng thái truyền nhận của tờ khai nguồn.
        this.frmData = {
          ...this.frmData,
          action: 'create',
          declaration_date: new Date().toISOString().substring(0, 10),
          signature: null,
          signed_xml: null,
          date_sign: null,
          status: 0
        }
        await this.loadPrefill()
      } catch (e) {
        // Lỗi đã được handler toàn cục xử lý
      } finally {
        this.btnLoading = false
      }
    },
    // Chuẩn hóa dữ liệu backend về dạng giao diện đang dùng
    normalizeArray(raw, mapDict) {
      let arr = []
      if (Array.isArray(raw)) arr = raw
      else if (typeof raw === 'string' && raw.trim()) {
        try {
          let p = JSON.parse(raw)
          // Xử lý JSON bị encode hai lần: nếu kết quả là chuỗi thì parse thêm lần nữa
          if (typeof p === 'string' && p.trim()) {
            try { p = JSON.parse(p) } catch {}
          }
          arr = Array.isArray(p) ? p : []
        } catch { arr = [] }
      } else if (raw && typeof raw === 'object') {
        arr = [raw]
      }
      // Ánh xạ sang mã giao diện nếu có dict
      if (mapDict && Array.isArray(arr)) {
        return arr.map(item => {
          if (typeof item === 'string') return mapDict[item] || item
          if (item && typeof item === 'object') {
            const code = item.code || item.value || item.id || item.type || item.kind
            return mapDict[code] || code
          }
          return item
        }).filter(Boolean)
      }
      return arr
    },
    normalizeInvoiceForms(raw) {
      // Phía backend có thể dùng các mã CMa, KCMa, CMTMTTien; đồng bộ về cùng kiểu
      const dict = { CMa: 'CMa', KCMa: 'KCMa', CMTMTTien: 'CMTMTTien', KCMTMTTien: 'KCMTMTTien', 'CO_MA': 'CMa', 'KHONG_MA': 'KCMa', 'MA_MAY_TINH_TIEN': 'CMTMTTien', 'KHONG_MA_MAY_TINH_TIEN': 'KCMTMTTien' }
      return Array.from(new Set(this.normalizeArray(raw, dict)))
    },
    normalizeInvoiceTypes(raw) {
      const dict = {
        HDGTGT: 'HDGTGT', HDGTGTTHBLai: 'HDGTGTTHBLai', HDGTGT_BienLai: 'HDGTGTTHBLai',
        HDBHang: 'HDBHang', HDBHTHBLai: 'HDBHTHBLai', HDBHang_BienLai: 'HDBHTHBLai',
        HDTMai: 'HDTMai', HDThuongMai: 'HDTMai', HDNCCNNgoai: 'HDNCCNNgoai', HDBTSCong: 'HDBTSCong',
        HDBHDTQGia: 'HDBHDTQGia', HDKhac: 'HDKhac', CTu: 'CTu'
      }
      return Array.from(new Set(this.normalizeArray(raw, dict)))
    },
    normalizeTransferMethods(raw) {
      const dict = { CDDu: 'CDDu', CDLTHDThu: 'CDLTHDThu', CBTHop: 'CBTHop', CTTCTGDich: 'CTTCTGDich', 'CHUYEN_DAY_DU': 'CDDu', 'TONG_HOP_DOANH_THU': 'CDLTHDThu', 'BANG_TONG_HOP': 'CBTHop', 'CHI_TIET_GIAO_DICH': 'CTTCTGDich' }
      return Array.from(new Set(this.normalizeArray(raw, dict)))
    },
    normalizeDeclarationRows(raw) {
      return this.normalizeArray(raw).map(item => {
        if (typeof item !== 'string') return item
        try {
          const parsed = JSON.parse(item)
          return typeof parsed === 'string' ? JSON.parse(parsed) : parsed
        } catch {
          return null
        }
      }).filter(item => item && typeof item === 'object' && !Array.isArray(item)).map(item => {
        const normalized = { ...item }
        const dateKeys = ['fromDate', 'toDate', 'dataFromDate', 'dataToDate', 'authFromDate', 'authToDate']
        dateKeys.forEach(key => {
          if (normalized[key]) normalized[key] = this.normalizeDateInput(normalized[key])
        })
        return normalized
      })
    },
    normalizeSendMethods(raw) {
      const result = { a: [], b: [], c: [] }
      let parsed = raw
      if (typeof parsed === 'string' && parsed.trim()) {
        try { parsed = JSON.parse(parsed) } catch { parsed = [] }
      }
      if (Array.isArray(parsed) && parsed.length === 1 && typeof parsed[0] === 'string') {
        try { parsed = JSON.parse(parsed[0]) } catch {}
      }
      if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
        result.a = this.normalizeArray(parsed.a).filter(code => code !== 'NNTKTDNUBND')
        result.b = this.normalizeArray(parsed.b).filter(code => code !== 'NNTKTDNUBND')
        result.c = this.normalizeArray(parsed.c).filter(code => code !== 'NNTKTDNUBND')
        return result
      }
      const codes = Array.isArray(parsed) ? parsed : []
      codes.forEach(code => {
        const value = typeof code === 'string' ? code : code && (code.code || code.value)
        if (!value) return
        if (value === 'NNTKTDNUBND') return
        if (value === 'NNTDBKKhan') result.a.push(value)
        else if (value === 'CQXLTSCong' || value === 'CQT') result.c.push(value)
        else result.b.push(value)
      })
      return result
    },
    normalizeDigitalCertificates(raw) {
      let arr = []
      
      if (Array.isArray(raw)) {
        // Xử lý mảng có thể chứa chuỗi hoặc object
        for (const item of raw) {
          if (typeof item === 'string' && item.trim()) {
            try {
              // Thử parse JSON trước
              const parsed = JSON.parse(item)
              arr.push(parsed)
            } catch {
              // Xử lý định dạng sai {key=value}
              arr.push(this.parseKeyValueString(item))
            }
          } else if (item && typeof item === 'object') {
            arr.push(item)
          }
        }
      } else if (typeof raw === 'string' && raw.trim()) {
        try {
          let p = JSON.parse(raw)
          if (typeof p === 'string' && p.trim()) {
            try { p = JSON.parse(p) } catch {}
          }
          if (Array.isArray(p)) {
            arr = p
          } else {
            arr = [p]
          }
        } catch {
          // Xử lý dữ liệu sai định dạng như "[{orgName=VNPT, serialNo=123, ...}]"
          arr = [this.parseKeyValueString(raw)]
        }
      } else if (raw && typeof raw === 'object') {
        arr = [raw]
      }
      
      const result = arr.map(x => {
        if (!x || typeof x !== 'object') return null
        
        // Xử lý cả camelCase và snake_case, kèm các key sai định dạng
        const orgName = x.orgName || x.org_name || x.organizationName || x.organization_name || ''
        const serialNo = x.serialNo || x.serial_no || x.serial || x.serialNumber || ''
        const signFromDate = this.normalizeDateInput(x.signFromDate || x.sign_from_date || x.from || x.fromDate || null)
        const signToDate = this.normalizeDateInput(x.signToDate || x.sign_to_date || x.to || x.toDate || null)
        
        // Xử lý sigRegMethod với nhiều định dạng
        let sigRegMethod = x.sigRegMethod || x.sig_reg_method || x.method || x.regMethod || 1
        if (typeof sigRegMethod === 'string') {
          const methodStr = sigRegMethod.toUpperCase()
          if (methodStr === 'EXTEND' || methodStr === 'GIA_HAN') sigRegMethod = 2
          else if (methodStr === 'STOP' || methodStr === 'NGUNG_SU_DUNG') sigRegMethod = 3
          else sigRegMethod = parseInt(sigRegMethod) || 1
        } else if (typeof sigRegMethod !== 'number') {
          sigRegMethod = 1
        }
        
        return {
          orgName,
          serialNo,
          signFromDate,
          signToDate,
          sigRegMethod
        }
      }).filter(x => x !== null)
      
      return result
    },
    normalizeProviders(raw) {
      let arr = []
      if (Array.isArray(raw)) {
        arr = raw.map(item => {
          if (typeof item !== 'string') return item
          try { return JSON.parse(item) } catch { return this.parseKeyValueString(item) }
        })
      } else if (typeof raw === 'string' && raw.trim()) {
        try {
          const parsed = JSON.parse(raw)
          arr = Array.isArray(parsed) ? parsed : [parsed]
        } catch {
          arr = [this.parseKeyValueString(raw)]
        }
      } else if (raw && typeof raw === 'object') {
        arr = [raw]
      }

      return arr.map(item => {
        if (!item || typeof item !== 'object') return null
        return {
          orgName: item.orgName || item.organName || item.name || item.label || '',
          taxCode: item.taxCode || item.organTaxCode || item.code || item.MSTTCGP || item.MSTTCTN || '',
          fromDate: this.normalizeDateInput(item.fromDate || item.organFromDate || item.from || item.TNgay),
          toDate: this.normalizeDateInput(item.toDate || item.organToDate || item.to || item.DNgay),
          note: item.note || item.GChu || ''
        }
      }).filter(item => item && (item.orgName || item.taxCode))
    },
    parseKeyValueString(str) {
      const obj = {}
      try {
        // Bỏ cặp ngoặc nhọn ngoài cùng nếu có
        let cleanStr = str.trim().replace(/^{|}$/g, '')
        
        // Tách theo dấu phẩy nhưng cẩn thận với dấu phẩy trong giá trị
        const pairs = []
        let current = ''
        let depth = 0
        
        for (let i = 0; i < cleanStr.length; i++) {
          const char = cleanStr[i]
          if (char === '{') depth++
          else if (char === '}') depth--
          else if (char === ',' && depth === 0) {
            pairs.push(current.trim())
            current = ''
            continue
          }
          current += char
        }
        if (current.trim()) pairs.push(current.trim())
        
        pairs.forEach(pair => {
          const equalIndex = pair.indexOf('=')
          if (equalIndex > 0) {
            const key = pair.substring(0, equalIndex).trim()
            const value = pair.substring(equalIndex + 1).trim()
            obj[key] = value
          }
        })
      } catch (e) {
        console.error('Error parsing key-value string:', e)
      }
      
      return obj
    },
    applyDetail(data) {
      const val = (obj, keys, def) => {
        for (const k of keys) {
          if (obj && typeof obj[k] !== 'undefined' && obj[k] !== null) return obj[k]
        }
        return def
      }
      const sendParsed = this.normalizeSendMethods(val(data, ['send_methods', 'sendMethods'], null))
      const createPlaceRaw = val(data, ['create_place','createPlace'], '')
      const createPlaceNum = createPlaceRaw === '' || createPlaceRaw == null ? '' : Number(createPlaceRaw)
      const sigInfo = val(data, ['signature','signatureInfo','signature_info'], null)
      let signatureData = sigInfo
      if (typeof signatureData === 'string') {
        try { signatureData = JSON.parse(signatureData) } catch { /* giữ chuỗi cũ nếu không phải JSON */ }
      }
      const signatureName = signatureData && typeof signatureData === 'object'
        ? (signatureData.name || signatureData.orgName || signatureData.taxcode || signatureData.taxCode || '')
        : String(signatureData || '')
      const signatureObj = signatureName ? { name: signatureName } : null
      const dateSign = val(data, ['date_sign','dateSign','signatureDate','signDate','sign_date'], null)
      this.frmData = {
        ...this.frmData,
        action: 'update',
        declaration_type: Number(val(data, ['declaration_type','declarationType'], 1)) || 1,
        form_pattern: val(data, ['form_pattern','formPattern'], '01/ĐKTĐ-HĐĐT'),
        declaration_date: val(data, ['declaration_date','declarationDate'], this.frmData.declaration_date),
        tax_authority_name: val(data, ['tax_authority_name','taxAuthorityName'], ''),
        tax_authority_code: val(data, ['tax_authority_code','taxAuthorityCode'], ''),
        invoice_forms: this.normalizeInvoiceForms(val(data, ['invoice_forms','invoiceForms'], [])),
        send_methods_a: this.normalizeArray(val(sendParsed, ['a'], [])),
        send_methods_b: this.normalizeArray(val(sendParsed, ['b'], [])),
        transfer_methods: this.normalizeTransferMethods(val(data, ['transfer_methods','transferMethods'], [])),
        invoice_types: this.normalizeInvoiceTypes(val(data, ['invoice_types','invoiceTypes'], [])),
        digital_certificates: this.normalizeDigitalCertificates(val(data, ['digital_certificates','digitalCertificates'], [])),
        solution_providers: this.normalizeProviders(val(data, ['solution_providers','solutionProviders'], [])),
        transmit_providers: this.normalizeProviders(val(data, ['transmit_providers','transmitProviders'], [])),
        invoice_suspend: this.normalizeDeclarationRows(val(data, ['invoice_suspend', 'invoiceSuspend'], [])),
        dependent_units: this.normalizeDeclarationRows(val(data, ['dependent_units', 'dependentUnits'], [])),
        authorized_lookup_units: this.normalizeDeclarationRows(val(data, ['authorized_lookup_units', 'authorizedLookupUnits'], [])),
        integrated_documents: this.normalizeDeclarationRows(val(data, ['integrated_documents', 'integratedDocuments'], [])),
        create_place: createPlaceNum,
        signature: signatureObj,
        signed_xml: val(data, ['signed_xml','signedXml'], null),
        date_sign: dateSign,
        status: Number(val(data, ['status'], this.frmData.status)) || 0
      }
      this.sendToggleC = Array.isArray(sendParsed.c) && sendParsed.c.length > 0
    },
    async onSubmit() {
      if (!this.validateDeclarationProfile()) {
        toastWarning(this.$t('registerInvoice.profileRequired'), 'REGISTER_PROFILE_REQUIRED')
        this.$refs.declarationProfileModal.show()
        return
      }
      if (!this.validateRegisterForm()) {
        this.$bvToast && this.$bvToast.toast(firstError(Object.values(this.errors)) || this.$t('registerInvoice.checkForm'), { title: this.$t('registerInvoice.inputError'), variant: 'danger', solid: true })
        return
      }
      this.btnLoading = true
      try {
        const payload = this.buildPayload()
        if (this.frmData.action === 'update') {
          await axios.put(`/register-invoices/${this.$route.params.id}/get`, payload, { successMessage: 'Đã cập nhật tờ khai thành công' })
        } else {
          const { data } = await axios.post('/register-invoices', payload, { successMessage: 'Đã tạo tờ khai thành công' })
          this.$router.push({ name: 'CustomerRegisterInvoiceEdit', params: { id: data.id } })
        }
      } catch (e) {
        if (e?.response?.status === 422) {
          this.declarationProfileErrors = e?.response?.data?.errors || {}
          toastError(e?.response?.data?.message || 'Thông tin Hồ sơ chưa đầy đủ.', 'REGISTER_PROFILE_INVALID')
          this.$refs.declarationProfileModal.show()
        }
      } finally {
        this.btnLoading = false
      }
    },
    buildPayload() {
      const digitalCertificates = (this.frmData.digital_certificates || []).map(x => ({
        orgName: x.orgName,
        serialNo: x.serialNo,
        signFromDate: x.signFromDate,
        signToDate: x.signToDate,
        sigRegMethod: (typeof x.sigRegMethod === 'number' ? x.sigRegMethod : parseInt(x.sigRegMethod) || 1)
      }))
      const mapProvider = x => ({
        organName: x.orgName,
        organTaxCode: x.taxCode,
        organFromDate: x.fromDate,
        organToDate: x.toDate || null,
        note: x.note || ''
      })
      return {
        declarationType: this.frmData.declaration_type,
        formPattern: this.frmData.form_pattern,
        declarationDate: this.frmData.declaration_date,
        createPlace: this.frmData.create_place,
        invoiceForms: this.frmData.invoice_forms,
        invoiceTypes: this.frmData.invoice_types,
        sendMethods: { a: this.frmData.send_methods_a, b: this.frmData.send_methods_b, c: this.sendToggleC ? ['CQXLTSCong'] : [] },
        transferMethods: this.frmData.transfer_methods,
        digitalCertificates,
        solutionProviders: (this.frmData.solution_providers || []).map(mapProvider),
        transmitProviders: (this.frmData.transmit_providers || []).map(mapProvider),
        invoiceSuspend: this.frmData.invoice_suspend || [],
        dependentUnits: this.frmData.dependent_units || [],
        authorizedLookupUnits: this.frmData.authorized_lookup_units || [],
        integratedDocuments: this.frmData.integrated_documents || []
      }
    },
    async sendData() {
      if (!this.$route?.params?.id) return
      const id = this.$route.params.id
      try {
        let ok = true
        if (typeof window.$?.confirm === 'function') {
          ok = await new Promise(resolve => {
            window.$.confirm({
              title: 'Xác nhận gửi tờ khai',
              content: 'Xác nhận gửi tờ khai lên Cơ quan thuế',
              theme: 'bootstrap',
              type: 'blue',
              icon: 'fas fa-paper-plane',
              animation: 'zoom',
              closeAnimation: 'scale',
              boxWidth: '420px',
              useBootstrap: true,
              backgroundDismiss: true,
              escapeKey: 'cancel',
              buttons: {
                cancel: { text: 'Hủy', btnClass: 'btn-light', action: function(){ resolve(false) } },
                ok: { text: 'Gửi', btnClass: 'btn-primary', action: function(){ resolve(true) } }
              }
            })
          })
        } else {
          ok = window.confirm('Xác nhận gửi tờ khai lên Cơ quan thuế?')
        }
        if (!ok) return
        this.btnLoading = true
        await axios.post(`/register-invoices/${id}/send`, null, { successMessage: 'Đã gửi tờ khai lên Cơ quan thuế' })
        await this.loadDetail(id)
        this.pollTaxStatus(id)
      } catch (e) {
        // Toast lỗi đã được axios plugin xử lý toàn cục
      } finally {
        this.btnLoading = false
      }
    },
    pollTaxStatus(id) {
      let tries = 0
      let notifiedReceive = false
      let notifiedAccept = false
      const timer = setInterval(async () => {
        try {
          tries++
          const { data } = await axios.get(`/register-invoices/${id}`)
          const status = Number(data?.status)
          if (!notifiedReceive && (status === 3 || status === 4)) {
            notifiedReceive = true
            if (status === 4) {
              toastSuccess('Cơ quan thuế đã tiếp nhận tờ khai')
            } else {
              toastWarning('Cơ quan thuế không tiếp nhận tờ khai', `register-receive-${id}`)
            }
          }
          if (!notifiedAccept && (status === 5 || status === 6)) {
            notifiedAccept = true
            if (status === 6) {
              toastSuccess('Cơ quan thuế đã chấp nhận tờ khai')
            } else {
              toastError('Cơ quan thuế không chấp nhận tờ khai', `register-accept-${id}`)
            }
          }
          // Cập nhật UI detail
          this.applyDetail(data)
          // Dừng khi cả hai thông báo hoàn tất hoặc hết thời gian chờ
          if ((notifiedReceive && notifiedAccept) || tries >= 10) {
            clearInterval(timer)
          }
        } catch (err) {
          if (tries >= 10) clearInterval(timer)
        }
      }, 2000)
    },
    goBack() {
      // Quay lại route danh sách một cách rõ ràng
      if (this.$router) {
        this.$router.push({ name: 'registers-invoice' })
      } else if (window && typeof window.location !== 'undefined') {
        window.location.href = '/register/invoice/list'
      }
    },
    async onSignature(method = 'usb-token') {
      try {
        if (method !== 'usb-token') throw new Error('Chưa hỗ trợ kiểu ký số này')
        const id = this.$route?.params?.id
        if (!id) return
        const ok = await confirmUsbTokenSignature(`Bạn có chắc chắn muốn ký số tờ khai #${id} bằng USB token?`)
        if (!ok) return
        this.btnSignature = true
        const { data: prepare } = await axios.post(`/register-invoices/${id}/sign-token/prepare`)
        const hash = prepare?.hash || null
        if (!hash) throw new Error('Không tạo được mã hash ký số')
        this.launchPasigner(hash)
        toastSuccess('Đã gửi yêu cầu đến ứng dụng ký số USB token')
        this.pollSignatureResult(hash, id)
      } catch (e) {
        const message = e?.response?.data?.message || e?.message || 'Không thể ký số tờ khai bằng USB token'
        toastError(message, 'REGISTER_TOKEN_SIGN')
      } finally {
        this.btnSignature = false
      }
    },
    launchPasigner(hash) {
      const pid = this.IdProcess(6)
      const jsonData = {
        src: 'web',
        action: 'signature',
        pid: pid,
        data: {
          hash: hash,
          domain: window.location.hostname
        }
      }
      location.href =
        'pasigner://' +
        encodeURIComponent(JSON.stringify(jsonData))
    },
    pollSignatureResult(hash, id) {
      if (this.signaturePollCancel) this.signaturePollCancel()
      this.signaturePollCancel = startSignaturePolling({
        checkStatus: async () => {
          const { data } = await axios.get(`/register-invoices/${id}/sign-token/status`, {
            params: { hash },
            meta: { suppressGlobalErrorToast: true }
          })
          return data
        },
        onSigned: async () => {
          this.signaturePollCancel = null
          toastSuccess('Ký số tờ khai thành công')
          await this.loadDetail(id)
        },
        onFailed: () => {
          this.signaturePollCancel = null
          toastWarning('P.A Signer không trả về dữ liệu tờ khai hợp lệ. Vui lòng ký lại.')
        },
        onTimeout: () => {
          this.signaturePollCancel = null
          toastWarning('Chưa nhận được dữ liệu ký tờ khai. Hãy kiểm tra P.A Signer hoặc thử lại.')
        }
      })
    },
    IdProcess(length) {
      let result = ''
      const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'
      for (let i = 0; i < length; i += 1) {
        result += chars.charAt(Math.floor(Math.random() * chars.length))
      }
      return result
    },
    showSignatureModal(index) {
      if (index !== false && index != null) {
        const v = this.frmData.digital_certificates[index]
        this.signatureModal = {
          index,
          orgName: v.orgName,
          serialNo: v.serialNo,
          signFromDate: v.signFromDate,
          signToDate: v.signToDate,
          sigRegMethod: (typeof v.sigRegMethod === 'number' ? v.sigRegMethod : parseInt(v.sigRegMethod) || 1)
        }
      } else {
        this.signatureModal = {
          index: false,
          orgName: '',
          serialNo: '',
          signFromDate: null,
          signToDate: null,
          sigRegMethod: 1
        }
      }
      this.signatureErrors = {}
      this.$refs.modalSignature.show()
    },
    closeSignatureModal() {
      this.$refs.modalSignature.hide()
    },
    onSignatureModalHidden() {
      // Chưa cần dọn dữ liệu khi đóng hộp thoại
    },
    onSubmitSignature() {
      if (!this.validateSignatureForm()) {
        this.$bvToast && this.$bvToast.toast(firstError(Object.values(this.signatureErrors)) || this.$t('registerInvoice.signatureCheck'), { title: this.$t('registerInvoice.inputError'), variant: 'danger', solid: true })
        return
      }
      const payload = { ...this.signatureModal }
      const entry = {
        orgName: payload.orgName,
        serialNo: payload.serialNo,
        signFromDate: this.normalizeDateInput(payload.signFromDate),
        signToDate: this.normalizeDateInput(payload.signToDate),
        sigRegMethod: (typeof payload.sigRegMethod === 'number' ? payload.sigRegMethod : parseInt(payload.sigRegMethod) || 1)
      }
      if (payload.index !== false && payload.index != null) {
        this.$set(this.frmData.digital_certificates, payload.index, entry)
      } else {
        this.frmData.digital_certificates.push(entry)
      }
      this.closeSignatureModal()
    },
    onDeleteSignature(index) {
      this.frmData.digital_certificates.splice(index, 1)
    },
    providerState(field) {
      return this.providerErrors[field] ? false : null
    },
    showProviderModal(type, index) {
      const rows = type === 'solution' ? this.frmData.solution_providers : this.frmData.transmit_providers
      if (index !== false && index != null) {
        const row = rows[index]
        const selected = (type === 'solution' ? this.solutionProviderOptions : this.transmitProviderOptions)
          .find(item => item.code === row.taxCode) || { label: row.orgName, code: row.taxCode }
        this.providerModal = {
          type,
          index,
          provider: selected,
          orgName: row.orgName,
          taxCode: row.taxCode,
          fromDate: row.fromDate,
          toDate: row.toDate
        }
      } else {
        this.providerModal = {
          type,
          index: false,
          provider: null,
          orgName: '',
          taxCode: '',
          fromDate: null,
          toDate: null
        }
      }
      this.providerErrors = {}
      this.$refs.modalProvider.show()
    },
    onProviderSelected(provider) {
      this.providerModal.orgName = provider ? provider.label : ''
      this.providerModal.taxCode = provider ? provider.code : ''
    },
    validateProviderForm() {
      const from = this.providerModal.fromDate ? new Date(this.providerModal.fromDate) : null
      const to = this.providerModal.toDate ? new Date(this.providerModal.toDate) : null
      this.providerErrors = {
        provider: required(this.providerModal.provider || this.providerModal.orgName, 'Vui lòng chọn tổ chức'),
        fromDate: required(this.providerModal.fromDate, 'Vui lòng chọn ngày bắt đầu'),
        toDate: from && to && from > to ? 'Ngày kết thúc phải sau ngày bắt đầu' : null
      }
      Object.keys(this.providerErrors).forEach(key => {
        if (!this.providerErrors[key]) delete this.providerErrors[key]
      })
      return !hasErrors(this.providerErrors)
    },
    onSubmitProvider() {
      if (!this.validateProviderForm()) return
      const entry = {
        orgName: this.providerModal.orgName,
        taxCode: this.providerModal.taxCode,
        fromDate: this.normalizeDateInput(this.providerModal.fromDate),
        toDate: this.normalizeDateInput(this.providerModal.toDate),
        note: ''
      }
      const rows = this.providerModal.type === 'solution' ? this.frmData.solution_providers : this.frmData.transmit_providers
      if (this.providerModal.index !== false && this.providerModal.index != null) {
        this.$set(rows, this.providerModal.index, entry)
      } else {
        rows.push(entry)
      }
      this.closeProviderModal()
    },
    closeProviderModal() {
      this.$refs.modalProvider.hide()
    },
    onProviderModalHidden() {
      this.providerErrors = {}
    },
    onDeleteProvider(type, index) {
      const rows = type === 'solution' ? this.frmData.solution_providers : this.frmData.transmit_providers
      rows.splice(index, 1)
    },
    getEmptyDeclarationGroupRow(groupKey) {
      const row = {}
      this.declarationGroupConfig(groupKey).fields.forEach(field => {
        row[field.key] = field.type === 'textarea' ? '' : null
      })
      return row
    },
    showDeclarationGroupModal(groupKey, index) {
      const config = this.declarationGroupConfig(groupKey)
      const rows = Array.isArray(this.frmData[groupKey]) ? this.frmData[groupKey] : []
      const source = index !== false && index != null ? rows[index] : null
      const row = { ...this.getEmptyDeclarationGroupRow(groupKey), ...(source || {}) }
      if (groupKey === 'integrated_documents' && row.formNo !== null && row.formNo !== undefined && row.formNo !== '') {
        row.formNo = String(row.formNo)
      }
      this.modalDeclarationGroup = {
        groupKey,
        title: `${index !== false && index != null ? 'Cập nhật' : 'Thêm'} ${config.title.toLowerCase()}`,
        index: index !== false && index != null ? index : false,
        fields: config.fields,
        row
      }
      this.$refs.modalDeclarationGroup.show()
    },
    closeDeclarationGroupModal() {
      this.$refs.modalDeclarationGroup.hide()
    },
    onDeclarationGroupModalHidden() {
      this.modalDeclarationGroup = {
        groupKey: null,
        title: '',
        index: false,
        fields: [],
        row: {}
      }
    },
    saveDeclarationGroupRow() {
      const groupKey = this.modalDeclarationGroup.groupKey
      if (!groupKey) return
      const row = { ...this.modalDeclarationGroup.row }
      if (!Object.values(row).some(value => value !== null && value !== undefined && String(value).trim() !== '')) {
        this.$bvToast && this.$bvToast.toast(this.$t('registerInvoice.enterBeforeSave'), { title: this.$t('registerInvoice.inputError'), variant: 'warning', solid: true })
        return
      }
      if (!Array.isArray(this.frmData[groupKey])) this.$set(this.frmData, groupKey, [])
      if (this.modalDeclarationGroup.index !== false) {
        this.$set(this.frmData[groupKey], this.modalDeclarationGroup.index, row)
      } else {
        this.frmData[groupKey].push(row)
      }
      this.closeDeclarationGroupModal()
    },
    deleteDeclarationGroupRow(groupKey, index) {
      if (Array.isArray(this.frmData[groupKey])) this.frmData[groupKey].splice(index, 1)
    },
    displayDeclarationValue(column, row) {
      const value = row && row[column.key]
      if (column.type === 'date') return this.formatDate(value)
      if (column.key === 'invoiceSalePurchase') {
        const options = this.declarationGroups.authorized_lookup_units.fields
          .find(field => field.key === 'invoiceSalePurchase')?.options || []
        const option = options.find(item => String(item.value) === String(value))
        return option && option.value !== null ? option.text : (value || '—')
      }
      return value || '—'
    },
    getNameRegMethod(code) {
      const n = (typeof code === 'number' || /^\d+$/.test(String(code))) ? Number(code) : null
      if (n === 1) return 'Thêm mới'
      if (n === 2) return 'Gia hạn'
      if (n === 3) return 'Ngừng sử dụng'
      return '—'
    },
  }
}
</script>

<style scoped>
.register-import-actions {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

/* Căn chỉnh các dòng văn bản chỉ đọc */
.form-control-plaintext {
  padding-left: 0;
  margin-bottom: 0.25rem;
}
.v-select { width: 100%; }

.declaration-select ::v-deep .vs__dropdown-menu {
  max-width: 100%;
  min-width: 100%;
  overflow-x: hidden;
}

.declaration-select ::v-deep .vs__dropdown-option {
  overflow-wrap: anywhere;
  white-space: normal;
  line-height: 1.35;
}

.declaration-select ::v-deep .vs__selected {
  max-width: calc(100% - 24px);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.signature-section-heading {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: space-between;
  margin-bottom: 8px;
}

.signature-section-heading label {
  margin-bottom: 0;
}

.signature-add-btn {
  text-decoration: none;
  white-space: nowrap;
}

.provider-section-heading {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: space-between;
  margin-bottom: 8px;
}

.provider-section-heading label {
  margin-bottom: 0;
}

.provider-add-btn {
  text-decoration: none;
  white-space: nowrap;
}

.provider-table-wrap {
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  overflow-x: auto;
  overflow-y: hidden;
}

#app .register-invoice-create .provider-table {
  margin-bottom: 0;
  min-width: 900px;
  table-layout: fixed;
}

#app .register-invoice-create .provider-table th,
#app .register-invoice-create .provider-table td {
  overflow-wrap: anywhere;
  white-space: normal;
  word-break: break-word;
}

#app .register-invoice-create .provider-table th {
  line-height: 1.35;
  padding: 10px 8px;
}

.provider-col-index { width: 54px; }
.provider-col-name { width: 290px; }
.provider-col-tax { width: 180px; }
.provider-col-period { width: 220px; }
.provider-col-date { width: 110px; }
.provider-col-actions { width: 100px; }
.provider-text-cell { min-width: 0; }

.provider-table-actions {
  align-items: center;
  display: inline-flex;
  gap: 2px;
  justify-content: center;
}

#app .register-invoice-create .provider-table-actions .btn {
  min-width: 32px;
  padding-left: 6px;
  padding-right: 6px;
}

.signature-table-wrap {
  border: 1px solid #dbe3ef;
  border-radius: 8px;
  overflow-x: auto;
  overflow-y: hidden;
}

#app .register-invoice-create .signature-table {
  margin-bottom: 0;
  min-width: 900px;
  table-layout: fixed;
}

#app .register-invoice-create .signature-table th,
#app .register-invoice-create .signature-table td {
  overflow-wrap: anywhere;
  white-space: normal;
  word-break: break-word;
}

#app .register-invoice-create .signature-table th {
  line-height: 1.35;
  padding: 10px 8px;
}

.signature-col-index {
  width: 54px;
}

.signature-col-org {
  width: 255px;
}

.signature-col-serial {
  width: 165px;
}

.signature-col-period {
  width: 220px;
}

.signature-col-date {
  width: 110px;
}

.signature-col-method {
  width: 160px;
}

.signature-col-actions {
  width: 86px;
}

.signature-text-cell {
  min-width: 0;
}

.signature-table-actions {
  align-items: center;
  display: inline-flex;
  gap: 2px;
  justify-content: center;
}

#app .register-invoice-create .signature-table-actions .btn {
  min-width: 32px;
  padding-left: 6px;
  padding-right: 6px;
}

@media (max-width: 576px) {
  .register-import-actions {
    margin-top: 8px;
    width: 100%;
  }

  .register-import-actions .btn {
    flex: 1 1 auto;
  }

  .signature-section-heading {
    align-items: stretch;
    flex-direction: column;
  }

  .signature-add-btn {
    text-align: left;
  }

  .provider-section-heading {
    align-items: stretch;
    flex-direction: column;
  }

  .provider-add-btn {
    text-align: left;
  }
}
</style>
