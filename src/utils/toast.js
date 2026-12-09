import toastr from 'toastr'
import i18n, { translateLegacyText } from '@/i18n'

toastr.options = {
  ...(toastr.options || {}),
  preventDuplicates: true
}

// Set toàn cục để theo dõi các khóa lỗi đang hiển thị
const shown = new Set()

function localize(value) {
  return translateLegacyText(value, i18n.locale)
}

export function toastError(message, key) {
  const k = key || String(message || '')
  if (shown.has(k)) return
  shown.add(k)
  toastr.error(localize(message), localize('Lỗi'))
  setTimeout(() => shown.delete(k), 3500)
}

export function toastWarning(message, key) {
  const k = key || String(message || '')
  if (shown.has(k)) return
  shown.add(k)
  toastr.warning(localize(message), localize('Cảnh báo'))
  setTimeout(() => shown.delete(k), 3500)
}

export function toastSuccess(message) {
  toastr.success(localize(message), localize('Thành công'))
}

export function clearToastKeys() {
  shown.clear()
}
