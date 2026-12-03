/**
 * 同步载荷的解析 / 校验 / 序列化。
 *
 * 权威结构来自客户端 `sync/SyncPayload.kt`（当前 schema = 2）：
 *
 * {
 *   "schema": 2,
 *   "exportedAt": 1764...,
 *   "device": "Pixel 8",
 *   "folders":      [{ "id", "name", "position", "createdAt" }],
 *   "bookmarks":    [{ "url", "title", "folderId", "position", "createdAt" }],
 *   "siteSettings": { "<host>": { "host", "js", "img", "ua" } },
 *   "adblock":      ["<host>", ...],
 *   "prefs":        { "<key>": "<value>" }
 * }
 *
 * 容错原则：能解析就合并，解析不了就**原样透传**（宁可不同步也不要毁数据）。
 */

/** 我们认识的最高 schema。比它高的载荷只透传、不合并。 */
export const KNOWN_SCHEMA = 2

const MAX_TEXT = 4096

function asString(value, fallback = '') {
  if (typeof value === 'string') return value
  if (value === null || value === undefined) return fallback
  if (typeof value === 'number' || typeof value === 'boolean') return String(value)
  return fallback
}

function asNumber(value, fallback = 0) {
  if (typeof value === 'number' && Number.isFinite(value)) return value
  if (typeof value === 'string') {
    const n = Number(value)
    if (Number.isFinite(n)) return n
  }
  return fallback
}

function asInt(value, fallback = 0) {
  return Math.trunc(asNumber(value, fallback))
}

function asBool(value, fallback) {
  if (typeof value === 'boolean') return value
  if (typeof value === 'string') {
    if (value === 'true') return true
    if (value === 'false') return false
  }
  if (typeof value === 'number') return value !== 0
  return fallback
}

function clip(text) {
  return text.length > MAX_TEXT ? text.slice(0, MAX_TEXT) : text
}

function isPlainObject(value) {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

/**
 * 解析载荷文本。
 *
 * @returns {{ ok: true, payload: object } | { ok: false, reason: string }}
 */
export function parsePayload(text) {
  let root
  try {
    root = JSON.parse(text)
  } catch {
    return { ok: false, reason: 'json-invalid' }
  }
  if (!isPlainObject(root)) return { ok: false, reason: 'not-object' }

  const schema = asInt(root.schema, 0)
  if (schema <= 0) return { ok: false, reason: 'schema-missing' }
  // 更高版本：我们不懂新字段，透传给客户端自己处理
  if (schema > KNOWN_SCHEMA) return { ok: false, reason: 'schema-too-new' }

  const folders = []
  const folderIds = new Set()
  for (const raw of Array.isArray(root.folders) ? root.folders : []) {
    if (!isPlainObject(raw)) continue
    const id = asString(raw.id).trim()
    if (!id || folderIds.has(id)) continue
    folderIds.add(id)
    folders.push({
      id,
      name: clip(asString(raw.name)),
      position: asInt(raw.position, 0),
      createdAt: asInt(raw.createdAt, 0),
    })
  }

  const bookmarks = []
  const urls = new Set()
  for (const raw of Array.isArray(root.bookmarks) ? root.bookmarks : []) {
    if (!isPlainObject(raw)) continue
    const url = asString(raw.url).trim()
    if (!url || urls.has(url)) continue
    urls.add(url)
    const folderId = asString(raw.folderId).trim()
    bookmarks.push({
      url,
      title: clip(asString(raw.title) || url),
      // 引用了不存在的文件夹就置空，免得客户端导入时报错
      folderId: folderId && folderIds.has(folderId) ? folderId : null,
      position: asInt(raw.position, 0),
      createdAt: asInt(raw.createdAt, 0),
    })
  }

  const siteSettings = {}
  if (isPlainObject(root.siteSettings)) {
    for (const [host, raw] of Object.entries(root.siteSettings)) {
      const key = asString(host).trim().toLowerCase()
      if (!key || !isPlainObject(raw)) continue
      siteSettings[key] = {
        host: key,
        js: asBool(raw.js, true),
        img: asBool(raw.img, true),
        ua: asBool(raw.ua, false),
      }
    }
  }

  const adblock = []
  const seenAd = new Set()
  for (const raw of Array.isArray(root.adblock) ? root.adblock : []) {
    const host = asString(raw).trim().toLowerCase()
    if (!host || seenAd.has(host)) continue
    seenAd.add(host)
    adblock.push(host)
  }

  const prefs = {}
  if (isPlainObject(root.prefs)) {
    for (const [key, raw] of Object.entries(root.prefs)) {
      const k = asString(key)
      if (!k) continue
      prefs[k] = clip(asString(raw))
    }
  }

  return {
    ok: true,
    payload: {
      schema,
      exportedAt: asInt(root.exportedAt, 0),
      device: clip(asString(root.device)),
      folders,
      bookmarks,
      siteSettings,
      adblock,
      prefs,
    },
  }
}

/** 序列化回客户端能读的 JSON（schema 保持原样，不低于 1）。 */
export function serializePayload(payload) {
  const schema = payload.schema >= 1 ? payload.schema : KNOWN_SCHEMA
  return JSON.stringify({
    schema,
    exportedAt: payload.exportedAt ?? 0,
    device: payload.device ?? '',
    folders: (payload.folders ?? []).map((f) => ({
      id: f.id,
      name: f.name,
      position: f.position,
      createdAt: f.createdAt,
    })),
    bookmarks: (payload.bookmarks ?? []).map((b) => ({
      url: b.url,
      title: b.title,
      folderId: b.folderId,
      position: b.position,
      createdAt: b.createdAt,
    })),
    siteSettings: payload.siteSettings ?? {},
    adblock: payload.adblock ?? [],
    prefs: payload.prefs ?? {},
  })
}

/** 空载荷（首次同步时的基线）。 */
export function emptyPayload(schema = KNOWN_SCHEMA) {
  return {
    schema,
    exportedAt: 0,
    device: '',
    folders: [],
    bookmarks: [],
    siteSettings: {},
    adblock: [],
    prefs: {},
  }
}
