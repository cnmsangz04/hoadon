<template>
  <div class="container-fluid py-3 ai-settings-page">
    <div class="page-list-header d-flex align-items-center justify-content-between mb-3">
      <h4 class="mb-0 font-weight-bold">{{ $t('aiSettings.title') }}</h4>
      <b-button size="sm" variant="outline-primary" :disabled="loading || saving" @click="load">
        <b-spinner v-if="loading" small class="mr-1" />
        <i v-else class="fas fa-sync-alt mr-1" /> {{ $t('common.refresh') }}
      </b-button>
    </div>

    <b-alert v-if="error" show variant="danger">{{ error }}</b-alert>
    <b-card v-else class="shadow-sm" :class="{ 'opacity-75': loading }">
      <b-card no-body class="mb-3">
        <b-card-header class="bg-light font-weight-bold">
          <i class="fas fa-robot mr-1"></i>
          {{ $t('aiSettings.serviceStatus') }}
        </b-card-header>
        <b-card-body>
          <b-row>
            <b-col cols="12" md="6">
              <b-form-group :label="$t('aiSettings.status')" label-class="font-weight-bold" class="mb-md-0">
                <b-form-checkbox v-model="form.global" switch size="lg" :disabled="loading || saving">
                  {{ form.global ? $t('aiSettings.enabled') : $t('aiSettings.disabled') }}
                </b-form-checkbox>
              </b-form-group>
            </b-col>
            <b-col cols="12" md="6">
              <b-form-group :label="$t('aiSettings.provider')" label-class="font-weight-bold" class="mb-md-0">
                <div class="form-control-plaintext">{{ provider || '—' }}</div>
              </b-form-group>
            </b-col>
          </b-row>
          <b-form-group :label="$t('aiSettings.apiKey')" label-class="font-weight-bold" class="mb-0">
            <b-input-group>
              <b-form-input
                v-model.trim="form.apiKey"
                :type="showApiKey ? 'text' : 'password'"
                autocomplete="new-password"
                :placeholder="apiKeyPlaceholder"
              />
              <b-input-group-append>
                <b-button variant="outline-secondary" @click="showApiKey = !showApiKey" tabindex="-1">
                  <i :class="showApiKey ? 'fas fa-eye-slash' : 'fas fa-eye'"></i>
                </b-button>
              </b-input-group-append>
            </b-input-group>
          </b-form-group>
        </b-card-body>
      </b-card>

      <div class="text-right">
        <b-button variant="primary" :disabled="loading || saving" @click="save">
          <b-spinner v-if="saving" small class="mr-1" />
          <i v-else class="fas fa-save mr-1" /> {{ $t('aiSettings.save') }}
        </b-button>
      </div>
    </b-card>
  </div>
</template>

<script>
import { toastSuccess } from '@/utils/toast'

export default {
  name: 'AdminAiSettings',
  data () {
    return {
      loading: false,
      saving: false,
      error: '',
      provider: '',
      configured: false,
      showApiKey: false,
      form: { global: false, provider: 'gemini', apiKey: '' },
    }
  },
  computed: {
    apiKeyPlaceholder () {
      return this.configured ? this.$t('aiSettings.apiKeySavedPlaceholder') : this.$t('aiSettings.apiKeyPlaceholder')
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
        this.form.provider = data.provider || 'gemini'
        this.form.apiKey = ''
      } catch (error) {
        this.error = error.response?.data?.message || this.$t('aiSettings.loadError')
      } finally {
        this.loading = false
      }
    },
    async save () {
      this.saving = true
      try {
        await axios.put('/administrator/ai/settings', {
          global: this.form.global,
          provider: this.form.provider,
          apiKey: this.form.apiKey || null
        })
        toastSuccess(this.$t('aiSettings.saved'))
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
.ai-settings-page .opacity-75 { opacity: .75; }
</style>
