<template>
  <section class="ai-invoice-assistant" :class="{ 'is-embedded': embedded }">
    <header v-if="!embedded" class="assistant-heading">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="m12 3 2.4 6.6L21 12l-6.6 2.4L12 21l-2.4-6.6L3 12l6.6-2.4L12 3Z" />
        <path d="m20 2 .7 2.3L23 5l-2.3.7L20 8l-.7-2.3L17 5l2.3-.7L20 2Z" />
      </svg>
      <h3>{{ $t('invoiceAiAssistant.title') }}</h3>
    </header>
    <div class="assistant-workflow">
      <template v-if="!embedded">
      <div class="command-composer" :class="{ 'is-disabled': busy || !!proposalId }">
        <textarea
          :id="commandInputId"
          ref="commandInput"
          v-model.trim="command"
          class="command-input"
          rows="2"
          maxlength="2000"
          :placeholder="$t('invoiceAiAssistant.example')"
          :disabled="busy || !!proposalId"
          :aria-label="$t('invoiceAiAssistant.request')"
          @keydown.ctrl.enter.prevent="preview"
          @keydown.meta.enter.prevent="preview"
        ></textarea>
      </div>
      <div class="command-footer">
        <span class="command-hint"><i class="far fa-check-circle" aria-hidden="true"></i>{{ $t('invoiceAiAssistant.previewBeforeApply') }}</span>
        <button type="button" class="analyze-button" :title="$t('invoiceAiAssistant.analyze') + ' (Ctrl + Enter)'"
                :disabled="busy || !command || !!proposalId" @click="preview">
          <b-spinner v-if="busy" small />
          <span>{{ busy ? $t('invoiceAiAssistant.analyzing') : $t('invoiceAiAssistant.analyze') }}</span>
          <i v-if="!busy" class="fas fa-arrow-right" aria-hidden="true"></i>
        </button>
      </div>
      </template>

      <b-alert v-if="error && !previewVisible" show variant="danger" class="assistant-error mt-2 mb-0">{{ error }}</b-alert>

      <div v-if="proposalId || choices.length" class="proposal-summary" role="status">
        <div>
          <strong>{{ proposalId ? $t('invoiceAiAssistant.proposalCreated') : $t('invoiceAiAssistant.needsInformation') }}</strong>
          <span>{{ proposalId && after ? $t('invoiceAiAssistant.rowsCheck', { count: (after.detail || []).length }) : $t('invoiceAiAssistant.reviewRequired') }}</span>
        </div>
        <b-button size="sm" variant="outline-primary" :disabled="busy" @click="previewVisible = true">{{ $t('invoiceAiAssistant.viewProposal') }}</b-button>
      </div>

      <b-modal v-model="previewVisible" size="xl" centered scrollable
               :title="category === 6 ? $t('invoiceAiAssistant.stockIssueReview') : $t('invoiceAiAssistant.invoiceReview')"
               content-class="invoice-assistant-modal" dialog-class="invoice-assistant-dialog"
               body-class="invoice-assistant-body" footer-class="invoice-assistant-footer"
               :no-close-on-backdrop="busy" :no-close-on-esc="busy" :hide-header-close="busy">
        <b-alert v-if="error" ref="previewError" show variant="danger" class="assistant-error mb-3" role="alert" tabindex="-1">{{ error }}</b-alert>
        <div v-if="choices.length" class="choice-box">
          <b-alert show :variant="status === 'NEEDS_SELECTION' ? 'warning' : 'info'" class="mb-2">{{ message }}</b-alert>
          <b-form-group v-for="choice in choices" :key="choice.actionId" :label="choiceLabel(choice)">
            <b-form-select
              v-if="choice.candidates && choice.candidates.length"
              v-model="selections[choice.actionId]"
              :options="candidateOptions(choice)"
            />
              <div v-else class="text-danger small">{{ $t('invoiceAiAssistant.incomplete') }}</div>
          </b-form-group>
        </div>

        <div v-if="proposalId && after" class="preview-box">
          <div class="preview-information">
            <dl class="preview-invoice">
              <div><dt>{{ $t('invoiceAiAssistant.issueDate') }}</dt><dd>{{ dateLabel(after.dateExport) }}</dd></div>
              <div><dt>{{ $t('invoiceAiAssistant.orderCode') }}</dt><dd>{{ after.orderCode || '—' }}</dd></div>
              <div><dt>{{ $t('invoiceAiAssistant.payment') }}</dt><dd>{{ paymentLabel(after.paymentType) }}</dd></div>
              <div><dt>{{ $t('invoiceAiAssistant.currency') }}</dt><dd>{{ after.currency || 'VND' }}<span v-if="after.currency && after.currency !== 'VND'"> · {{ $t('invoiceAiAssistant.exchangeRate') }} {{ formatMoney(after.exchangeRate) }}</span></dd></div>
            </dl>
          </div>
          <section class="preview-customer">
            <h5>{{ $t('invoiceAiAssistant.buyerInfo') }}</h5>
            <strong class="preview-customer-name">{{ customerLabel(after.customer) }}</strong>
            <dl class="preview-facts">
              <div v-for="field in customerFields" :key="field.key" :class="{ 'is-wide': field.key === 'address' }">
                <dt>{{ field.label }}</dt><dd>{{ field.value }}</dd>
              </div>
            </dl>
          </section>
          <div class="preview-heading">
            <h5>{{ $t('invoiceAiAssistant.goodsServices') }}</h5>
            <span class="preview-count">{{ (after.detail || []).length }} · {{ after.currency || 'VND' }}</span>
          </div>
          <div v-if="duplicateRows" class="preview-warning" role="alert">
            <i class="fas fa-exclamation-triangle" aria-hidden="true"></i>
            {{ $t('invoiceAiAssistant.duplicateWarning', { count: duplicateRows }) }}
          </div>
          <b-table
            class="preview-table mb-0"
            small responsive
            :items="after.detail || []"
            :fields="previewFields"
            :tbody-tr-class="previewRowClass"
            show-empty
            :empty-text="$t('invoiceAiAssistant.noGoods')"
          >
            <template #cell(num)="data">{{ data.index + 1 }}</template>
            <template #cell(code)="data">{{ data.item.code || '—' }}</template>
            <template #cell(name)="data">
              <span class="preview-product-name">{{ data.item.name || '—' }}</span>
            </template>
            <template #cell(quantity)="data">{{ formatQuantity(data.item.quantity) }}</template>
            <template #cell(price)="data">{{ formatMoney(data.item.price) }}</template>
            <template #cell(vatRate)="data">{{ vatRateLabel(data.item.vatRate) }}</template>
            <template #cell(vatAmount)="data">{{ formatMoney(data.item.vatAmount) }}</template>
            <template #cell(amount)="data">{{ formatMoney(data.item.amount) }}</template>
          </b-table>
          <div v-if="after.amountInWords" class="preview-amount-words">
            <span>{{ $t('invoiceAiAssistant.amountInWords') }}</span>
            <p>{{ after.amountInWords }}</p>
          </div>
        </div>
        <template #modal-footer>
          <div class="preview-footer">
            <dl v-if="proposalId && after" class="preview-totals">
              <div><dt>{{ $t('invoiceAiAssistant.goodsTotal') }}</dt><dd>{{ formatMoney(after.total) }}</dd></div>
              <div v-if="category === 1"><dt>{{ $t('invoiceAiAssistant.taxTotal') }}</dt><dd>{{ formatMoney(after.vatAmount) }}</dd></div>
              <div class="preview-grand-total"><dt>{{ $t('invoiceAiAssistant.totalPayment') }}</dt><dd>{{ formatMoney(after.amount) }} <span>{{ after.currency || 'VND' }}</span></dd></div>
            </dl>
            <div class="preview-actions">
              <span v-if="proposalId" class="preview-save-note">{{ applyLocally ? $t('invoiceAiAssistant.stockNotSaved') : $t('invoiceAiAssistant.draftSaved') }}</span>
              <div class="preview-action-buttons">
                <b-button size="sm" variant="outline-secondary" :disabled="busy" @click="previewVisible = false">{{ $t('invoiceAiAssistant.close') }}</b-button>
                <b-button size="sm" variant="outline-secondary" :disabled="busy" @click="cancel">{{ $t('invoiceAiAssistant.editDescription') }}</b-button>
                <b-button v-if="proposalId && after" size="sm" variant="success" :disabled="busy" @click="confirm">
                  <b-spinner v-if="busy" small class="mr-1" />{{ applyLocally ? $t('invoiceAiAssistant.applyForm') : $t('invoiceAiAssistant.confirmDraft') }}
                </b-button>
                <b-button v-else-if="canResolve" size="sm" variant="primary" :disabled="busy" @click="preview">
                  <b-spinner v-if="busy" small class="mr-1" />{{ $t('invoiceAiAssistant.continueChoice') }}
                </b-button>
              </div>
            </div>
          </div>
        </template>
      </b-modal>
    </div>
  </section>
</template>

<script>
import axios from '@/plugins/axios'

export default {
  name: 'AiInvoiceAssistant',
  props: {
    invoiceId: { type: Number, default: null },
    formId: { type: Number, default: null },
    category: { type: Number, required: true },
    snapshot: { type: Object, required: true },
    applyLocally: { type: Boolean, default: false },
    embedded: { type: Boolean, default: false }
  },
  data () {
    return {
      busy: false,
      previewVisible: false,
      command: '',
      error: '',
      status: '',
      message: '',
      choices: [],
      selections: {},
      proposalId: null,
      after: null,
      before: null
    }
  },
  computed: {
    controlState () { return { busy: this.busy, locked: !!this.proposalId } },
    commandInputId () { return `ai-invoice-command-${this._uid}` },
    customerFields () {
      const customer = this.after?.customer || {}
      return [
        { key: 'code', label: this.$t('invoiceAiAssistant.fields.customerCode') },
        { key: 'taxcode', label: this.$t('invoiceAiAssistant.fields.taxCode') },
        { key: 'buyer', label: this.$t('invoiceAiAssistant.fields.buyer') },
        { key: 'address', label: this.$t('invoiceAiAssistant.fields.address') },
        { key: 'email', label: this.$t('invoiceAiAssistant.fields.email') },
        { key: 'phone', label: this.$t('invoiceAiAssistant.fields.phone') },
        { key: 'bank_name', label: this.$t('invoiceAiAssistant.fields.bank') },
        { key: 'bank_no', label: this.$t('invoiceAiAssistant.fields.bankAccount') }
      ].filter(field => customer[field.key]).map(field => ({ ...field, value: customer[field.key] }))
    },
    previewFields () {
      const fields = [
        { key: 'num', label: this.$t('invoiceAiAssistant.fields.index'), class: 'preview-index' },
        { key: 'code', label: this.$t('invoiceAiAssistant.fields.code'), class: 'preview-code' },
        { key: 'name', label: this.$t('invoiceAiAssistant.fields.name'), class: 'preview-name' },
        { key: 'unit', label: this.$t('invoiceAiAssistant.fields.unit'), class: 'preview-unit' },
        { key: 'quantity', label: this.$t('invoiceAiAssistant.fields.quantity'), class: 'preview-number' },
        { key: 'price', label: this.$t('invoiceAiAssistant.fields.price'), class: 'preview-number' }
      ]
      if (this.category === 1) {
        fields.push({ key: 'vatRate', label: this.$t('invoiceAiAssistant.fields.taxRate'), class: 'preview-number' })
        fields.push({ key: 'vatAmount', label: this.$t('invoiceAiAssistant.fields.taxAmount'), class: 'preview-number' })
      }
      fields.push({ key: 'amount', label: this.$t('invoiceAiAssistant.fields.amount'), class: 'preview-number' })
      return fields
    },
    newRowStart () {
      const before = this.before?.detail
      const after = this.after?.detail
      if (!Array.isArray(before) || !Array.isArray(after) || after.length < before.length) return null
      if (!before.every((row, index) => this.rowKey(row) === this.rowKey(after[index]))) return null
      return before.length
    },
    duplicateRows () {
      if (this.newRowStart === null) return 0
      const existing = new Set((this.before.detail || []).map(this.rowKey))
      return this.after.detail.slice(this.newRowStart).filter(row => existing.has(this.rowKey(row))).length
    },
    canResolve () {
      return this.choices.length > 0 && this.choices.every(choice =>
        !choice.candidates?.length || this.selections[choice.actionId]
      ) && this.choices.every(choice => choice.candidates?.length)
    }
  },
  watch: {
    controlState: {
      immediate: true,
      handler (state) { this.$emit('control-state', state) }
    },
    command () {
      this.$nextTick(this.resizeCommandInput)
    }
  },
  mounted () {
    this.resizeCommandInput()
    if (typeof ResizeObserver !== 'undefined') {
      this._commandResizeObserver = new ResizeObserver(entries => {
        const width = entries[0].contentRect.width
        if (width !== this._commandInputWidth) {
          this._commandInputWidth = width
          this.resizeCommandInput()
        }
      })
      if (this.$refs.commandInput) this._commandResizeObserver.observe(this.$refs.commandInput)
    } else {
      window.addEventListener('resize', this.resizeCommandInput)
    }
  },
  beforeDestroy () {
    this._commandResizeObserver?.disconnect()
    window.removeEventListener('resize', this.resizeCommandInput)
  },
  methods: {
    resizeCommandInput () {
      const input = this.$refs.commandInput
      if (!input || !input.getClientRects().length) return
      input.style.height = 'auto'
      input.style.height = `${Math.min(input.scrollHeight, 200)}px`
    },
    async preview () {
      if (!this.command || this.busy || this.proposalId) return
      this.busy = true
      this.error = ''
      try {
        const { data } = await axios.post('/ai/invoice-assistant/preview', {
          command: this.command,
          invoiceId: this.invoiceId,
          formId: this.formId,
          category: this.category,
          current: this.snapshot,
          selections: this.selections
        }, { meta: { suppressGlobalErrorToast: true } })
        this.status = data.status
        this.message = data.message
        this.choices = data.choices || []
        this.proposalId = data.proposalId || null
        this.before = data.before || null
        this.after = data.after || null
        const nextSelections = { ...this.selections }
        this.choices.forEach(choice => {
          if (choice.candidates?.length === 1) nextSelections[choice.actionId] = choice.candidates[0].id
        })
        this.selections = nextSelections
        this.previewVisible = !!this.proposalId || this.choices.length > 0
      } catch (e) {
        this.error = e?.response?.data?.message || this.$t('invoiceAiAssistant.errorAnalyze')
        this.focusPreviewError()
      } finally {
        this.busy = false
      }
    },
    async confirm () {
      if (!this.proposalId || this.busy) return
      if (this.applyLocally) {
        this.busy = true
        try {
          const result = this.after
          await this.cancelProposal()
          this.$emit('applied', result)
          this.$toastr?.success(this.$t('invoiceAiAssistant.successAppliedForm'), this.$t('common.success'))
        } finally {
          this.busy = false
        }
        return
      }
      this.busy = true
      this.error = ''
      try {
        const { data } = await axios.post(`/ai/invoice-assistant/proposals/${this.proposalId}/confirm`, {}, {
          meta: { suppressGlobalErrorToast: true }
        })
        this.previewVisible = false
        this.$emit('applied', data)
        this.$toastr?.success(this.$t('invoiceAiAssistant.successSavedDraft'), this.$t('common.success'))
      } catch (e) {
        this.error = e?.response?.data?.message || this.$t('invoiceAiAssistant.errorApply')
        this.focusPreviewError()
      } finally {
        this.busy = false
      }
    },
    async cancel () {
      if (this.busy) return
      this.busy = true
      try {
        await this.cancelProposal()
      } finally {
        this.busy = false
      }
    },
    focusPreviewError () {
      window.requestAnimationFrame(() => {
        if (this.previewVisible) this.$refs.previewError?.$el?.focus()
      })
    },
    async cancelProposal () {
      if (this.proposalId) {
        try {
          await axios.post(`/ai/invoice-assistant/proposals/${this.proposalId}/cancel`, {}, {
            meta: { suppressGlobalErrorToast: true }
          })
        } catch (_) {}
      }
      this.resetPreview()
    },
    resetPreview () {
      this.previewVisible = false
      this.status = ''
      this.message = ''
      this.choices = []
      this.selections = {}
      this.proposalId = null
      this.before = null
      this.after = null
      this.error = ''
    },
    choiceLabel (choice) {
      const type = choice.entityType === 'CUSTOMER' ? this.$t('invoiceAiAssistant.chooseCustomer') : (choice.entityType === 'PRODUCT' ? this.$t('invoiceAiAssistant.chooseProduct') : this.$t('invoiceAiAssistant.chooseLine'))
      return this.$t('invoiceAiAssistant.choosePrefix', { type, query: choice.query })
    },
    candidateOptions (choice) {
      return [{ value: null, text: this.$t('invoiceAiAssistant.choosePlaceholder') }].concat((choice.candidates || []).map(item => ({
        value: item.id,
        text: [item.code, item.name, item.detail].filter(Boolean).join(' · ')
      })))
    },
    customerLabel (customer) {
      if (!customer) return this.$t('invoiceAiAssistant.notSelected')
      return customer.name || customer.buyer || customer.code || this.$t('invoiceAiAssistant.notSelected')
    },
    paymentLabel (value) {
      return Number(value) === 1 ? this.$t('invoiceAiAssistant.cash') : (Number(value) === 2 ? this.$t('invoiceAiAssistant.transfer') : this.$t('invoiceAiAssistant.cashTransfer'))
    },
    formatMoney (value) {
      return new Intl.NumberFormat('vi-VN').format(Number(value || 0))
    },
    formatQuantity (value) {
      return new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 20 }).format(Number(value || 0))
    },
    vatRateLabel (value) {
      return Number(value) < 0 ? 'KCT' : `${value}%`
    },
    dateLabel (value) {
      const date = String(value || '')
      return /^\d{4}-\d{2}-\d{2}$/.test(date) ? date.split('-').reverse().join('/') : (date || '—')
    },
    rowKey (row) {
      return [row?.code, row?.name, row?.unit, row?.quantity, row?.price, row?.vatRate]
        .map(value => String(value ?? '').trim().toLowerCase()).join('|')
    },
    isAddedRow (index) {
      return this.newRowStart !== null && index >= this.newRowStart
    },
    previewRowClass (item, type) {
      const index = type === 'row' ? this.after.detail.indexOf(item) : -1
      return this.newRowStart > 0 && index >= 0 && this.isAddedRow(index) ? 'preview-added-row' : ''
    }
  }
}
</script>

<style scoped>
.ai-invoice-assistant { min-width: 0; min-height: 154px; padding: 12px; border: 1px solid #e6ebf2; border-radius: 8px; background: #fff; box-shadow: 0 1px 4px rgba(17, 24, 39, .04); }
.ai-invoice-assistant.is-embedded { min-height: 0; padding: 0; border: 0; background: transparent; box-shadow: none; }
.assistant-heading { display: flex; align-items: center; gap: 7px; min-height: 20px; margin-bottom: 10px; }
.assistant-heading svg { flex: 0 0 17px; width: 17px; height: 17px; color: #3b73df; }
.assistant-heading h3 { margin: 0; color: #334155; font-size: 13px; font-weight: 600; line-height: 1.4; }
.command-composer { min-width: 0; border: 1px solid #d8dee8; border-radius: 6px; background: #fbfcfe; transition: border-color .15s ease, box-shadow .15s ease; }
.command-composer:focus-within { border-color: #78a5ed; box-shadow: 0 0 0 3px rgba(67, 120, 218, .1); }
.command-composer.is-disabled { background: #f8fafc; }
.command-input { display: block; width: 100%; min-width: 0; height: 52px; min-height: 52px; max-height: 200px; margin: 0; padding: 8px 10px; border: 0; border-radius: 6px; outline: none; background: transparent; color: #26364e; font: inherit; font-size: 13px; line-height: 1.4; resize: none; overflow-y: auto; }
.command-input::placeholder { color: #8995a6; }
.analyze-button { display: inline-flex; flex: 0 0 auto; align-items: center; justify-content: center; gap: 7px; min-width: 102px; min-height: 32px; padding: 6px 10px; border: 1px solid #007bff; border-radius: 6px; background: #007bff; color: #fff; font: inherit; font-size: 13px; font-weight: 600; line-height: 1.25; cursor: pointer; transition: background .15s ease; }
.analyze-button:hover:not(:disabled) { border-color: #0062cc; background: #0069d9; }
.analyze-button:disabled { opacity: .65; cursor: default; }
.analyze-button:focus-visible { outline: 2px solid #7aa7f7; outline-offset: 2px; }
.analyze-button i { font-size: 11px; }
.command-footer { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-top: 10px; }
.command-hint { display: inline-flex; align-items: center; gap: 5px; color: #7a889b; font-size: 12px; }
.command-hint i { color: #6b9687; }
.assistant-error, .assistant-section { min-width: 0; }
.assistant-section { margin-top: 16px; }
.proposal-summary { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 12px; padding: 12px 14px; border: 1px solid #dbe3ed; border-radius: 6px; background: #f8fafc; }
.proposal-summary > div { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
.proposal-summary strong { color: #27364b; font-size: 13px; }
.proposal-summary span { color: #64748b; font-size: 12px; }
.proposal-summary .btn { flex: 0 0 auto; }
.choice-box { background: #fff; border: 1px solid #dbe3ed; border-radius: 6px; padding: 14px; }
.preview-box { min-width: 0; background: #fff; }
.preview-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; border-top: 1px solid #e4eaf1; }
.preview-heading h5, .preview-customer h5 { margin: 0; color: #334155; font-size: 13px; font-weight: 600; line-height: 1.5; }
.preview-count { flex: 0 0 auto; color: #64748b; font-size: 12px; }
.preview-information { padding: 12px 14px; border: 1px solid #e4eaf1; border-radius: 6px; background: #f8fafc; }
.preview-invoice { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px 20px; margin: 0; }
.preview-invoice > div { min-width: 0; }
.preview-invoice dt { margin-bottom: 4px; color: #64748b; font-size: 12px; font-weight: 400; }
.preview-invoice dd { margin: 0; color: #27364b; font-size: 13px; font-weight: 600; overflow-wrap: anywhere; }
.preview-customer { padding: 16px 0; }
.preview-customer h5 { margin-bottom: 8px; }
.preview-customer-name { display: block; margin-bottom: 10px; overflow-wrap: anywhere; color: #213047; font-size: 14px; font-weight: 600; line-height: 1.5; }
.preview-facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px 24px; margin: 0; font-size: 13px; line-height: 1.5; }
.preview-facts > div { display: grid; grid-template-columns: 104px minmax(0, 1fr); gap: 8px; min-width: 0; }
.preview-facts .is-wide { grid-column: 1 / -1; }
.preview-facts dt { color: #64748b; font-weight: 400; }
.preview-facts dd { min-width: 0; margin: 0; color: #27364b; overflow-wrap: anywhere; }
.preview-warning { display: flex; align-items: center; gap: 8px; margin: 0 0 12px; padding: 9px 11px; border: 1px solid #f6d9a3; border-radius: 6px; background: #fff8e9; color: #805511; font-size: 12px; }
.preview-box ::v-deep .table-responsive { max-width: 100%; margin: 0; }
.preview-box ::v-deep table { min-width: 840px; margin-bottom: 0; border-top: 1px solid #e4eaf1; }
.preview-box ::v-deep .table th { padding: 11px 12px; border-top: 0; border-bottom: 1px solid #dce4ed; background: #f8fafc; color: #536378; font-size: 12px; font-weight: 600; white-space: nowrap; }
.preview-box ::v-deep .table td { padding: 12px; border-top: 1px solid #edf1f5; color: #27364b; font-size: 13px; vertical-align: middle; }
.preview-box ::v-deep .table .preview-index { width: 48px; color: #64748b; text-align: center; }
.preview-box ::v-deep .table .preview-code { width: 100px; overflow-wrap: anywhere; }
.preview-box ::v-deep .table .preview-name { min-width: 180px; }
.preview-box ::v-deep .table .preview-unit { width: 65px; text-align: center; }
.preview-box ::v-deep .table .preview-number { text-align: right; white-space: nowrap; }
.preview-box ::v-deep .table .preview-added-row { background: #f4f9ff; }
.preview-product-name { font-weight: 600; }
.preview-amount-words { display: flex; align-items: baseline; gap: 14px; min-width: 0; padding: 12px 0 0; }
.preview-amount-words > span { color: #64748b; font-size: 12px; }
.preview-amount-words > span { flex: 0 0 auto; }
.preview-amount-words p { margin: 0; color: #27364b; font-size: 13px; line-height: 1.6; overflow-wrap: anywhere; }
.preview-footer { width: 100%; min-width: 0; }
.preview-totals { display: flex; align-items: baseline; justify-content: flex-end; flex-wrap: wrap; gap: 10px 24px; min-width: 0; margin: 0; padding: 12px 18px; background: #f8fafc; }
.preview-totals > div { display: flex; align-items: baseline; flex-wrap: wrap; gap: 8px; min-width: 0; font-size: 13px; line-height: 1.5; }
.preview-totals dt { color: #64748b; font-weight: 400; }
.preview-totals dd { margin: 0; color: #27364b; font-weight: 600; text-align: right; overflow-wrap: anywhere; }
.preview-grand-total dt { color: #27364b; font-weight: 600; }
.preview-grand-total dd { color: #1569bc; font-size: 20px; }
.preview-grand-total dd span { font-size: 12px; }
.preview-actions { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; padding: 12px 18px; border-top: 1px solid #e4eaf1; }
.preview-action-buttons { display: flex; align-items: center; flex-wrap: wrap; justify-content: flex-end; gap: 8px; margin-left: auto; }
.preview-save-note { color: #64748b; font-size: 12px; }
@media (max-width: 575px) {
  .command-hint { font-size: 11px; }
  .preview-invoice { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .preview-facts { grid-template-columns: minmax(0, 1fr); gap: 6px; }
  .preview-facts > div { grid-template-columns: 92px minmax(0, 1fr); }
  .preview-totals { gap: 8px 14px; padding: 12px; }
  .preview-totals > div { flex: 1 1 auto; justify-content: space-between; font-size: 12px; }
  .preview-totals .preview-grand-total { flex-basis: 100%; }
  .preview-amount-words { flex-direction: column; gap: 4px; }
  .preview-grand-total dd { font-size: 18px; }
  .preview-actions { padding: 12px; }
  .preview-action-buttons { width: 100%; }
  .preview-action-buttons .btn { flex: 1 1 auto; }
  .preview-save-note { flex-basis: 100%; }
}
</style>

<style>
.invoice-assistant-dialog.modal-dialog { width: calc(100% - 32px); max-width: 1120px; height: calc(100% - 32px); min-height: calc(100% - 32px); margin: 16px auto; }
.invoice-assistant-modal.modal-content { max-height: calc(100vh - 32px); max-height: calc(100dvh - 32px); overflow: hidden; border-radius: 8px; }
.invoice-assistant-modal .invoice-assistant-body { min-height: 0; padding: 16px; overflow-y: auto; overscroll-behavior: contain; }
.invoice-assistant-modal .invoice-assistant-footer { display: block; flex-shrink: 0; padding: 0; }
.invoice-assistant-modal .invoice-assistant-footer > .preview-footer { margin: 0; }
@media (max-width: 575px) {
  .invoice-assistant-dialog.modal-dialog { width: calc(100% - 16px); height: calc(100% - 16px); min-height: calc(100% - 16px); margin: 8px auto; }
  .invoice-assistant-modal.modal-content { max-height: calc(100vh - 16px); max-height: calc(100dvh - 16px); }
  .invoice-assistant-modal .invoice-assistant-body { padding: 10px; }
}
</style>
