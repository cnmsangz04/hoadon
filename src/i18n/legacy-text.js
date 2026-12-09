import en from './locales/en'
import vi from './locales/vi'
import legacyExtra from './legacy-extra'
import legacySettingsExtra from './legacy-settings-extra'
import legacyUiExtra from './legacy-ui-extra'

function collectStrings(value, other, result) {
  if (Array.isArray(value)) {
    value.forEach((item, index) => collectStrings(item, other && other[index], result))
    return
  }
  if (typeof value === 'string') {
    if (typeof other === 'string' && value !== other && value.trim() && !result.has(value)) {
      result.set(value, other)
    }
    return
  }
  if (!value || typeof value !== 'object') return
  Object.keys(value).forEach(key => collectStrings(value[key], other && other[key], result))
}

const legacyTextMap = new Map()
collectStrings(vi, en, legacyTextMap)
Object.keys(legacyExtra).forEach(key => legacyTextMap.set(key, legacyExtra[key]))
Object.keys(legacySettingsExtra).forEach(key => legacyTextMap.set(key, legacySettingsExtra[key]))
Object.keys(legacyUiExtra).forEach(key => legacyTextMap.set(key, legacyUiExtra[key]))
const legacyNormalizedTextMap = new Map()
legacyTextMap.forEach((value, key) => legacyNormalizedTextMap.set(key.replace(/\s+/g, ' ').trim(), value))

function translateText(value, locale) {
  if (locale !== 'en' || typeof value !== 'string') return value
  const direct = legacyTextMap.get(value)
  if (direct) return direct

  const match = value.match(/^(\s*)([\s\S]*?)(\s*)$/)
  if (!match) return value
  const translated = legacyTextMap.get(match[2]) || legacyNormalizedTextMap.get(match[2].replace(/\s+/g, ' ').trim())
  if (translated) return `${match[1]}${translated}${match[3]}`

  const dynamicRules = [
    [/^Xóa dòng (.+)$/, 'Delete row $1'],
    [/^Kéo (.+)$/, 'Drag $1'],
    [/^Thu gọn (.+)$/, 'Collapse $1'],
    [/^Mở nhóm (.+)$/, 'Expand group $1'],
    [/^Chọn danh sách phiếu xuất kho sai sót$/, 'Select the stock issue error list'],
    [/^Chọn danh sách hóa đơn sai sót$/, 'Select the invoice error list'],
  ]
  for (const [pattern, replacement] of dynamicRules) {
    if (pattern.test(match[2])) return `${match[1]}${match[2].replace(pattern, replacement)}${match[3]}`
  }
  return value
}

const structuredTextKeys = new Set(['label', 'text', 'title', 'description', 'placeholder'])

function translateStructuredValue(value, locale) {
  if (Array.isArray(value)) return value.map(item => translateStructuredValue(item, locale))
  if (!value || typeof value !== 'object') return value

  const translated = {}
  Object.keys(value).forEach(key => {
    const item = value[key]
    translated[key] = structuredTextKeys.has(key) && typeof item === 'string'
      ? translateText(item, locale)
      : item
  })
  return translated
}

export function translateLegacyText(value, locale) {
  return translateText(value, locale)
}

export function translateLegacyVNode(vnode, locale) {
  if (!vnode) return vnode
  const translate = value => translateText(value, locale)
  if (vnode.text) vnode.text = translate(vnode.text)

  const data = vnode.data || {}
  const textAttributes = ['label', 'placeholder', 'drop-placeholder', 'title', 'aria-label', 'aria-description', 'alt', 'empty-text', 'ok-title', 'cancel-title']
  ;[data.attrs, data.domProps, data.props, data.propsData, vnode.componentOptions && vnode.componentOptions.propsData].forEach(collection => {
    if (!collection) return
    textAttributes.forEach(key => {
      if (typeof collection[key] === 'string') collection[key] = translate(collection[key])
    })

    ;['fields', 'options'].forEach(key => {
      if (Array.isArray(collection[key])) {
        collection[key] = translateStructuredValue(collection[key], locale)
      }
    })
  })
  if (data.domProps && typeof data.domProps.innerHTML === 'string') {
    data.domProps.innerHTML = translate(data.domProps.innerHTML)
  }

  if (Array.isArray(vnode.children)) vnode.children.forEach(child => translateLegacyVNode(child, locale))
  if (vnode.componentOptions && Array.isArray(vnode.componentOptions.children)) {
    vnode.componentOptions.children.forEach(child => translateLegacyVNode(child, locale))
  }
  return vnode
}

