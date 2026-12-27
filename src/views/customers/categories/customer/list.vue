<template>
    <div class="container-fluid py-3 customer-list">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
            <h4 class="mb-0 font-weight-bold">
                Danh mục khách hàng
            </h4>
            <div>
                <b-button size="sm" variant="outline-primary" class="mr-2" @click="reload">
                    <i class="fas fa-sync-alt"></i> Làm mới
                </b-button>
                <b-button size="sm" variant="outline-success" class="mr-2" to="/imports/customer">
                    <i class="fas fa-users"></i> Import khách hàng
                </b-button>
                <b-button size="sm" variant="success" @click="openCreate">
                    <i class="fas fa-plus"></i> Thêm khách hàng
                </b-button>
            </div>
        </div>

        <b-card class="mb-3 shadow-sm border-0">
            <b-row>
                <b-col md="5" class="mb-2">
                    <b-input-group>
                        <b-input-group-prepend is-text><i class="fas fa-search"></i></b-input-group-prepend>
                        <b-form-input
                            v-model.trim="filters.keyword"
                            placeholder="Tìm theo MST, Tên khách hàng hoặc Mã KH..."
                            @keyup.enter="applyFilters"
                        />
                    </b-input-group>
                </b-col>
                <b-col md="4" class="mb-2">
                    <b-form-select v-model="filters.status" :options="statusOptions">
                        <template #first>
                            <b-form-select-option :value="null">Tất cả trạng thái</b-form-select-option>
                        </template>
                    </b-form-select>
                </b-col>
                <b-col md="3" class="text-right">
                    <b-button variant="primary" block @click="applyFilters">Tìm kiếm</b-button>
                </b-col>
            </b-row>
        </b-card>

        <b-card class="shadow-sm border-0">
            <b-table
                bordered hover responsive small show-empty
                :items="list.data"
                :fields="fields"
                :busy="isBusy"
                empty-text="Không tìm thấy khách hàng nào"
            >
                <template #table-busy>
                    <div class="text-center text-primary my-2">
                        <b-spinner class="align-middle"></b-spinner>
                        <strong> Đang tải dữ liệu...</strong>
                    </div>
                </template>

                <template #cell(index)="{ index }">
                    {{ index + 1 + (list.current_page - 1) * list.per_page }}
                </template>

                <template #cell(companyName)="data">
                    <div class="font-weight-bold text-dark">{{ data.item.companyName || data.item.buyerName }}</div>
                    <small class="text-muted" v-if="data.item.taxCode">MST: {{ data.item.taxCode }}</small>
                </template>

                <template #cell(managedBy)>
                    <span class="font-weight-bold text-dark">{{ currentCompanyName || '---' }}</span>
                </template>

                <template #cell(status)="data">
                    <b-badge :variant="data.item.status === 1 ? 'success' : 'secondary'">
                        {{ data.item.status === 1 ? "Hoạt động" : "Ngừng hoạt động" }}
                    </b-badge>
                </template>

                <template #cell(option)="{ item }">
                    <b-dropdown size="sm" right variant="link" toggle-class="text-decoration-none" no-caret boundary="window">
                        <template #button-content><i class="fas fa-ellipsis-h text-muted"></i></template>
                        <b-dropdown-item @click="openEdit(item)"><i class="fas fa-edit mr-2"></i>Cập nhật</b-dropdown-item>
                        <b-dropdown-item @click="toggleLock(item)">
                            <i class="fas mr-2" :class="item.status == 1 ? 'fa-lock text-warning' : 'fa-unlock text-success'"></i>
                            {{ item.status == 1 ? "Khóa" : "Mở khóa" }}
                        </b-dropdown-item>
                        <b-dropdown-item class="text-danger" @click="deleteItem(item)">
                            <i class="fas fa-trash-alt mr-2"></i>Xóa
                        </b-dropdown-item>
                    </b-dropdown>
                </template>
            </b-table>

            <pagination-bar
                :current.sync="list.current_page"
                :size.sync="list.per_page"
                :total="list.total"
                :sizes="pageSizes"
                @page-change="onPageChange"
                @size-change="onPageSizeChange"
            />
        </b-card>

        <b-modal
            ref="customerModal"
            :title="form.id ? 'Cập nhật khách hàng' : 'Thêm khách hàng mới'"
            ok-title="Lưu dữ liệu"
            cancel-title="Bỏ qua"
            @ok.prevent="saveData"
            size="lg"
            :busy="isSaving"
        >
            <b-form>
                <b-row>
                    <b-col md="6">
                        <b-form-group label="Mã khách hàng" :state="state('code')">
                            <b-form-input v-model.trim="form.code" placeholder="KH001" :state="state('code')" />
                            <b-form-invalid-feedback :state="state('code')">{{ errors.code }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>
                    <b-col md="6">
                        <b-form-group label="Mã số thuế" :state="state('taxCode')">
                            <b-input-group>
                                <b-form-input
                                    v-model.trim="form.taxCode"
                                    placeholder="Nhập MST khách hàng"
                                    :state="state('taxCode')"
                                    :disabled="lookingUpTaxCode"
                                    @keyup.enter="lookupTaxCode"
                                />
                                <b-input-group-append>
                                    <b-button
                                        variant="outline-primary"
                                        :disabled="lookingUpTaxCode || !String(form.taxCode || '').trim()"
                                        title="Tra cứu thông tin người nộp thuế"
                                        @click="lookupTaxCode"
                                    >
                                        <b-spinner v-if="lookingUpTaxCode" small />
                                        <template v-else><i class="fas fa-search mr-1"></i>Tra cứu</template>
                                    </b-button>
                                </b-input-group-append>
                            </b-input-group>
                            <b-form-invalid-feedback :state="state('taxCode')">{{ errors.taxCode }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>

                    <b-col md="12">
                        <b-form-group label="Đơn vị mua hàng" :state="state('companyName')">
                            <b-form-input v-model.trim="form.companyName" placeholder="Tên đơn vị mua hàng" :state="state('companyName')" />
                            <b-form-invalid-feedback :state="state('companyName')">{{ errors.companyName }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>

                    <b-col md="6">
                        <b-form-group label="Người mua hàng" :state="state('buyerName')">
                            <b-form-input v-model.trim="form.buyerName" placeholder="Tên người mua hàng" :state="state('buyerName')" />
                            <b-form-invalid-feedback :state="state('buyerName')">{{ errors.buyerName }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>
                    <b-col md="6">
                        <b-form-group label="Số điện thoại" :state="state('phone')">
                            <b-form-input v-model.trim="form.phone" :state="state('phone')" />
                            <b-form-invalid-feedback :state="state('phone')">{{ errors.phone }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>

                    <b-col md="12">
                        <b-form-group label="Địa chỉ">
                            <b-form-input v-model="form.address" />
                        </b-form-group>
                    </b-col>

                    <b-col md="6">
                        <b-form-group label="Email nhận hóa đơn" :state="state('email')">
                            <b-form-input v-model.trim="form.email" type="email" :state="state('email')" />
                            <b-form-invalid-feedback :state="state('email')">{{ errors.email }}</b-form-invalid-feedback>
                        </b-form-group>
                    </b-col>
                    <b-col md="6">
                        <b-form-group label="Fax">
                            <b-form-input v-model="form.fax" />
                        </b-form-group>
                    </b-col>

                    <b-col md="6">
                        <b-form-group label="Số tài khoản ngân hàng">
                            <b-form-input v-model="form.bankAccountNumber" />
                        </b-form-group>
                    </b-col>
                    <b-col md="6">
                        <b-form-group label="Tại ngân hàng">
                            <b-form-input v-model="form.bankName" />
                        </b-form-group>
                    </b-col>
                </b-row>

                <b-form-group label="Ghi chú">
                    <b-form-textarea v-model="form.description" rows="2"></b-form-textarea>
                </b-form-group>

                <b-form-group label="Trạng thái">
                    <b-form-checkbox v-model="form.status" :value="1" :unchecked-value="0" switch>
                        {{ form.status === 1 ? "Đang hoạt động" : "Ngừng hoạt động" }}
                    </b-form-checkbox>
                </b-form-group>
            </b-form>
        </b-modal>
    </div>
</template>

<script>
import axios from "@/plugins/axios";
import { pageFrom, pageItems, pageTo, pageTotal } from "@/utils/pagination";
import { email, firstError, hasErrors, phone, required, taxCode } from "@/utils/validators";
import PaginationBar from "@/views/components/pagination_bar.vue";

export default {
    components: { PaginationBar },
    data() {
        return {
            isBusy: false,
            isSaving: false,
            lookingUpTaxCode: false,
            currentCompanyName: "",
            list: {
                data: [],
                total: 0,
                per_page: 10,
                current_page: 1,
                from: 0,
                to: 0,
            },
            pageSizes: [10, 20, 50, 100],
            filters: { keyword: "", status: null },
            statusOptions: [
                { value: 1, text: "Hoạt động" },
                { value: 0, text: "Ngừng hoạt động" },
            ],
            fields: [
                { key: "index", label: "#", tdClass: "text-center" },
                { key: "code", label: "Mã KH" },
                { key: "companyName", label: "Khách hàng" },
                { key: "managedBy", label: "Đơn vị quản lý" },
                { key: "phone", label: "Điện thoại" },
                { key: "status", label: "Trạng thái", tdClass: "text-center" },
                { key: "option", label: "Thao tác", thClass: "text-center", tdClass: "text-center align-middle" },
            ],
            form: this.initForm(),
            errors: {},
        };
    },
    mounted() {
        this.loadProfile();
        this.loadData();
    },
    methods: {
        initForm() {
            return {
                id: null,
                code: "",
                taxCode: "",
                companyName: "",
                buyerName: "",
                fax: "",
                address: "",
                phone: "",
                email: "",
                bankAccountNumber: "",
                bankName: "",
                description: "",
                status: 1,
            };
        },
        async loadProfile() {
            try {
                const appCompany = this.$app?.info?.company || {};
                if (appCompany.name) {
                    this.currentCompanyName = appCompany.name;
                    return;
                }
                const res = await axios.get("/auth/info", {
                    meta: { suppressGlobalErrorToast: true },
                });
                const company = res.data?.company || {};
                this.currentCompanyName = company.name || "";
            } catch (e) {
                this.currentCompanyName = "";
            }
        },
        async loadData() {
            this.isBusy = true;
            try {
                const res = await axios.post("/categories/customer/list", this.filters, {
                    params: {
                        page: this.list.current_page - 1,
                        size: this.list.per_page,
                    },
                });
                const d = res.data;
                this.list.data = pageItems(d);
                this.list.total = pageTotal(d);
                this.list.from = pageFrom(d, this.list.current_page, this.list.per_page);
                this.list.to = pageTo(d, this.list.data.length, this.list.current_page, this.list.per_page);
            } catch (error) {
                if (error?.response?.status === 403) return;
                this.$toastr && this.$toastr.error(error?.response?.data?.message || "Lỗi tải danh sách khách hàng", "Lỗi");
            } finally {
                this.isBusy = false;
            }
        },
        applyFilters() {
            this.list.current_page = 1;
            this.loadData();
        },
        reload() {
            this.filters = { keyword: "", status: null };
            this.applyFilters();
        },
        onPageChange(page) {
            this.list.current_page = page;
            this.loadData();
        },
        onPageSizeChange(size) {
            this.list.per_page = Number(size) || this.list.per_page;
            this.list.current_page = 1;
            this.loadData();
        },
        openCreate() {
            this.form = this.initForm();
            this.errors = {};
            this.$refs.customerModal.show();
        },
        openEdit(item) {
            this.form = { ...item };
            this.errors = {};
            this.$refs.customerModal.show();
        },
        state(field) {
            return this.errors[field] ? false : null;
        },
        validateForm() {
            const customerNameError = this.hasCustomerNameInfo()
                ? null
                : "Vui lòng nhập Đơn vị mua hàng hoặc Người mua hàng";
            this.errors = {
                code: required(this.form.code, "Vui lòng nhập mã khách hàng"),
                companyName: customerNameError,
                buyerName: customerNameError,
                taxCode: taxCode(this.form.taxCode),
                email: email(this.form.email),
                phone: phone(this.form.phone),
            };
            Object.keys(this.errors).forEach((key) => {
                if (!this.errors[key]) delete this.errors[key];
            });
            return !hasErrors(this.errors);
        },
        async lookupTaxCode() {
            let taxCode = String(this.form.taxCode || "").replace(/\s+/g, "");
            if (/^\d{13}$/.test(taxCode)) taxCode = `${taxCode.slice(0, 10)}-${taxCode.slice(10)}`;
            if (!/^(?:\d{10}(?:-\d{3})?|\d{12})$/.test(taxCode)) {
                this.$toastr && this.$toastr.error(
                    "Mã số thuế phải gồm 10 số, 10 số-3 số chi nhánh hoặc 12 số",
                    "Tra cứu mã số thuế"
                );
                return;
            }

            this.lookingUpTaxCode = true;
            try {
                const { data } = await axios.get(`/tax-code-lookup/${encodeURIComponent(taxCode)}`, {
                    meta: { suppressGlobalErrorToast: true },
                });
                this.form.taxCode = data.taxCode || taxCode;
                this.form.companyName = data.name || this.form.companyName;
                this.form.address = data.address || this.form.address;
                delete this.errors.taxCode;
                const status = data.status ? ` - ${data.status}` : "";
                this.$toastr && this.$toastr.success(
                    `Đã lấy thông tin: ${data.name}${status}`,
                    "Tra cứu mã số thuế"
                );
            } catch (e) {
                const message = e?.response?.data?.message || "Không tra cứu được mã số thuế lúc này";
                this.$toastr && this.$toastr.error(message, "Tra cứu mã số thuế");
            } finally {
                this.lookingUpTaxCode = false;
            }
        },
        hasCustomerNameInfo() {
            return [this.form.companyName, this.form.buyerName].some((value) => String(value || "").trim());
        },
        async saveData() {
            if (!this.validateForm()) {
                this.$toastr && this.$toastr.warning(firstError(Object.values(this.errors)) || "Vui lòng kiểm tra lại thông tin", "Cảnh báo");
                return;
            }
            this.isSaving = true;
            try {
                await axios.post("/categories/customer/save", this.form, {
                    meta: { suppressGlobalErrorToast: true },
                });
                this.$toastr && this.$toastr.success("Lưu khách hàng thành công", "Thành công");
                this.$refs.customerModal.hide();
                this.loadData();
            } catch (e) {
                this.$toastr && this.$toastr.error(e.response?.data?.message || "Lỗi lưu dữ liệu", "Lỗi");
            } finally {
                this.isSaving = false;
            }
        },
        async toggleLock(item) {
            try {
                const newStatus = item.status === 1 ? 0 : 1;
                await axios.post("/categories/customer/save", { ...item, status: newStatus }, {
                    meta: { suppressGlobalErrorToast: true },
                });
                this.$toastr && this.$toastr.success("Cập nhật trạng thái thành công", "Thành công");
                this.loadData();
            } catch (e) {
                this.$toastr && this.$toastr.error("Thao tác thất bại", "Lỗi");
            }
        },
        async deleteItem(item) {
            if (!item || !item.id) return;
            const label = item.companyName || item.buyerName || item.code || item.id;
            if (!window.confirm(`Xóa khách hàng "${label}"?`)) return;
            try {
                await axios.delete(`/categories/customer/${item.id}`, {
                    meta: { suppressGlobalErrorToast: true },
                });
                this.$toastr && this.$toastr.success("Xóa khách hàng thành công", "Thành công");
                this.loadData();
            } catch (e) {
                this.$toastr && this.$toastr.error(e.response?.data?.message || "Xóa khách hàng thất bại", "Lỗi");
            }
        }
    }
};
</script>

<style scoped>
.customer-list .card { border-radius: 8px; }
.bg-light { background-color: #f1f3f5 !important; }
</style>
