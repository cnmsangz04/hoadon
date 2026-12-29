<template>
  <div class="auth-page">
    <div class="auth-container">
      <div class="brand-side">
        <div class="brand-inner">
          <img class="logo" :src="require('@/assets/images/logo/logo-hoadon.png')" alt="logo" />
          <h2>{{ $t('brand.title') }}</h2>
          <p class="text-muted">{{ $t('auth.registerIntro') }}</p>
        </div>
      </div>

      <div class="form-side d-flex justify-content-center align-items-center">
        <b-card class="auth-card shadow-lg">
          <div class="text-center mb-4">
            <h4 class="mb-1">{{ $t('auth.register') }}</h4>
            <small class="text-muted">{{ $t('auth.registerHint') }}</small>
          </div>

          <b-form @submit.prevent="submit">
            <template v-if="step === 1">
            <b-form-group :label="$t('auth.companyName')" :state="state('companyName')">
              <div class="input-with-icon">
                <b-form-input v-model.trim="form.companyName" :state="state('companyName')" required :placeholder="$t('auth.companyNamePlaceholder')" />
              </div>
              <b-form-invalid-feedback :state="state('companyName')">{{ errors.companyName }}</b-form-invalid-feedback>
            </b-form-group>

            <b-form-group :label="$t('auth.taxCode')" :state="state('taxcode')">
              <b-input-group>
                <b-form-input
                  v-model.trim="form.taxcode"
                  :state="state('taxcode')"
                  required
                  :placeholder="$t('auth.taxCodePlaceholder')"
                  :disabled="lookingUpTaxCode"
                  @keyup.enter="lookupTaxCode"
                />
                <b-input-group-append>
                  <b-button
                    variant="outline-primary"
                    :disabled="lookingUpTaxCode || !String(form.taxcode || '').trim()"
                    title="Tra cứu thông tin doanh nghiệp"
                    @click="lookupTaxCode"
                  >
                    <b-spinner v-if="lookingUpTaxCode" small />
                    <template v-else><i class="fas fa-search mr-1"></i>Tra cứu</template>
                  </b-button>
                </b-input-group-append>
              </b-input-group>
              <b-form-invalid-feedback :state="state('taxcode')">{{ errors.taxcode }}</b-form-invalid-feedback>
            </b-form-group>

            <b-form-group :label="$t('auth.address')" :state="state('address')">
              <div class="input-with-icon">
                <b-form-input v-model.trim="form.address" :state="state('address')" required :placeholder="$t('auth.addressPlaceholder')" />
              </div>
              <b-form-invalid-feedback :state="state('address')">{{ errors.address }}</b-form-invalid-feedback>
            </b-form-group>

            <b-form-row>
              <b-col md="6">
                <b-form-group label="Email" :state="state('email')">
                  <div class="input-with-icon">
                    <b-form-input v-model.trim="form.email" type="email" :state="state('email')" required :placeholder="$t('auth.companyEmail')" />
                  </div>
                  <b-form-invalid-feedback :state="state('email')">{{ errors.email }}</b-form-invalid-feedback>
                </b-form-group>
              </b-col>
              <b-col md="6">
                <b-form-group :label="$t('auth.phone')" :state="state('phone')">
                  <div class="input-with-icon">
                    <b-form-input v-model.trim="form.phone" :state="state('phone')" :placeholder="$t('auth.phonePlaceholder')" />
                  </div>
                  <b-form-invalid-feedback :state="state('phone')">{{ errors.phone }}</b-form-invalid-feedback>
                </b-form-group>
              </b-col>
            </b-form-row>

            <b-form-group :label="$t('auth.contact')">
              <div class="input-with-icon">
                <b-form-input v-model.trim="form.contactName" :placeholder="$t('auth.contactPlaceholder')" />
              </div>
            </b-form-group>

            <b-button type="submit" block variant="primary" class="submit-btn" :disabled="loading || !canSubmit">
              <span v-if="loading"><b-spinner small class="mr-2" />{{ $t('auth.registering') }}</span>
              <span v-else>{{ $t('auth.submitRegistration') }}</span>
            </b-button>
            </template>

            <template v-else>
              <b-alert show variant="info">
                {{ $t('auth.otpSent', { email: maskedEmail }) }}
              </b-alert>
              <b-form-group :label="$t('auth.otpLabel')">
                <b-form-input v-model.trim="otp" inputmode="numeric" maxlength="6" autocomplete="one-time-code" :placeholder="$t('auth.otpPlaceholder')" />
              </b-form-group>
              <b-button type="submit" block variant="primary" class="submit-btn" :disabled="loading || otp.length !== 6">
                <span v-if="loading"><b-spinner small class="mr-2" />{{ $t('auth.verifyingOtp') }}</span>
                <span v-else>{{ $t('auth.verifyOtp') }}</span>
              </b-button>
              <div class="d-flex justify-content-between mt-3 small">
                <b-link :disabled="loading" @click.prevent="backToDetails">{{ $t('auth.editEmail') }}</b-link>
                <b-link :disabled="loading || resendSeconds > 0" @click.prevent="resendOtp">
                  {{ resendSeconds > 0 ? $t('auth.resendIn', { seconds: resendSeconds }) : $t('auth.resendOtp') }}
                </b-link>
              </div>
            </template>
          </b-form>

          <div class="text-center mt-3">
            <b-link @click.prevent="$router.push('/auth/login')">{{ $t('auth.backToLogin') }}</b-link>
          </div>
        </b-card>
      </div>
    </div>
  </div>
</template>

<script>
import axios from '@/plugins/axios'
import { email, firstError, hasErrors, phone, required, taxCode } from '@/utils/validators'

export default {
  name: 'AuthRegister',
  data() {
    return {
      loading: false,
      step: 1,
      otp: '',
      requestId: '',
      expiresAt: null,
      resendAvailableAt: null,
      resendSeconds: 0,
      countdownTimer: null,
      lookingUpTaxCode: false,
      form: {
        companyName: '',
        taxcode: '',
        address: '',
        email: '',
        phone: '',
        contactName: '',
      },
      errors: {},
    }
  },
  computed: {
    canSubmit() {
      return this.form.companyName
        && this.form.taxcode
        && this.form.address
        && this.form.email
    },
    maskedEmail() {
      const value = String(this.form.email || '')
      const at = value.indexOf('@')
      if (at <= 1) return value
      return `${value.slice(0, 2)}***${value.slice(at)}`
    },
  },
  methods: {
    state(field) {
      return this.errors[field] ? false : null
    },
    validate() {
      this.errors = {
        companyName: required(this.form.companyName, 'Vui lòng nhập tên công ty'),
        taxcode: firstError([
          required(this.form.taxcode, 'Vui lòng nhập mã số thuế'),
          taxCode(this.form.taxcode),
        ]),
        address: required(this.form.address, 'Vui lòng nhập địa chỉ công ty'),
        email: firstError([
          required(this.form.email, 'Vui lòng nhập email'),
          email(this.form.email),
        ]),
        phone: phone(this.form.phone),
      }
      Object.keys(this.errors).forEach(key => {
        if (!this.errors[key]) delete this.errors[key]
      })
      return !hasErrors(this.errors)
    },
    async lookupTaxCode() {
      let taxcode = String(this.form.taxcode || '').replace(/\s+/g, '')
      if (/^\d{13}$/.test(taxcode)) taxcode = `${taxcode.slice(0, 10)}-${taxcode.slice(10)}`
      if (!/^(?:\d{10}(?:-\d{3})?|\d{12})$/.test(taxcode)) {
        this.errors.taxcode = 'Mã số thuế phải gồm 10 số, 10 số-3 số chi nhánh hoặc 12 số'
        return
      }

      this.lookingUpTaxCode = true
      try {
        const { data } = await axios.get(`/auth/tax-code-lookup/${encodeURIComponent(taxcode)}`, {
          meta: { suppressGlobalErrorToast: true },
        })
        this.form.taxcode = data.taxCode || taxcode
        this.form.companyName = data.name || this.form.companyName
        this.form.address = data.address || this.form.address
        delete this.errors.taxcode
        delete this.errors.companyName
        delete this.errors.address
        const status = data.status ? ` - ${data.status}` : ''
        this.$toastr && this.$toastr.success(`Đã lấy thông tin: ${data.name}${status}`, 'Tra cứu mã số thuế')
      } catch (e) {
        const message = e?.response?.data?.message || 'Không tra cứu được mã số thuế lúc này'
        this.$toastr && this.$toastr.error(message, 'Tra cứu mã số thuế')
      } finally {
        this.lookingUpTaxCode = false
      }
    },
    async submit() {
      if (this.step === 2) {
        await this.verifyOtp()
        return
      }
      if (!this.validate()) return
      this.loading = true
      try {
        const res = await axios.post('/auth/register', { ...this.form }, {
          meta: { suppressGlobalErrorToast: true },
        })
        this.requestId = res?.data?.requestId || ''
        this.expiresAt = res?.data?.expiresAt || null
        this.resendAvailableAt = res?.data?.resendAvailableAt || null
        this.otp = ''
        this.step = 2
        this.startCountdown()
        const message = res?.data?.message || this.$t('auth.otpQueued')
        this.$toastr && this.$toastr.success(message)
      } catch (e) {
        const data = e?.response?.data
        const msg = (typeof data === 'string' && data) || data?.message || e.message || 'Đăng ký thất bại'
        this.$toastr && this.$toastr.error(msg)
      } finally {
        this.loading = false
      }
    },
    async verifyOtp() {
      this.loading = true
      try {
        const { data } = await axios.post('/auth/register/verify-otp', {
          requestId: this.requestId,
          otp: this.otp,
        }, { meta: { suppressGlobalErrorToast: true } })
        this.$toastr && this.$toastr.success(data?.message || this.$t('auth.otpVerified'))
        this.$router.push('/auth/login')
      } catch (e) {
        const data = e?.response?.data
        const msg = (typeof data === 'string' && data) || data?.message || this.$t('auth.otpInvalid')
        this.$toastr && this.$toastr.error(msg)
      } finally {
        this.loading = false
      }
    },
    async resendOtp() {
      if (!this.requestId || this.resendSeconds > 0) return
      this.loading = true
      try {
        const { data } = await axios.post('/auth/register/resend-otp', { requestId: this.requestId }, {
          meta: { suppressGlobalErrorToast: true },
        })
        this.expiresAt = data?.expiresAt || null
        this.resendAvailableAt = data?.resendAvailableAt || null
        this.otp = ''
        this.startCountdown()
        this.$toastr && this.$toastr.success(data?.message || this.$t('auth.otpResent'))
      } catch (e) {
        const data = e?.response?.data
        const msg = (typeof data === 'string' && data) || data?.message || this.$t('auth.otpResendFailed')
        this.$toastr && this.$toastr.error(msg)
      } finally {
        this.loading = false
      }
    },
    startCountdown() {
      if (this.countdownTimer) clearInterval(this.countdownTimer)
      const update = () => {
        const value = this.resendAvailableAt ? new Date(this.resendAvailableAt).getTime() - Date.now() : 0
        this.resendSeconds = Math.max(0, Math.ceil(value / 1000))
        if (this.resendSeconds <= 0 && this.countdownTimer) {
          clearInterval(this.countdownTimer)
          this.countdownTimer = null
        }
      }
      update()
      this.countdownTimer = setInterval(update, 1000)
    },
    backToDetails() {
      this.step = 1
      this.otp = ''
      this.requestId = ''
      if (this.countdownTimer) clearInterval(this.countdownTimer)
      this.countdownTimer = null
    },
  },
  beforeDestroy() {
    if (this.countdownTimer) clearInterval(this.countdownTimer)
  },
}
</script>

<style scoped>
.auth-page {
  height: 100vh;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #eef2f7 0%, #f8f9fb 50%, #f1f4f9 100%);
}
.auth-container {
  width: 100%;
  max-width: 980px;
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  gap: 24px;
  padding: 16px;
}
.brand-side {
  background: rgba(255,255,255,0.85);
  backdrop-filter: saturate(1.2) blur(8px);
  border-radius: 16px;
  box-shadow: 0 8px 24px rgba(17, 24, 39, 0.06);
  display: flex;
}
.brand-inner { margin: auto; text-align: center; padding: 28px; }
.logo { width: 72px; height: 72px; object-fit: contain; margin-bottom: 10px; }
.brand-inner h2 { margin: 0 0 6px; font-weight: 600; }
.brand-inner p { margin: 0; color: #6c757d; }
.auth-card {
  width: 100%;
  max-width: 500px;
  padding: 22px 24px;
  border-radius: 16px;
  border: 1px solid rgba(0,0,0,0.04);
  background: rgba(255,255,255,0.92);
  backdrop-filter: saturate(1.2) blur(6px);
  box-shadow: 0 10px 30px rgba(17, 24, 39, 0.08);
  animation: fadeIn .28s ease;
}
.auth-card .text-muted { color: #6c757d !important; }
.input-with-icon { display: flex; align-items: center; gap: .6rem; }
.input-with-icon i { color: #8a94a6; font-size: 1.05rem; width: 18px; text-align: center; flex: 0 0 18px; }
:deep(.form-control), :deep(input.form-control) {
  border-radius: 10px;
  border: 1px solid #e5e7eb;
  padding: 10px 12px;
  transition: box-shadow .15s ease, border-color .15s ease;
}
:deep(.form-control:focus) {
  border-color: #84a9ff;
  box-shadow: 0 0 0 3px rgba(132, 169, 255, 0.25);
}
.submit-btn { border-radius: 12px; padding: 10px 14px; }
:deep(.btn-primary) { background: linear-gradient(180deg, #4f77ff, #3b66f0); border: none; }
:deep(.btn-primary:hover) { filter: brightness(1.03); }
@media (max-width: 768px) {
  .auth-container { grid-template-columns: 1fr; gap: 12px; padding: 12px; }
  .brand-side { display: none; }
  .auth-card { width: 100%; max-width: none; max-height: calc(100vh - 24px); overflow: auto; }
}
@keyframes fadeIn { from { opacity: 0; transform: translateY(10px); } to { opacity: 1; } }
</style>
