/**
 * 合并逻辑单测（纯函数，不起服务器）。
 *
 * 覆盖 SyncPayload.kt 里定义的全部六块数据 + 两个边界：
 * 首次同步（base 为 null）、解析失败的透传判定。
 */
import assert from 'node:assert/strict'
import test from 'node:test'

import { mergePayloads } from '../src/merge.mjs'
import { emptyPayload, parsePayload, serializePayload } from '../src/payload.mjs'

function payload(overrides = {}) {
  return {
    ...emptyPayload(2),
    ...overrides,
  }
}

test('首次同步（base 为 null）原样归一化返回', () => {
  const incoming = payload({
    exportedAt: 1000,
    device: 'A',
    bookmarks: [{ url: 'https://a.com', title: 'A', folderId: null, position: 0, createdAt: 1 }],
  })
  const merged = mergePayloads(null, incoming)
  assert.equal(merged.bookmarks.length, 1)
  assert.equal(merged.bookmarks[0].url, 'https://a.com')
  assert.equal(merged.exportedAt, 1000)
})

test('书签按 url 取并集，不同 url 都保留', () => {
  const base = payload({
    exportedAt: 100,
    bookmarks: [{ url: 'https://a.com', title: 'A', folderId: null, position: 0, createdAt: 1 }],
  })
  const incoming = payload({
    exportedAt: 200,
    bookmarks: [{ url: 'https://b.com', title: 'B', folderId: null, position: 1, createdAt: 2 }],
  })
  const merged = mergePayloads(base, incoming)
  const urls = merged.bookmarks.map((b) => b.url)
  assert.deepEqual(urls.sort(), ['https://a.com', 'https://b.com'])
})

test('同 url 冲突时，exportedAt 较新的一方胜出', () => {
  const base = payload({
    exportedAt: 500,
    bookmarks: [{ url: 'https://a.com', title: '旧标题', folderId: null, position: 0, createdAt: 1 }],
  })
  const incoming = payload({
    exportedAt: 100,
    bookmarks: [{ url: 'https://a.com', title: '新标题', folderId: null, position: 0, createdAt: 1 }],
  })
  // incoming 更旧 → 保留 base 的标题
  let merged = mergePayloads(base, incoming)
  assert.equal(merged.bookmarks[0].title, '旧标题')

  // 反过来：incoming 更新 → 用 incoming 的标题
  merged = mergePayloads(
    { ...base, exportedAt: 100 },
    { ...incoming, exportedAt: 500 },
  )
  assert.equal(merged.bookmarks[0].title, '新标题')
})

test('文件夹按 id 并集，同 id 以 incoming 为准', () => {
  const base = payload({
    exportedAt: 100,
    folders: [
      { id: 'f1', name: '旧名', position: 0, createdAt: 1 },
      { id: 'f2', name: '保留', position: 1, createdAt: 2 },
    ],
  })
  const incoming = payload({
    exportedAt: 200,
    folders: [{ id: 'f1', name: '新名', position: 0, createdAt: 1 }],
  })
  const merged = mergePayloads(base, incoming)
  const byId = Object.fromEntries(merged.folders.map((f) => [f.id, f]))
  assert.equal(byId.f1.name, '新名')
  assert.equal(byId.f2.name, '保留')
})

test('书签引用了不存在的文件夹时，folderId 置空', () => {
  const incoming = payload({
    bookmarks: [
      { url: 'https://a.com', title: 'A', folderId: 'missing', position: 0, createdAt: 1 },
    ],
  })
  const merged = mergePayloads(null, incoming)
  assert.equal(merged.bookmarks[0].folderId, null)
})

test('站点设置按 host 合并，双方独有的 host 都保留', () => {
  const base = payload({
    exportedAt: 100,
    siteSettings: { 'a.com': { host: 'a.com', js: false, img: true, ua: false } },
  })
  const incoming = payload({
    exportedAt: 200,
    siteSettings: { 'b.com': { host: 'b.com', js: true, img: false, ua: true } },
  })
  const merged = mergePayloads(base, incoming)
  assert.deepEqual(Object.keys(merged.siteSettings).sort(), ['a.com', 'b.com'])
  assert.equal(merged.siteSettings['a.com'].js, false)
  assert.equal(merged.siteSettings['b.com'].img, false)
})

test('广告白名单取并集并去重', () => {
  const base = payload({ exportedAt: 100, adblock: ['a.com', 'b.com'] })
  const incoming = payload({ exportedAt: 200, adblock: ['b.com', 'c.com'] })
  const merged = mergePayloads(base, incoming)
  assert.deepEqual(merged.adblock, ['a.com', 'b.com', 'c.com'])
})

test('prefs 以较新一方为准，但保留对方独有的 key', () => {
  const base = payload({ exportedAt: 500, prefs: { theme: 'dark', onlyBase: '1' } })
  const incoming = payload({ exportedAt: 100, prefs: { theme: 'light', onlyIncoming: '1' } })
  const merged = mergePayloads(base, incoming)
  assert.equal(merged.prefs.theme, 'dark') // base 更新
  assert.equal(merged.prefs.onlyBase, '1')
  assert.equal(merged.prefs.onlyIncoming, '1') // 对方的独有 key 补进来
})

test('exportedAt 取较大值', () => {
  const merged = mergePayloads(payload({ exportedAt: 100 }), payload({ exportedAt: 900 }))
  assert.equal(merged.exportedAt, 900)
})

test('输出稳定排序（position → createdAt → 主键）', () => {
  const incoming = payload({
    bookmarks: [
      { url: 'https://c.com', title: 'C', folderId: null, position: 2, createdAt: 3 },
      { url: 'https://a.com', title: 'A', folderId: null, position: 0, createdAt: 1 },
      { url: 'https://b.com', title: 'B', folderId: null, position: 1, createdAt: 2 },
    ],
  })
  const merged = mergePayloads(null, incoming)
  assert.deepEqual(
    merged.bookmarks.map((b) => b.url),
    ['https://a.com', 'https://b.com', 'https://c.com'],
  )
})

// ------------------------------------------------------------ 载荷解析

test('解析合法载荷', () => {
  const text = JSON.stringify({
    schema: 2,
    exportedAt: 123,
    device: 'Pixel',
    folders: [],
    bookmarks: [{ url: 'https://a.com', title: 'A', folderId: '', position: 0, createdAt: 1 }],
    siteSettings: {},
    adblock: [],
    prefs: {},
  })
  const result = parsePayload(text)
  assert.equal(result.ok, true)
  assert.equal(result.payload.bookmarks.length, 1)
  // 空字符串 folderId 归一成 null（与客户端 ifBlank 行为一致）
  assert.equal(result.payload.bookmarks[0].folderId, null)
  assert.equal(result.payload.bookmarks[0].title, 'A')
})

test('非 JSON 判定失败（用于透传）', () => {
  const result = parsePayload('not json at all')
  assert.equal(result.ok, false)
  assert.equal(result.reason, 'json-invalid')
})

test('schema 缺失判定失败', () => {
  const result = parsePayload(JSON.stringify({ bookmarks: [] }))
  assert.equal(result.ok, false)
  assert.equal(result.reason, 'schema-missing')
})

test('schema 高于已知版本时判定失败（宁可透传也不误合并）', () => {
  const result = parsePayload(JSON.stringify({ schema: 99, bookmarks: [] }))
  assert.equal(result.ok, false)
  assert.equal(result.reason, 'schema-too-new')
})

test('缺 title 时用 url 兜底（与客户端一致）', () => {
  const result = parsePayload(
    JSON.stringify({ schema: 2, bookmarks: [{ url: 'https://a.com' }] }),
  )
  assert.equal(result.ok, true)
  assert.equal(result.payload.bookmarks[0].title, 'https://a.com')
})

test('重复 url 只保留第一条', () => {
  const result = parsePayload(
    JSON.stringify({
      schema: 2,
      bookmarks: [
        { url: 'https://a.com', title: 'first' },
        { url: 'https://a.com', title: 'second' },
      ],
    }),
  )
  assert.equal(result.payload.bookmarks.length, 1)
  assert.equal(result.payload.bookmarks[0].title, 'first')
})

test('序列化后客户端能再解回来（往返一致）', () => {
  const original = payload({
    exportedAt: 777,
    device: '往返',
    folders: [{ id: 'f1', name: '目录', position: 0, createdAt: 5 }],
    bookmarks: [
      { url: 'https://例子.com', title: '中文标题', folderId: 'f1', position: 0, createdAt: 6 },
    ],
    siteSettings: { 'a.com': { host: 'a.com', js: false, img: true, ua: false } },
    adblock: ['x.com'],
    prefs: { k: 'v' },
  })
  const merged = mergePayloads(null, original)
  const text = serializePayload(merged)
  const reparsed = parsePayload(text)
  assert.equal(reparsed.ok, true)
  assert.equal(reparsed.payload.bookmarks[0].url, 'https://例子.com')
  assert.equal(reparsed.payload.bookmarks[0].folderId, 'f1')
  assert.equal(reparsed.payload.device, '往返')
})
