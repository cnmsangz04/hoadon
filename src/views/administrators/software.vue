<template>
  <div class="container-fluid py-3 software-page">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3 flex-wrap">
      <div>
        <h4 class="mb-0 font-weight-bold">Phần mềm ký số</h4>
      </div>
      <b-button size="sm" variant="outline-primary" :disabled="loading" @click="loadFiles">
        <b-spinner v-if="loading" small class="mr-1" />
        <i v-else class="fas fa-sync-alt mr-1" /> Làm mới
      </b-button>
    </div>

    <b-card class="mb-3 shadow-sm software-card upload-card">
      <div class="section-heading mb-3"><i class="fas fa-cloud-upload-alt mr-2 text-primary" />Tải file phần mềm</div>
      <b-form @submit.prevent="uploadFile">
        <b-row>
          <b-col cols="12" md="4">
            <b-form-group label="Tên phần mềm" label-for="software-name">
              <b-form-input id="software-name" v-model.trim="form.name" placeholder="VD: P.A Signer" required :disabled="uploading" />
            </b-form-group>
          </b-col>
          <b-col cols="12" md="3">
            <b-form-group label="Phiên bản" label-for="software-version">
              <b-form-input id="software-version" v-model.trim="form.version" placeholder="VD: 3.0" :disabled="uploading" />
            </b-form-group>
          </b-col>
          <b-col cols="12" md="5">
            <b-form-group label="Mô tả" label-for="software-description">
              <b-form-input id="software-description" v-model.trim="form.description" placeholder="Phần mềm ký hóa đơn" :disabled="uploading" />
            </b-form-group>
          </b-col>
        </b-row>
        <b-form-file
          v-model="selectedFile"
          accept=".exe,.msi,.zip,.rar,.7z,.dmg,.pkg,.deb,.rpm"
          browse-text="Chọn file"
          placeholder="Chưa chọn file"
          drop-placeholder="Thả file vào đây"
          :disabled="uploading"
        />
        <div class="mt-3">
          <b-button type="submit" variant="primary" :disabled="uploading || !selectedFile">
            <b-spinner v-if="uploading" small class="mr-1" />
            <i v-else class="fas fa-upload mr-1" /> Upload phần mềm
          </b-button>
        </div>
      </b-form>
    </b-card>

    <b-card class="shadow-sm software-card files-card">
      <div class="section-heading mb-2"><i class="fas fa-folder-open mr-2 text-primary" />File đang cung cấp</div>
      <b-table class="mb-0 table-modern table-compact software-table" bordered hover responsive="lg" small show-empty :busy="loading" :items="files" :fields="fields" empty-text="Chưa có file phần mềm">
        <template #cell(name)="{ item }">
          <div class="software-name-cell">
            <i class="fas fa-file-download text-primary" />
            <div class="software-name-content">
              <div class="font-weight-bold">{{ item.name }}</div>
              <small v-if="item.description" class="text-muted">{{ item.description }}</small>
            </div>
          </div>
        </template>
        <template #cell(version)="{ item }">{{ item.version || '-' }}</template>
        <template #cell(fileName)="{ item }"><span class="text-monospace software-file-name">{{ item.fileName }}</span></template>
        <template #cell(size)="{ item }">{{ formatBytes(item.size) }}</template>
        <template #cell(updatedAt)="{ item }">{{ formatDate(item.updatedAt) }}</template>
        <template #cell(status)="{ item }">
          <b-badge :variant="item.status === 1 ? 'success' : 'secondary'">{{ item.status === 1 ? 'Đang hiển thị' : 'Đã ẩn' }}</b-badge>
        </template>
        <template #cell(option)="{ item }">
          <b-dropdown
            size="sm"
            right
            variant="link"
            toggle-class="text-decoration-none"
            no-caret
            boundary="window"
          >
            <template #button-content>
              <i class="fas fa-ellipsis-h" />
            </template>
            <b-dropdown-item :href="resourceUrl(item.url)" target="_blank" rel="noopener" download>
              Tải thử
            </b-dropdown-item>
            <b-dropdown-divider />
            <b-dropdown-item href="#" class="text-danger" :disabled="deletingId === item.id" @click.prevent="deleteFile(item)">
              <b-spinner v-if="deletingId === item.id" small />
              <span v-else>Xóa</span>
            </b-dropdown-item>
          </b-dropdown>
        </template>
      </b-table>
    </b-card>
  </div>
</template>

<script>
import axios from '@/plugins/axios'
import { appResourceUrl } from '@/utils/appUrl'
import { toastSuccess } from '@/utils/toast'

export default {
  name: 'AdminSoftware',
  data () {
    return {
      loading: false,
      uploading: false,
      deletingId: null,
      selectedFile: null,
      form: { name: 'P.A Signer', version: '3.0', description: 'Phần mềm ký hóa đơn' },
      files: [],
      fields: [
        { key: 'name', label: 'Tên file', thStyle: { width: '170px' } },
        { key: 'version', label: 'Phiên bản', thStyle: { width: '90px' } },
        { key: 'fileName', label: 'File cài đặt', thStyle: { width: '210px' } },
        { key: 'extension', label: 'Định dạng', thStyle: { width: '85px' }, tdClass: 'text-center' },
        { key: 'size', label: 'Dung lượng', thStyle: { width: '95px' } },
        { key: 'updatedAt', label: 'Cập nhật', thStyle: { width: '145px' } },
        { key: 'status', label: 'Trạng thái', thStyle: { width: '120px' }, thClass: 'text-center', tdClass: 'text-center' },
        { key: 'option', label: 'Thao tác', thStyle: { width: '95px' }, thClass: 'text-center', tdClass: 'text-center text-nowrap' }
      ]
    }
  },
  mounted () {
    this.loadFiles()
  },
  methods: {
    async loadFiles () {
      this.loading = true
      try {
        const { data } = await axios.get('/administrator/software')
        this.files = data.items || []
      } finally {
        this.loading = false
      }
    },
    async uploadFile () {
      if (!this.selectedFile || this.uploading) return
      this.uploading = true
      try {
        const form = new FormData()
        form.append('file', this.selectedFile)
        form.append('name', this.form.name)
        form.append('version', this.form.version || '')
        form.append('description', this.form.description || '')
        await axios.post('/administrator/software/upload', form)
        toastSuccess('Đã upload phần mềm ký số')
        this.selectedFile = null
        await this.loadFiles()
      } finally {
        this.uploading = false
      }
    },
    async deleteFile (item) {
      if (!item?.id || this.deletingId) return
      if (!window.confirm(`Bạn có chắc muốn xóa phần mềm "${item.name || item.fileName}" không?`)) return
      this.deletingId = item.id
      try {
        await axios.delete(`/administrator/software/${item.id}`)
        toastSuccess('Đã xóa phần mềm ký số')
        await this.loadFiles()
      } finally {
        this.deletingId = null
      }
    },
    resourceUrl (url) {
      return appResourceUrl(url)
    },
    formatBytes (size) {
      if (!size) return '0 B'
      if (size < 1024) return `${size} B`
      if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
      if (size < 1024 * 1024 * 1024) return `${(size / (1024 * 1024)).toFixed(1)} MB`
      return `${(size / (1024 * 1024 * 1024)).toFixed(1)} GB`
    },
    formatDate (value) {
      return value ? new Date(value).toLocaleString('vi-VN') : '-'
    }
  }
}
</script>

<style scoped>
.software-card { border: 1px solid #e1e7ef; }
.section-heading { color: #4a5568; font-size: 0.9rem; font-weight: 700; }
.software-table ::v-deep thead th { background-color: #f9fafb; border-bottom: 2px solid #e5e7eb; color: #4a5568; font-weight: 700; vertical-align: middle; white-space: nowrap; }
.software-table ::v-deep td { vertical-align: middle; }
.software-table ::v-deep tbody tr:hover { background-color: #f6f8fa; }
.software-table ::v-deep .badge { font-size: 13px; padding: 0.35em 0.65em; }
.software-table ::v-deep .dropdown-menu { border: 1px solid #e5e7eb; border-radius: 8px; box-shadow: 0 8px 20px rgba(15, 23, 42, 0.12); }
.software-table ::v-deep .dropdown-item { padding: 0.5rem 1rem; text-align: center; }
.software-table ::v-deep td:last-child { white-space: nowrap; }
.software-name-cell { display: flex; align-items: flex-start; gap: 8px; min-width: 0; }
.software-name-cell > i { margin-top: 3px; flex: 0 0 auto; }
.software-name-content { min-width: 0; }
.software-name-content small { display: block; margin-top: 2px; }
.software-file-name { overflow-wrap: anywhere; }
@media (max-width: 576px) {
  .page-list-header { align-items: flex-start !important; gap: 14px; }
}
</style>
