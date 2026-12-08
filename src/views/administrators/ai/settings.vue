<template>
  <div class="container-fluid py-3 ai-settings-page">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
      <h4 class="mb-0 font-weight-bold">Cấu hình AI</h4>
      <b-button size="sm" variant="outline-primary" :disabled="loading || saving" @click="load">
        <b-spinner v-if="loading" small class="mr-1" />
        <i v-else class="fas fa-sync-alt mr-1" /> Làm mới
      </b-button>
    </div>

    <b-alert v-if="error" show variant="danger">{{ error }}</b-alert>
    <b-card v-else class="shadow-sm" :class="{ 'opacity-75': loading }">
      <div class="d-flex align-items-center justify-content-between flex-wrap border-bottom pb-3 mb-3">
        <div>
          <h5 class="mb-1">Trạng thái dịch vụ AI</h5>
          <p class="mb-0 text-muted small">Admin bật/tắt tại đây. Thay đổi được áp dụng ngay cho toàn hệ thống.</p>
        </div>
        <b-form-checkbox v-model="form.global" switch size="lg" :disabled="loading || saving">
          {{ form.global ? 'Đang bật' : 'Đang tắt' }}
        </b-form-checkbox>
      </div>

      <div class="small text-muted mb-3">
        Nhà cung cấp: <strong>{{ provider || '—' }}</strong>
        <span class="ml-3">API Key: </span>
        <b-badge :variant="configured ? 'success' : 'warning'">{{ configured ? 'Đã cấu hình' : 'Chưa cấu hình' }}</b-badge>
      </div>

      <b-table small bordered responsive show-empty :items="featureRows" :fields="fields" :busy="loading">
        <template #table-busy>
          <div class="text-center py-3"><b-spinner small class="mr-2" />Đang tải cấu hình...</div>
        </template>
        <template #cell(name)="{ item }">
          <strong>{{ item.name }}</strong>
          <div class="small text-muted">{{ item.description }}</div>
        </template>
        <template #cell(enabled)="{ item }">
          <b-form-checkbox v-model="form.features[item.code]" switch :disabled="loading || saving">
            {{ form.features[item.code] ? 'Bật' : 'Tắt' }}
          </b-form-checkbox>
        </template>
        <template #cell(effective)="{ item }">
          <b-badge :variant="item.effective ? 'success' : 'secondary'">
            {{ item.effective ? 'Đang hoạt động' : 'Không hoạt động' }}
          </b-badge>
        </template>
      </b-table>

      <div class="text-right mt-3">
        <b-button variant="primary" :disabled="loading || saving" @click="save">
          <b-spinner v-if="saving" small class="mr-1" />
          <i v-else class="fas fa-save mr-1" /> Lưu cấu hình
        </b-button>
      </div>
    </b-card>
  </div>
</template>

<script>
import { toastSuccess } from '@/utils/toast'

const featureInfo = [
  { code: 'invoice-assistant', name: 'Trợ lý lập hóa đơn', description: 'Tạo đề xuất dữ liệu cho hóa đơn và phiếu xuất kho.' },
  { code: 'document-recognition', name: 'Nhận diện chứng từ', description: 'Đọc ảnh hoặc PDF chứng từ để trích xuất dữ liệu nội bộ.' },
  { code: 'chatbot', name: 'Trợ lý sử dụng hóa đơn', description: 'Tra cứu hướng dẫn từ thư viện tài liệu AI.' },
  { code: 'knowledge-management', name: 'Hỏi đáp thư viện kiến thức', description: 'Cho phép sử dụng AI để kiểm thử và hỏi đáp tài liệu.' }
]

export default {
  name: 'AdminAiSettings',
  data () {
    return {
      loading: false,
      saving: false,
      error: '',
      provider: '',
      configured: false,
      form: { global: false, features: {} }
    }
  },
  computed: {
    fields () {
      return [
        { key: 'name', label: 'Chức năng' },
        { key: 'enabled', label: 'Cấu hình', thStyle: { width: '140px' } },
        { key: 'effective', label: 'Hiệu lực', thStyle: { width: '150px' } }
      ]
    },
    featureRows () {
      return featureInfo.map(item => ({
        ...item,
        enabled: !!this.form.features[item.code],
        effective: !!this.form.global && !!this.form.features[item.code]
      }))
    }
  },
  mounted () {
    this.load()
  },
  methods: {
    async load () {
      this.loading = true
      this.error = ''
      try {
        const { data } = await axios.get('/administrator/ai/settings')
        this.provider = data.provider || ''
        this.configured = data.configured === true
        this.form.global = data.settings?.global === true
        this.form.features = {}
        featureInfo.forEach(item => { this.$set(this.form.features, item.code, data.settings?.[item.code] === true) })
      } catch (error) {
        this.error = error.response?.data?.message || 'Không tải được cấu hình AI.'
      } finally {
        this.loading = false
      }
    },
    async save () {
      this.saving = true
      try {
        const payload = { global: this.form.global, ...this.form.features }
        await axios.put('/administrator/ai/settings', payload)
        toastSuccess('Đã lưu cấu hình AI')
        await this.load()
      } finally {
        this.saving = false
      }
    }
  }
}
</script>

<style scoped>
.ai-settings-page .card { border: 1px solid #e1e7ef; }
.ai-settings-page .table { margin-bottom: 0; }
.ai-settings-page .opacity-75 { opacity: .75; }
</style>
