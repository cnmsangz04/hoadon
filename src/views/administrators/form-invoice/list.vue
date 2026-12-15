<template>
    <div class="container-fluid py-3 form-invoices-admin">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
            <h4 class="mb-0 font-weight-bold">Mẫu hóa đơn</h4>
            <div>
                <b-button size="sm" variant="outline-primary" class="mr-2" @click="reload">
                    <i class="fas fa-sync-alt"></i>
                    Làm mới
                </b-button>
                <b-button size="sm" variant="success" @click="goCreate">
                    <i class="fas fa-plus"></i>
                    Tạo mẫu
                </b-button>
            </div>
        </div>
        <b-card class="mb-3 shadow-sm">
            <b-row class="align-items-center">
                <b-col cols="12" md="3" class="mb-2">
                    <b-input-group>
                        <b-input-group-prepend is-text>
                            <i class="fas fa-search text-muted"></i>
                        </b-input-group-prepend>
                        <b-form-input
                            v-model.trim="filters.q"
                            placeholder="Tìm theo tên mẫu"
                            @keyup.enter="applyFilters"
                        />
                    </b-input-group>
                </b-col>
                <b-col cols="12" md="3" class="mb-2">
                    <b-form-select v-model="filters.category" :options="categoryOptions">
                        <template #first>
                            <b-form-select-option :value="null">Tất cả loại hóa đơn</b-form-select-option>
                        </template>
                    </b-form-select>
                </b-col>
                <b-col cols="12" md="3" class="mb-2">
                    <b-form-select v-model="filters.documentType" :options="documentTypeOptions">
                        <template #first><b-form-select-option :value="null">Tất cả mục đích mẫu</b-form-select-option></template>
                    </b-form-select>
                </b-col>
                <b-col cols="12" md="3" class="mb-2">
                    <b-form-select v-model="filters.type" :options="typeOptions">
                        <template #first>
                            <b-form-select-option :value="null">Tất cả loại thuế suất</b-form-select-option>
                        </template>
                    </b-form-select>
                </b-col>
            </b-row>
            <b-row class="align-items-center">
                <b-col cols="12" md="4" class="mb-2 mb-md-0">
                    <b-form-select v-model="filters.status" :options="statusOptions">
                        <template #first>
                            <b-form-select-option :value="null">Tất cả trạng thái</b-form-select-option>
                        </template>
                    </b-form-select>
                </b-col>
                <b-col cols="12" md="8" class="d-flex justify-content-end mb-2 mb-md-0">
                    <b-button size="sm" variant="primary" @click="applyFilters">Tìm kiếm</b-button>
                </b-col>
            </b-row>
        </b-card>
        <b-card class="shadow-sm">
            <b-table
                bordered
                hover
                responsive
                small
                show-empty
                :items="items"
                :fields="fields"
                :busy="isBusy"
                empty-text="Không có dữ liệu"
                class="mb-0 table-modern table-compact"
            >
                <template #cell(id)="{ index }">
                    {{ (page - 1) * size + index + 1 }}
                </template>

                <template #cell(name)="{ item }">
                    <div class="font-weight-bold">{{ item.name }}</div>
                    <div class="text-muted small" v-if="item.serial">Ký hiệu: <code>{{ item.serial }}</code></div>
                </template>

                <template #cell(photo)="{ item }">
                    <img v-if="item.photo" :src="item.photo" class="form-preview-img" alt="Ảnh mẫu" />
                    <span v-else class="text-muted">—</span>
                </template>

                <template #cell(category)="{ item }">
                    <b-badge :variant="item.documentType === 1 ? 'warning' : (item.documentType === 2 ? 'dark' : (item.category === 1 ? 'primary' : 'info'))">
                        {{ item.documentType === 1 ? 'Thông báo sai sót · Dùng riêng hệ thống' : (item.documentType === 2 ? 'Tờ khai ĐKTĐ-HĐĐT · Dùng riêng hệ thống' : getCategoryText(item.category, item.stockIssueType)) }}
                    </b-badge>
                </template>

                <template #cell(type)="{ item }">
                    <div>{{ item.documentType === 1 || item.documentType === 2 ? '—' : getTypeText(item.type) }}</div>
                </template>

                <template #cell(status)="{ item }">
                    <b-badge :variant="item.status === 1 ? 'success' : 'secondary'">
                        {{ item.status === 1 ? 'Kích hoạt' : 'Chưa kích hoạt' }}
                    </b-badge>
                </template>

                <template #cell(option)="{ item }">
                    <b-dropdown
                        class="table-action-dropdown"
                        size="sm"
                        right
                        variant="link"
                        toggle-class="text-decoration-none"
                        no-caret
                        boundary="window"
                    >
                        <template #button-content>
                            <i class="fas fa-ellipsis-h"></i>
                        </template>
                        <b-dropdown-item class="text-center" :to="{name:'admin-invoice-template-designer',query:{formId:item.id}}">Thiết kế</b-dropdown-item>
                        <b-dropdown-item class="text-center" href="#" @click.prevent="edit(item)">
                            Cập nhật
                        </b-dropdown-item>
                        <b-dropdown-item class="text-center" href="#" @click.prevent="preview(item)">
                            Xem
                        </b-dropdown-item>
                        <b-dropdown-item class="text-center text-success" href="#" @click.prevent="setStatus(item.id, 1)">
                            Kích hoạt
                        </b-dropdown-item>
                        <b-dropdown-item class="text-center text-warning" href="#" @click.prevent="setStatus(item.id, 0)">
                            Tạm ngưng
                        </b-dropdown-item>
                        <b-dropdown-item class="text-center text-danger" href="#" @click.prevent="onDelete(item)">
                            Xóa
                        </b-dropdown-item>
                    </b-dropdown>
                </template>
            </b-table>

            <pagination-bar
                :current.sync="page"
                :size.sync="size"
                :total="total"
                :sizes="pageSizes"
                @page-change="onPageChange"
                @size-change="onPageSizeChange"
            />
        </b-card>
        <b-modal
            id="adminModalFormInvoice"
            size="lg"
            :no-close-on-esc="false"
            title="Xem hóa đơn"
            body-class="invoice-preview-body"
        >
            <iframe
                id="viewAdminInv"
                class="invoice-preview-frame"
                :src="iframe.src"
                :srcdoc="iframe.srcdoc"
                onload="((obj) => {try{obj.style.height = obj.contentWindow.document.body.scrollHeight + 'px';}catch(e){obj.style.height = 0;}})(this)"
            ></iframe>
            <template #modal-footer>
                <div class="modal-footer-spread">
                    <b-button variant="light" size="sm" @click="closePreview">Đóng</b-button>
                    <div class="modal-footer-actions">
                        <b-dropdown
                            id="admin-invoice-download"
                            text="Tải xuống"
                            extra-toggle-classes="nav-link-custom"
                            variant="success"
                            size="sm"
                        >
                            <b-dropdown-item href="#" @click.prevent="downloadFormFile('pdf')">
                                <i class="fas fa-file-pdf mr-1"></i> Tải PDF
                            </b-dropdown-item>
                            <b-dropdown-item href="#" @click.prevent="downloadFormFile('xml')">
                                <i class="fas fa-file-code mr-1"></i> Tải XML
                            </b-dropdown-item>
                        </b-dropdown>
                        <b-button variant="info" size="sm" @click="printPreview">
                            <i class="fas fa-print mr-1"></i> In hóa đơn
                        </b-button>
                    </div>
                </div>
            </template>
        </b-modal>
    </div>
</template>

<script>
import axios from '@/plugins/axios'
import PaginationBar from '@/views/components/pagination_bar.vue'

export default {
    name: 'AdminFormInvoiceList',
    components: { PaginationBar },
    data() {
        return {
            isBusy: false,
            items: [],
            page: 1,
            size: 10,
            total: 0,
            pageSizes: [10, 20, 50, 100],
            filters: { q: '', category: null, type: null, status: null, documentType: null },
            iframe: { src: 'about:blank', srcdoc: '', form_id: null },
            fields: [
                { key: 'id', label: 'STT', thStyle: { width: '60px' } },
                { key: 'name', label: 'Tên mẫu' },
                { key: 'category', label: 'Loại hóa đơn', thStyle: { width: '150px' } },
                { key: 'type', label: 'Loại thuế suất', thStyle: { width: '160px' } },
                { key: 'photo', label: 'Ảnh', thStyle: { width: '100px' } },
                { key: 'status', label: 'Trạng thái', thStyle: { width: '120px' } },
                { key: 'option', label: 'Chức năng', thStyle: { width: '100px' }, thClass: 'text-center', tdClass: 'text-center align-middle' }
            ],
            categoryOptions: [
                { value: 1, text: 'Hóa đơn giá trị gia tăng' },
                { value: 2, text: 'Hóa đơn bán hàng' },
                { value: 6, text: 'Phiếu xuất kho' }
            ],
            typeOptions: [
                { value: -1, text: 'Đã bao gồm thuế' },
                { value: 0, text: 'Không sử dụng thuế suất' },
                { value: 1, text: 'Một thuế suất' },
                { value: 2, text: 'Nhiều thuế suất' }
            ],
            statusOptions: [
                { value: 1, text: 'Kích hoạt' },
                { value: 0, text: 'Chưa kích hoạt' }
            ],
            documentTypeOptions: [
                { value: 0, text: 'Hóa đơn / phiếu xuất kho' },
                { value: 1, text: 'Thông báo sai sót' },
                { value: 2, text: 'Tờ khai ĐKTĐ-HĐĐT' }
            ]
        }
    },
    mounted() { this.fetch() },
    beforeDestroy() { this.releasePreviewUrl() },
    methods: {
        reload() { this.fetch() },
        async fetch() {
            this.isBusy = true
            try {
                const internal = [1, 2].includes(Number(this.filters.documentType))
                const body = { q: this.filters.q || undefined, category: internal ? null : this.filters.category, type: internal ? null : this.filters.type, status: this.filters.status, documentType: this.filters.documentType }
                const { data } = await axios.post('/administrator/form-invoices/list', body, { params: { page: Math.max(0, this.page - 1), size: this.size } })
                this.items = (data.items || []).map(it => ({
                    id: it.id,
                    name: it.name,
                    serial: (it.formCode || '') + (it.serial || ''),
                    category: it.category,
                    stockIssueType: it.stockIssueType,
                    type: it.type,
                    status: it.status,
                    photo: it.photo,
                    documentType: it.documentType,
                }))
                this.total = data.total || 0
            } catch (e) {
                this.$bvToast && this.$bvToast.toast('Không thể tải danh sách mẫu hóa đơn', { title: 'Lỗi', variant: 'danger', solid: true, autoHideDelay: 3000 })
            } finally { this.isBusy = false }
        },
        getCategoryText(val, stockIssueType) {
            if (Number(val) === 6) {
                return Number(stockIssueType) === 2 ? 'PXK hàng gửi bán đại lý' : 'PXK vận chuyển nội bộ'
            }
            const opt = this.categoryOptions.find(o => o.value === Number(val))
            return opt ? opt.text : (val || '—')
        },
        getTypeText(val) {
            const opt = this.typeOptions.find(o => o.value === Number(val))
            return opt ? opt.text : (val || '—')
        },
        applyFilters() { this.page = 1; this.fetch() },
        onPageChange(page) { this.page = Number(page) || 1; this.fetch() },
        onPageSizeChange(size) { this.size = Number(size) || this.size; this.page = 1; this.fetch() },
        goCreate() { this.$router.push({ name: 'admin-form-invoice-create' }) },
        edit(item) { this.$router.push({ name: 'admin-form-invoice-edit', params: { id: item.id } }) },
        closePreview() {
            this.releasePreviewUrl()
            this.$root.$emit('bv::hide::modal', 'adminModalFormInvoice')
        },
        releasePreviewUrl() {
            if (this.iframe.src && this.iframe.src.startsWith('blob:')) URL.revokeObjectURL(this.iframe.src)
            this.iframe.src = 'about:blank'
            this.iframe.srcdoc = ''
        },
        async preview(item) {
            if (!item.id) return
            try {
                const { data } = await axios.get(`/administrator/form-invoices/${item.id}/view`, {
                    responseType: 'blob',
                    headers: { Accept: 'application/pdf' }
                })
                this.releasePreviewUrl()
                const blob = data instanceof Blob ? data : new Blob([data], { type: 'application/pdf' })
                this.iframe.form_id = item.id
                this.iframe.src = URL.createObjectURL(blob)
                this.$root.$emit('bv::show::modal', 'adminModalFormInvoice')
            } catch (e) {
                this.$bvToast && this.$bvToast.toast('Không thể tạo bản xem mẫu', { title: 'Lỗi', variant: 'danger', solid: true })
            }
        },
        async downloadFormFile(type) {
            const id = this.iframe.form_id
            if (!id) return
            const ext = type === 'pdf' ? 'pdf' : 'xml'
            const mime = type === 'pdf' ? 'application/pdf' : 'application/xml;charset=utf-8'
            try {
                const { data } = await axios.get(`/administrator/form-invoices/${id}/download-${ext}`, {
                    responseType: 'blob',
                    headers: { Accept: mime }
                })
                const blob = data instanceof Blob ? data : new Blob([data], { type: mime })
                const url = URL.createObjectURL(blob)
                const link = document.createElement('a')
                link.href = url
                link.download = `mau-hoa-don-${id}.${ext}`
                document.body.appendChild(link)
                link.click()
                document.body.removeChild(link)
                URL.revokeObjectURL(url)
            } catch (e) {
                this.$bvToast && this.$bvToast.toast('Không thể tải tệp mẫu hóa đơn', { title: 'Lỗi', variant: 'danger', solid: true })
            }
        },
        printPreview() {
            const frame = document.getElementById('viewAdminInv')
            try {
                if (frame && frame.contentWindow) {
                    frame.contentWindow.focus()
                    frame.contentWindow.print()
                }
            } catch (e) {
                this.$bvToast && this.$bvToast.toast('Không thể in hóa đơn', { title: 'Lỗi', variant: 'danger', solid: true })
            }
        },
        async setStatus(id, status) {
            if (!confirm(status === 1 ? 'Kích hoạt mẫu này?' : 'Tạm ngưng mẫu này?')) return
            try {
                await axios.post(`/administrator/form-invoices/${id}/status`, { status })
                this.$bvToast && this.$bvToast.toast(status === 1 ? 'Đã kích hoạt' : 'Đã tạm ngưng', { title: 'Thành công', variant: 'success', solid: true })
                this.fetch()
            } catch (e) {
                const message = e && e.response && e.response.data && e.response.data.message
                    ? e.response.data.message
                    : 'Cập nhật trạng thái thất bại'
                this.$bvToast && this.$bvToast.toast(message, { title: 'Lỗi', variant: 'danger', solid: true })
            }
        },
        async onDelete(item) {
            if (!confirm('Xóa mẫu này?')) return
            try {
                await axios.delete(`/administrator/form-invoices/${item.id}`)
                this.$bvToast && this.$bvToast.toast('Đã xóa', { title: 'Thành công', variant: 'success', solid: true })
                this.fetch()
            } catch (e) {
                this.$bvToast && this.$bvToast.toast('Xóa thất bại', { title: 'Lỗi', variant: 'danger', solid: true })
            }
        }
    }
}
</script>

<style scoped>
.form-invoices-admin .card.shadow-sm {
    border-radius: 10px;
}

.form-invoices-admin .card {
    border: 1px solid #e9ecef;
}

.form-invoices-admin .table-hover tbody tr:hover {
    background-color: #fafbfd;
}

.form-invoices-admin .btn-outline-primary {
    border-color: #dfe7ff;
}

.form-invoices-admin .btn-outline-primary:hover {
    background: #eef3ff;
}

.form-invoices-admin .table thead th {
    background: #f7f9fc;
    border-bottom: 1px solid #ecf0f6;
    color: #4a5568;
    font-weight: 700;
}

.table-modern thead th {
    background-color: #f9fafb;
    border-bottom: 2px solid #e5e7eb;
    position: sticky;
    top: 0;
    z-index: 1;
}

.table-compact td,
.table-compact th {
    padding: 0.5rem 0.75rem;
}

.table td {
    vertical-align: middle;
}

.table-modern tbody tr:hover {
    background-color: #f6f8fa;
}

.table-modern.table-striped tbody tr:nth-of-type(odd) {
    background-color: #fcfdff;
}

.table-modern {
    border-color: #e9ecef;
}

.badge {
    font-size: 13px;
    padding: 0.35em 0.65em;
}

.text-mono {
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", monospace;
}

.card-body {
    padding: 0.75rem 1rem;
}

.input-group-text {
    background-color: #f8f9fa;
    border-right: none;
}

.input-group .form-control:focus {
    border-color: #80bdff;
    box-shadow: 0 0 0 0.2rem rgba(0, 123, 255, 0.25);
}

.input-group .form-control {
    border-left: none;
}

.dropdown-item {
    font-size: 0.9rem;
    padding: 0.5rem 1rem;
}

.dropdown-item i {
    width: 20px;
    text-align: center;
}

.form-invoices-admin ::v-deep .table-action-dropdown .dropdown-item {
    text-align: center;
}

.form-preview-img {
    border-radius: 4px;
    height: 36px;
    object-fit: cover;
    width: 48px;
}

.invoice-preview-frame {
    min-height: 300px;
}
</style>
