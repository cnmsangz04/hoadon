<template>
  <section class="document-recognition" :class="{ 'is-embedded': embedded }">
    <div v-if="!embedded" class="recognition-heading">
      <i class="far fa-file-image" aria-hidden="true"></i>
      <span>Nhận diện chứng từ</span>
    </div>
    <div class="recognition-workflow">
      <div v-if="!embedded" class="recognition-upload">
        <label class="sr-only" :for="`recognition-file-${_uid}`">Chọn ảnh hoặc PDF chứng từ</label>
        <b-form-file
          :id="`recognition-file-${_uid}`"
          v-model="file"
          accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf"
          browse-text="Chọn tệp"
          placeholder="Chọn ảnh hoặc PDF chứng từ"
          drop-placeholder="Thả chứng từ vào đây"
          :disabled="busy"
          @input="fileChanged"
        />
      </div>
      <div v-if="!embedded" class="recognition-footer">
        <span class="recognition-hint"><i class="fas fa-shield-alt" aria-hidden="true"></i> OCR nội bộ · Gemini chuẩn hóa · Tối đa 10 MB</span>
        <div class="recognition-buttons">
          <b-button v-if="result || file" size="sm" variant="outline-secondary" :disabled="busy" @click="reset">Hủy</b-button>
          <b-button size="sm" variant="primary" :disabled="busy || !file" @click="recognize">
            <b-spinner v-if="busy" small class="mr-1" /><i v-else class="fas fa-search mr-1" aria-hidden="true"></i>
            {{ busy ? 'Đang nhận diện...' : 'Nhận diện' }}
          </b-button>
        </div>
      </div>
      <div v-if="previewUrl" class="document-preview">
        <iframe v-if="isPdf" :src="previewUrl" title="Xem trước PDF" />
        <img v-else :src="previewUrl" alt="Xem trước chứng từ" />
      </div>

      <b-alert v-if="error && (!embedded || !recognitionModalVisible)" show variant="danger" class="recognition-message mt-2 mb-0">{{ error }}</b-alert>
      <b-alert v-if="busy" show variant="info" class="recognition-message mt-2 mb-0">
        Hệ thống đang trích xuất dữ liệu. Chứng từ nhiều trang hoặc ảnh mờ có thể cần thêm thời gian.
      </b-alert>

      <div v-if="embedded && result && form && !recognitionModalVisible" class="recognition-summary" role="status">
        <div class="recognition-summary-icon"><i class="far fa-file-alt" aria-hidden="true"></i></div>
        <div class="recognition-summary-copy">
          <strong>Đã nhận diện chứng từ</strong>
          <span>{{ (form.items || []).length }} dòng hàng · Kiểm tra trước khi áp dụng.</span>
        </div>
        <b-button size="sm" variant="outline-primary" :disabled="busy" @click="recognitionModalVisible = true">Xem kết quả</b-button>
      </div>

      <component
        v-if="result && form"
        :is="embedded ? 'b-modal' : 'div'"
        v-model="recognitionModalVisible"
        :title="category === 6 ? 'Kết quả nhận diện phiếu xuất kho' : 'Kết quả nhận diện hóa đơn'"
        size="xl"
        centered
        scrollable
        :no-close-on-backdrop="busy"
        :no-close-on-esc="busy"
        :hide-header-close="busy"
        body-class="document-recognition-modal-body"
        content-class="document-recognition-modal"
        dialog-class="document-recognition-dialog"
        footer-class="document-recognition-modal-footer"
        @hidden="recognitionModalVisible = false"
      >
      <div class="recognition-result">
        <div class="recognition-overview">
          <div class="recognition-file-icon"><i :class="isPdf ? 'far fa-file-pdf' : 'far fa-file-image'" aria-hidden="true"></i></div>
          <div class="recognition-file-info">
            <strong :title="file && file.name">{{ file && file.name || 'Chứng từ đã nhận diện' }}</strong>
            <span>{{ sourceLabel }} · {{ result.pageCount }} trang</span>
          </div>
          <div class="recognition-confidence"><i class="fas fa-check-circle" aria-hidden="true"></i>{{ confidenceLabel(result.averageConfidence) }}</div>
        </div>
        <b-alert v-if="error" show variant="danger" class="recognition-modal-error" role="alert">{{ error }}</b-alert>
        <div v-if="result.warnings && result.warnings.length" class="recognition-warnings" role="status">
          <i class="fas fa-exclamation-circle" aria-hidden="true"></i>
          <div><strong>Cần kiểm tra lại</strong><ul><li v-for="warning in result.warnings" :key="warning">{{ warning }}</li></ul></div>
        </div>

        <div class="recognition-parties">
          <div class="recognition-section">
            <h6><i class="far fa-building" aria-hidden="true"></i>{{ category === 6 ? 'Đơn vị xuất' : 'Người bán' }}</h6>
            <b-form-group :label="category === 6 ? 'Đơn vị xuất' : 'Tên người bán'" label-class="small mb-1"><b-form-input v-model.trim="form.seller.name" :class="lowClass('seller.name')" @input="touch('seller.name')" /></b-form-group>
            <b-form-group label="Mã số thuế" label-class="small mb-1"><b-form-input v-model.trim="form.seller.taxCode" :class="lowClass('seller.taxCode')" @input="touch('seller.taxCode')" /></b-form-group>
            <b-form-group label="Địa chỉ" label-class="small mb-1"><b-form-input v-model.trim="form.seller.address" :class="lowClass('seller.address')" @input="touch('seller.address')" /></b-form-group>
          </div>
          <div class="recognition-section">
            <h6><i class="far fa-user" aria-hidden="true"></i>{{ category === 6 ? 'Đơn vị nhận' : 'Người mua' }}</h6>
            <b-form-group :label="category === 6 ? 'Đơn vị nhận' : 'Tên người mua'" label-class="small mb-1"><b-form-input v-model.trim="form.buyer.name" :class="lowClass('buyer.name')" @input="touch('buyer.name')" /></b-form-group>
            <b-form-group label="Mã số thuế" label-class="small mb-1"><b-form-input v-model.trim="form.buyer.taxCode" :class="lowClass('buyer.taxCode')" @input="touch('buyer.taxCode')" /></b-form-group>
            <b-form-group label="Địa chỉ" label-class="small mb-1"><b-form-input v-model.trim="form.buyer.address" :class="lowClass('buyer.address')" @input="touch('buyer.address')" /></b-form-group>
          </div>
        </div>
        <div class="recognition-section recognition-financial-section">
        <h6><i class="far fa-calendar-alt" aria-hidden="true"></i>Thông tin chứng từ</h6>
        <div class="recognition-fields recognition-document-fields">
          <div>
            <b-form-group label="Ngày chứng từ" label-class="small mb-1"><b-form-input v-model="form.documentDate" type="date" :class="lowClass('documentDate')" @input="touch('documentDate')" /></b-form-group>
          </div>
          <div>
            <b-form-group label="Tiền tệ" label-class="small mb-1"><b-form-input v-model.trim="form.currency" :class="lowClass('currency')" @input="touch('currency')" /></b-form-group>
          </div>
          <div>
            <b-form-group label="Tiền hàng" label-class="small mb-1"><b-form-input v-model="form.subtotal" :class="lowClass('subtotal')" @input="touch('subtotal')" /></b-form-group>
          </div>
          <div v-if="category !== 6">
            <b-form-group label="Tiền thuế" label-class="small mb-1"><b-form-input v-model="form.vatAmount" :class="lowClass('vatAmount')" @input="touch('vatAmount')" /></b-form-group>
          </div>
          <div>
            <b-form-group label="Tổng thanh toán" label-class="small mb-1"><b-form-input v-model="form.total" :class="lowClass('total')" @input="touch('total')" /></b-form-group>
          </div>
        </div>
        </div>

        <div class="recognition-items-heading"><h6><i class="fas fa-boxes" aria-hidden="true"></i>Hàng hóa, dịch vụ</h6><span>{{ form.items.length }} dòng</span></div>
        <div v-if="!form.items.length" class="text-muted small mb-3">Chưa nhận diện chắc chắn được dòng hàng hóa.</div>
        <div v-for="(item, index) in form.items" :key="index" class="item-editor">
          <div class="item-editor-heading">
            <span>Dòng {{ index + 1 }}</span>
            <b-button size="sm" variant="link" class="item-delete" title="Xóa dòng" :aria-label="`Xóa dòng ${index + 1}`" @click="form.items.splice(index, 1)"><i class="far fa-trash-alt" aria-hidden="true"></i></b-button>
          </div>
          <div class="recognition-fields recognition-item-fields">
            <b-form-group label="Tên hàng hóa, dịch vụ" label-class="small mb-1" class="field-full"><b-form-input v-model.trim="item.name" :class="lowClass(`items.${index}.name`)" @input="touch(`items.${index}.name`)" /></b-form-group>
            <b-form-group label="Đơn vị tính" label-class="small mb-1"><b-form-input v-model.trim="item.unit" :class="lowClass(`items.${index}.unit`)" @input="touch(`items.${index}.unit`)" /></b-form-group>
            <b-form-group :label="category === 6 ? 'Thực xuất' : 'Số lượng'" label-class="small mb-1"><b-form-input v-model="item.quantity" :class="lowClass(`items.${index}.quantity`)" @input="touch(`items.${index}.quantity`)" /></b-form-group>
            <b-form-group label="Đơn giá" label-class="small mb-1"><b-form-input v-model="item.unitPrice" :class="lowClass(`items.${index}.unitPrice`)" @input="touch(`items.${index}.unitPrice`)" /></b-form-group>
            <b-form-group v-if="category !== 6" label="Thuế suất (%)" label-class="small mb-1"><b-form-input v-model="item.vatRate" :disabled="category === 2" :class="lowClass(`items.${index}.vatRate`)" @input="touch(`items.${index}.vatRate`)" /></b-form-group>
            <b-form-group label="Thành tiền" label-class="small mb-1"><b-form-input v-model="item.lineTotal" :class="lowClass(`items.${index}.lineTotal`)" @input="touch(`items.${index}.lineTotal`)" /></b-form-group>
          </div>
          <div v-if="item.matchedProductCode" class="small text-success mt-1">Khớp danh mục: {{ item.matchedProductCode }}</div>
        </div>
        <b-button size="sm" variant="outline-primary" class="add-item-button" @click="addItem"><i class="fas fa-plus mr-1"></i>Thêm dòng</b-button>

        <div v-if="!embedded" class="result-actions">
          <span class="small text-muted">Viền vàng: cần kiểm tra lại · Chưa lưu {{ category === 6 ? 'phiếu' : 'hóa đơn' }}</span>
          <div>
            <b-button size="sm" variant="outline-secondary" class="mr-2" :disabled="busy" @click="recognize">Nhận diện lại</b-button>
            <b-button size="sm" variant="primary" :disabled="busy" @click="apply">Áp dụng vào biểu mẫu</b-button>
          </div>
        </div>
      </div>
      <template #modal-footer>
        <div class="recognition-footer-content">
          <span><i class="fas fa-info-circle" aria-hidden="true"></i> Chỉ điền dữ liệu vào biểu mẫu, chưa lưu {{ category === 6 ? 'phiếu' : 'hóa đơn' }}.</span>
          <div class="recognition-footer-actions">
            <b-button size="sm" variant="outline-secondary" :disabled="busy" @click="recognitionModalVisible = false">Đóng</b-button>
            <b-button size="sm" variant="outline-primary" :disabled="busy" @click="recognize"><b-spinner v-if="busy" small class="mr-1" />Nhận diện lại</b-button>
            <b-button size="sm" variant="primary" :disabled="busy" @click="apply">Áp dụng vào biểu mẫu</b-button>
          </div>
        </div>
      </template>
      </component>
    </div>
  </section>
</template>

<script>
import axios from '@/plugins/axios'

export default {
  name: 'DocumentRecognition',
  props: {
    category: { type: Number, required: true },
    embedded: { type: Boolean, default: false }
  },
  data () {
    return {
      busy: false,
      file: null,
      previewUrl: '',
      result: null,
      form: null,
      error: '',
      touched: new Set(),
      recognitionModalVisible: false
    }
  },
  computed: {
    isPdf () { return this.file && (this.file.type === 'application/pdf' || /\.pdf$/i.test(this.file.name || '')) },
    sourceLabel () {
      return ({ PDF_TEXT: 'PDF có văn bản', PDF_OCR: 'PDF scan', PDF_MIXED: 'PDF hỗn hợp', IMAGE_OCR: 'Hình ảnh' })[this.result?.sourceType] || 'Chứng từ'
    }
  },
  watch: {
    busy: {
      immediate: true,
      handler () { this.$emit('control-state', { busy: this.busy }) }
    }
  },
  beforeDestroy () { this.revokePreview() },
  methods: {
    fileChanged () {
      this.result = null
      this.form = null
      this.recognitionModalVisible = false
      this.error = ''
      this.touched = new Set()
      this.revokePreview()
      if (!this.file) return
      if (this.file.size > 10 * 1024 * 1024) {
        this.error = 'Chứng từ vượt quá giới hạn 10 MB'
        this.file = null
        return
      }
      this.previewUrl = URL.createObjectURL(this.file)
    },
    async recognize () {
      if (!this.file || this.busy) return
      this.busy = true
      this.error = ''
      try {
        const body = new FormData()
        body.append('file', this.file)
        const { data } = await axios.post('/ai/document-recognition/recognize', body, {
          params: { category: this.category },
          meta: { suppressGlobalErrorToast: true }
        })
        this.result = data
        this.form = this.editable(data)
        this.touched = new Set()
        if (this.embedded) this.recognitionModalVisible = true
      } catch (e) {
        this.error = e?.response?.data?.message || 'Không thể nhận diện chứng từ lúc này'
      } finally {
        this.busy = false
      }
    },
    editable (data) {
      const value = field => field?.value || ''
      return {
        seller: { name: value(data.seller?.name), taxCode: value(data.seller?.taxCode), address: value(data.seller?.address) },
        buyer: { name: value(data.buyer?.name), taxCode: value(data.buyer?.taxCode), address: value(data.buyer?.address) },
        documentDate: value(data.documentDate),
        currency: value(data.currency),
        subtotal: value(data.subtotal),
        vatAmount: value(data.vatAmount),
        total: value(data.total),
        items: (data.items || []).map(item => ({
          name: value(item.name), unit: value(item.unit), quantity: value(item.quantity),
          unitPrice: value(item.unitPrice), vatRate: this.category === 2 || this.category === 6 ? '-1' : value(item.vatRate),
          lineTotal: value(item.lineTotal), matchedProductId: item.matchedProductId,
          matchedProductCode: item.matchedProductCode
        }))
      }
    },
    async apply () {
      if (!this.form) return
      const documentLabel = this.category === 6 ? 'phiếu xuất kho' : 'hóa đơn nháp'
      const confirmed = await this.$bvModal.msgBoxConfirm(`Áp dụng dữ liệu đã kiểm tra vào biểu mẫu ${documentLabel}?`, {
        title: 'Xác nhận kết quả nhận diện', okTitle: 'Áp dụng', cancelTitle: 'Hủy', okVariant: 'success'
      })
      if (!confirmed) return
      const number = value => {
        const parsed = Number(String(value || '').replace(/\s/g, '').replace(/\.(?=\d{3}(?:\D|$))/g, '').replace(',', '.'))
        return Number.isFinite(parsed) ? parsed : 0
      }
      const details = this.form.items.filter(item => item.name).map((item, index) => {
        const quantity = number(item.quantity)
        const price = number(item.unitPrice)
        const vatRate = this.category === 2 || this.category === 6 ? -1 : number(item.vatRate || -1)
        const recognizedTotal = String(item.lineTotal ?? '').trim()
        const total = recognizedTotal ? number(recognizedTotal) : quantity * price
        const vatAmount = vatRate > 0 ? total * vatRate / 100 : 0
        return {
          num: index + 1, isNum: true, hidden: false, disable: false,
          code: item.matchedProductCode || '', name: item.name, unit: item.unit,
          quantity, price, vatRate, vatRateOther: 0,
          total, vatAmount, amount: total + vatAmount, feature: 1
        }
      })
      this.$emit('applied', {
        dateExport: this.form.documentDate || null,
        currency: this.form.currency || null,
        customer: {
          code: this.result?.buyer?.matchedCustomerCode || null,
          name: this.form.buyer.name || null,
          buyer: null,
          taxcode: this.form.buyer.taxCode || null,
          address: this.form.buyer.address || null
        },
        detail: details
      })
      this.recognitionModalVisible = false
      this.$toastr?.success(`Đã áp dụng dữ liệu vào biểu mẫu; ${documentLabel} vẫn chưa được lưu`, 'Thành công')
    },
    addItem () {
      this.form.items.push({ name: '', unit: '', quantity: '', unitPrice: '', vatRate: this.category === 2 || this.category === 6 ? '-1' : '', lineTotal: '', matchedProductCode: '' })
    },
    fieldObject (path) {
      const parts = path.split('.')
      let value = this.result
      for (const part of parts) value = value?.[part]
      return value
    },
    isLow (path) { return !this.touched.has(path) && !!this.fieldObject(path)?.lowConfidence },
    lowClass (path) { return { 'low-confidence': this.isLow(path) } },
    touch (path) { this.touched.add(path); this.touched = new Set(this.touched) },
    confidenceLabel (value) { return `tin cậy ${Math.round(Number(value || 0) * 100)}%` },
    reset () {
      this.file = null
      this.result = null
      this.form = null
      this.recognitionModalVisible = false
      this.error = ''
      this.touched = new Set()
      this.revokePreview()
    },
    revokePreview () {
      if (this.previewUrl) URL.revokeObjectURL(this.previewUrl)
      this.previewUrl = ''
    }
  }
}
</script>

<style scoped>
.document-recognition { min-width: 0; padding: 12px; border: 1px solid #e6ebf2; border-radius: 8px; background: #fff; color: #334155; font-size: 13px; box-shadow: 0 2px 5px rgba(30, 41, 59, .025); }
.document-recognition.is-embedded { min-height: 0; padding: 0; border: 0; background: transparent; box-shadow: none; }
.recognition-heading { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; color: #334155; font-size: 13px; font-weight: 600; line-height: 20px; }
.recognition-heading i { width: 16px; color: #64748b; font-size: 16px; text-align: center; }
.recognition-workflow { min-width: 0; }
.recognition-upload ::v-deep .custom-file { height: 54px; }
.recognition-upload ::v-deep .custom-file-input { height: 54px; cursor: pointer; }
.recognition-upload ::v-deep .custom-file-label { height: 54px; margin: 0; padding: 16px 94px 16px 12px; overflow: hidden; border-color: #d8dee8; border-radius: 6px; color: #64748b; font-size: 13px; line-height: 20px; text-overflow: ellipsis; white-space: nowrap; }
.recognition-upload ::v-deep .custom-file-label::after { top: 10px; right: 10px; bottom: 10px; height: 32px; padding: 6px 10px; border: 1px solid #d8dee8; border-radius: 5px; background: #fff; color: #475569; font-size: 12px; line-height: 18px; }
.recognition-footer { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-top: 10px; }
.recognition-hint { color: #94a3b8; font-size: 11px; line-height: 16px; }
.recognition-hint i { margin-right: 3px; font-size: 10px; }
.recognition-buttons { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
.document-recognition ::v-deep .btn-sm { min-height: 32px; padding: 5px 10px; border-radius: 5px; font-size: 12px; line-height: 20px; }
.document-preview { height: 210px; margin-top: 12px; border: 1px solid #e6ebf2; border-radius: 6px; overflow: hidden; background: #f8fafc; text-align: center; }
.document-preview iframe { width: 100%; height: 100%; border: 0; }
.document-preview img { max-width: 100%; max-height: 100%; object-fit: contain; }
.recognition-summary { display: flex; align-items: center; gap: 12px; min-width: 0; margin-top: 12px; padding: 12px; border: 1px solid #d7e5f8; border-radius: 8px; background: #f5f9ff; }
.recognition-summary-icon { display: grid; flex: 0 0 36px; width: 36px; height: 36px; place-items: center; border-radius: 8px; background: #e5f0ff; color: #2674d9; }
.recognition-summary-copy { display: flex; flex: 1; flex-direction: column; min-width: 0; gap: 2px; }
.recognition-summary-copy strong { color: #253750; font-size: 13px; }
.recognition-summary-copy span { color: #66758a; font-size: 12px; }
.recognition-summary .btn { flex: 0 0 auto; }
.recognition-result { min-width: 0; }
.recognition-overview { display: flex; align-items: center; gap: 12px; min-width: 0; margin-bottom: 14px; padding: 12px 14px; border: 1px solid #dfe9f5; border-radius: 8px; background: #f7faff; }
.recognition-file-icon { display: grid; flex: 0 0 40px; width: 40px; height: 40px; place-items: center; border-radius: 9px; background: #e6f0ff; color: #2674d9; font-size: 19px; }
.recognition-file-info { display: flex; flex: 1; flex-direction: column; min-width: 0; gap: 3px; }
.recognition-file-info strong { overflow: hidden; color: #26364e; font-size: 13px; text-overflow: ellipsis; white-space: nowrap; }
.recognition-file-info span { color: #6b7b90; font-size: 12px; }
.recognition-confidence { display: inline-flex; align-items: center; flex: 0 0 auto; gap: 6px; padding: 6px 10px; border-radius: 999px; background: #e6f6ef; color: #147d51; font-size: 12px; font-weight: 700; }
.recognition-warnings { display: flex; gap: 10px; margin-bottom: 14px; padding: 10px 12px; border: 1px solid #f1dfad; border-radius: 7px; background: #fffaf0; color: #795713; font-size: 12px; }
.recognition-warnings > i { margin-top: 2px; color: #ba811b; }
.recognition-warnings strong { display: block; margin-bottom: 3px; color: #715013; }
.recognition-warnings ul { margin: 0; padding-left: 18px; line-height: 1.55; }
.recognition-modal-error { margin-bottom: 14px; }
.recognition-parties { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-bottom: 12px; }
.recognition-section { min-width: 0; padding: 14px; border: 1px solid #e4eaf2; border-radius: 8px; background: #fff; }
.recognition-section h6, .recognition-items-heading h6 { display: flex; align-items: center; gap: 8px; margin: 0 0 12px; color: #2c3e57; font-size: 13px; font-weight: 700; }
.recognition-section h6 i, .recognition-items-heading h6 i { color: #397bd1; font-size: 13px; }
.recognition-financial-section { margin-bottom: 14px; background: #fbfcfe; }
.recognition-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 12px; }
.recognition-document-fields { grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 14px 12px; }
.recognition-document-fields > div { grid-column: span 2; }
.recognition-document-fields > div:nth-child(-n+2) { grid-column: span 3; }
.recognition-result ::v-deep .form-group { min-width: 0; margin-bottom: 10px; }
.recognition-section ::v-deep .form-group:last-child { margin-bottom: 0; }
.recognition-result ::v-deep .form-control { height: 36px; border-color: #d9e2ee; border-radius: 6px; background: #fff; color: #29384d; font-size: 13px; }
.recognition-result ::v-deep .form-control:focus { border-color: #7aa7f7; box-shadow: 0 0 0 3px rgba(68, 132, 222, .12); }
.recognition-result ::v-deep label { margin-bottom: 5px; color: #627086; font-size: 12px; font-weight: 600; }
.recognition-fields .field-full { grid-column: 1 / -1; }
.recognition-items-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin: 0 0 10px; }
.recognition-items-heading h6 { margin: 0; }
.recognition-items-heading span { color: #718095; font-size: 12px; }
.item-editor { margin-bottom: 10px; padding: 12px 14px 4px; border: 1px solid #e0e8f2; border-radius: 8px; background: #f9fbfe; }
.item-editor-heading { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; color: #3b5270; font-size: 12px; font-weight: 700; }
.item-editor .item-delete { min-height: 26px; padding: 2px 6px; color: #8796aa; line-height: 20px; }
.item-editor .item-delete:hover { color: #dc2626; }
.recognition-item-fields { grid-template-columns: repeat(6, minmax(0, 1fr)); }
.recognition-item-fields > .form-group:not(.field-full) { grid-column: span 2; }
.add-item-button { margin-top: 2px; }
.result-actions { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px; margin-top: 12px; padding-top: 12px; border-top: 1px solid #e6ebf2; }
.result-actions > div { display: flex; flex-wrap: wrap; gap: 6px; }
.result-actions > div .mr-2 { margin-right: 0 !important; }
::v-deep .low-confidence { border-color: #e9b052 !important; background: #fffaf0 !important; }
@media (max-width: 575px) {
  .recognition-parties { grid-template-columns: minmax(0, 1fr); }
  .recognition-document-fields, .recognition-item-fields { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .recognition-document-fields > div, .recognition-document-fields > div:nth-child(-n+2), .recognition-item-fields > .form-group:not(.field-full) { grid-column: span 1; }
  .recognition-file-icon { flex-basis: 34px; width: 34px; height: 34px; }
  .recognition-overview { flex-wrap: wrap; padding: 10px; }
  .recognition-confidence { margin-left: 46px; }
  .recognition-summary { flex-wrap: wrap; }
  .recognition-summary .btn { margin-left: auto; }
  .recognition-footer { flex-wrap: wrap; }
  .recognition-buttons { margin-left: auto; }
  .result-actions > div { width: 100%; }
  .result-actions .btn { flex: 1; }
}
</style>

<style>
.document-recognition-dialog.modal-dialog { width: calc(100% - 32px); max-width: 1120px; height: calc(100% - 32px); min-height: calc(100% - 32px); margin: 16px auto; }
.document-recognition-modal.modal-content { max-height: calc(100vh - 32px); max-height: calc(100dvh - 32px); overflow: hidden; border-radius: 9px; }
.document-recognition-modal .document-recognition-modal-body { min-height: 0; padding: 16px; overflow-y: auto; overscroll-behavior: contain; }
.document-recognition-modal .document-recognition-modal-footer { display: block; flex-shrink: 0; padding: 0; }
.recognition-footer-content { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; width: 100%; padding: 13px 16px; }
.recognition-footer-content > span { color: #64748b; font-size: 12px; }
.recognition-footer-content > span i { margin-right: 4px; color: #4884c7; }
.recognition-footer-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 8px; margin-left: auto; }
.document-recognition-modal .recognition-footer-actions .btn { min-height: 34px; border-radius: 6px; }
@media (max-width: 575px) {
  .document-recognition-dialog.modal-dialog { width: calc(100% - 16px); height: calc(100% - 16px); min-height: calc(100% - 16px); margin: 8px auto; }
  .document-recognition-modal.modal-content { max-height: calc(100vh - 16px); max-height: calc(100dvh - 16px); }
  .document-recognition-modal .document-recognition-modal-body { padding: 12px; }
  .recognition-footer-content { padding: 10px 12px; }
  .recognition-footer-actions { width: 100%; }
  .recognition-footer-actions .btn { flex: 1 1 auto; }
}
</style>
