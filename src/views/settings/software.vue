<template>
  <div class="container-fluid py-3 software-page">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
      <div>
        <h4 class="mb-0 font-weight-bold">Phần mềm ký số</h4>
      </div>
      <b-button size="sm" variant="outline-primary" :disabled="loading" @click="loadFiles">
        <b-spinner v-if="loading" small class="mr-1" />
        <i v-else class="fas fa-sync-alt mr-1" /> Làm mới
      </b-button>
    </div>

    <b-card class="shadow-sm software-card">
      <div v-if="!loading && files.length === 0" class="empty-state">
        <i class="fas fa-download mb-2" />
        <div>Chưa có phần mềm ký số để tải xuống.</div>
      </div>

      <div v-else class="software-list">
        <div v-for="file in files" :key="file.url" class="software-item">
          <div class="software-icon"><i class="fas fa-file-download" /></div>
          <div class="software-info">
            <div class="software-name">{{ file.name }}</div>
            <div class="software-description">{{ file.description || 'Phần mềm ký số' }}</div>
            <small v-if="file.version" class="software-meta text-muted d-block">Phiên bản {{ file.version }}</small>
            <small class="software-meta text-muted">{{ file.extension }} · {{ formatBytes(file.size) }} · Cập nhật {{ formatDate(file.updatedAt) }}</small>
          </div>
          <a class="btn btn-sm btn-outline-success software-download" :href="resourceUrl(file.url)" download>
            <i class="fas fa-download mr-1" /> Tải xuống
          </a>
        </div>
      </div>
    </b-card>
  </div>
</template>

<script>
import axios from '@/plugins/axios'
import { appResourceUrl } from '@/utils/appUrl'

export default {
  name: 'SettingSoftware',
  data () {
    return { loading: false, files: [] }
  },
  mounted () {
    this.loadFiles()
  },
  methods: {
    async loadFiles () {
      this.loading = true
      try {
        const { data } = await axios.get('/software')
        this.files = data.items || []
      } finally {
        this.loading = false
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
      return value ? new Date(value).toLocaleDateString('vi-VN') : '-'
    }
  }
}
</script>

<style scoped>
.software-card { border: 1px solid #e1e7ef; border-radius: 8px; }
.software-card ::v-deep .card-body { padding: 12px 16px; }
.software-list { display: flex; flex-direction: column; gap: 12px; }
.software-item { display: flex; align-items: center; gap: 14px; padding: 12px 14px; border: 1px solid #e1e7ef; border-radius: 8px; background: #fff; transition: border-color 0.2s, box-shadow 0.2s; }
.software-item:hover { border-color: #b9cbe1; box-shadow: 0 4px 12px rgba(15, 23, 42, 0.06); }
.software-icon { width: 42px; height: 42px; flex: 0 0 42px; display: flex; align-items: center; justify-content: center; border-radius: 8px; background: #eaf3ff; color: #1877f2; font-size: 20px; }
.software-info { min-width: 0; flex: 1; }
.software-name { color: #1f2937; font-size: 16px; font-weight: 700; line-height: 1.3; word-break: break-word; }
.software-description { color: #475569; font-size: 13px; line-height: 1.35; margin: 2px 0; }
.software-meta { font-size: 12px; line-height: 1.4; }
.software-download { min-width: 100px; white-space: nowrap; }
.empty-state { padding: 28px; text-align: center; color: #64748b; }
.empty-state i { display: block; color: #94a3b8; font-size: 28px; }
@media (max-width: 576px) {
  .page-list-header { align-items: flex-start !important; gap: 14px; }
  .software-item { align-items: flex-start; flex-wrap: wrap; }
  .software-download { margin-left: 56px; }
}
</style>
