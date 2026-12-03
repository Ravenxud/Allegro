/**
 * 端到端测试：起真实 HTTP 服务器，用**与客户端相同的调用顺序**打一遍。
 *
 * 调用顺序照抄 sync/WebDavClient.kt：
 *   check()          → PROPFIND 目录
 *   ensureDirectory()→ MKCOL（405 当成功）
 *   upload()         → MKCOL 后 PUT
 *   download()       → GET（404 = 首次同步）
 */
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { mkdtempSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import test, { after, before } from 'node:test'

const __dirname = dirname(fileURLToPath(import.meta.url))
const SERVER = join(__dirname, '..', 'src', 'server.mjs')
const ADMIN_TOKEN = 'test-admin-token'

let child
let baseUrl
let workDir
let syncKey

function basic(key, user = 'allegro') {
  return `Basic ${Buffer.from(`${user}:${key}`).toString('base64')}`
}

async function waitForReady(url, timeoutMs = 10_000) {
  const deadline = Date.now() + timeoutMs
  while (Date.now() < deadline) {
    try {
      const response = await fetch(`${url}/healthz`)
      if (response.ok) return true
    } catch {
      // 还没起来
    }
    await new Promise((r) => setTimeout(r, 100))
  }
  throw new Error('server did not become ready')
}

before(async () => {
  workDir = mkdtempSync(join(tmpdir(), 'allegro-backend-'))
  const port = 41000 + Math.floor(Math.random() * 2000)
  baseUrl = `http://127.0.0.1:${port}`

  child = spawn(process.execPath, [SERVER], {
    env: {
      ...process.env,
      PORT: String(port),
      DATABASE_PATH: join(workDir, 'test.db'),
      ADMIN_TOKEN,
      LOG_LEVEL: 'error',
    },
    stdio: 'ignore',
  })

  await waitForReady(baseUrl)

  // 建一个同步组拿到密钥
  const response = await fetch(`${baseUrl}/admin/groups`, {
    method: 'POST',
    headers: { 'X-Admin-Token': ADMIN_TOKEN },
  })
  assert.equal(response.status, 201)
  const body = await response.json()
  assert.ok(body.key && body.key.length >= 40, '密钥长度应 >= 40')
  assert.ok(body.id)
  syncKey = body.key
})

after(() => {
  if (child) child.kill('SIGKILL')
  if (workDir) rmSync(workDir, { recursive: true, force: true })
})

// ------------------------------------------------------------------ 健康检查

test('GET /healthz 返回 ok', async () => {
  const response = await fetch(`${baseUrl}/healthz`)
  assert.equal(response.status, 200)
  assert.deepEqual(await response.json(), { ok: true })
})

// ------------------------------------------------------------------ 认证

test('无 Basic 头 → 401 且带 WWW-Authenticate', async () => {
  const response = await fetch(`${baseUrl}/dav/Allegro/`, { method: 'PROPFIND' })
  assert.equal(response.status, 401)
  assert.match(response.headers.get('www-authenticate') ?? '', /Basic/)
})

test('错误密钥 → 401', async () => {
  const response = await fetch(`${baseUrl}/dav/Allegro/`, {
    method: 'PROPFIND',
    headers: { Authorization: basic('wrong-key-wrong-key-wrong-key') },
  })
  assert.equal(response.status, 401)
})

test('密钥填在 user 位也能用（兼容写法）', async () => {
  const response = await fetch(`${baseUrl}/dav/Allegro/`, {
    method: 'PROPFIND',
    headers: { Authorization: basic(syncKey, syncKey) },
  })
  assert.equal(response.status, 207)
})

// ------------------------------------------------------------------ 客户端调用序列

test('完整同步流程：PROPFIND → MKCOL → PUT → GET', async () => {
  // 用独立目录，避免与其他测试共享状态
  const dirName = '流程'
  const dir = `${baseUrl}/dav/${encodeURIComponent(dirName)}/`
  const file = `${dir}allegro-sync.json`
  const auth = basic(syncKey)

  // 1) check()：目录隐式存在 → 207
  const propfind = await fetch(dir, { method: 'PROPFIND', headers: { Authorization: auth } })
  assert.equal(propfind.status, 207)

  // 2) download() 首次：404（客户端视为正常）
  const firstGet = await fetch(file, { headers: { Authorization: auth } })
  assert.equal(firstGet.status, 404)

  // 3) ensureDirectory()：首次创建 201
  const mkcol1 = await fetch(dir, { method: 'MKCOL', headers: { Authorization: auth } })
  assert.equal(mkcol1.status, 201)

  // 4) 幂等：再建一次 405（客户端当成功）
  const mkcol2 = await fetch(dir, { method: 'MKCOL', headers: { Authorization: auth } })
  assert.equal(mkcol2.status, 405)

  // 5) PUT
  const payloadA = {
    schema: 2,
    exportedAt: 1000,
    device: '设备A',
    folders: [{ id: 'f1', name: '工作', position: 0, createdAt: 10 }],
    bookmarks: [
      { url: 'https://a.com', title: 'A 站', folderId: 'f1', position: 0, createdAt: 11 },
    ],
    siteSettings: {},
    adblock: [],
    prefs: { theme: 'dark' },
  }
  const put = await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json; charset=utf-8' },
    body: JSON.stringify(payloadA),
  })
  assert.equal(put.status, 204)
  assert.match(put.headers.get('etag') ?? '', /^"v\d+"$/)

  // 6) 读回来：内容可被客户端解码
  const get = await fetch(file, { headers: { Authorization: auth } })
  assert.equal(get.status, 200)
  const stored = await get.json()
  assert.equal(stored.schema, 2)
  assert.equal(stored.device, '设备A')
  assert.equal(stored.bookmarks.length, 1)
  assert.equal(stored.bookmarks[0].url, 'https://a.com')
  assert.equal(stored.bookmarks[0].folderId, 'f1')
  assert.equal(stored.prefs.theme, 'dark')
  assert.equal(stored.folders[0].name, '工作')
})

test('两台设备交替同步：书签取并集', async () => {
  const dirName = '双设备'
  const dir = `${baseUrl}/dav/${encodeURIComponent(dirName)}/`
  const file = `${dir}allegro-sync.json`
  const auth = basic(syncKey)

  // 设备 A 上线
  const putA = await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      schema: 2,
      exportedAt: 1000,
      device: '设备A',
      folders: [{ id: 'f1', name: '工作', position: 0, createdAt: 10 }],
      bookmarks: [
        { url: 'https://a.com', title: 'A 站', folderId: 'f1', position: 0, createdAt: 11 },
      ],
      siteSettings: {},
      adblock: [],
      prefs: {},
    }),
  })
  assert.equal(putA.status, 204)

  // 设备 B 上传**它自己的完整状态**（不含 a.com）
  const putB = await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      schema: 2,
      exportedAt: 2000,
      device: '设备B',
      folders: [],
      bookmarks: [
        { url: 'https://b.com', title: 'B 站', folderId: null, position: 0, createdAt: 20 },
      ],
      siteSettings: {},
      adblock: ['b.com'],
      prefs: {},
    }),
  })
  assert.equal(putB.status, 204)

  const merged = await (await fetch(file, { headers: { Authorization: auth } })).json()
  const urls = merged.bookmarks.map((b) => b.url).sort()

  // 关键：设备 B 没提交 a.com，但服务端保守合并保留了它
  assert.deepEqual(urls, ['https://a.com', 'https://b.com'])
  // 文件夹也保留（B 没提交 folders）
  assert.equal(merged.folders.length, 1)
  assert.equal(merged.folders[0].name, '工作')
  // 白名单并集
  assert.deepEqual(merged.adblock, ['b.com'])
  // exportedAt 取较大值
  assert.equal(merged.exportedAt, 2000)
})

test('同 URL 冲突时以较新导出为准', async () => {
  const dirName = '冲突'
  const dir = `${baseUrl}/dav/${encodeURIComponent(dirName)}/`
  const file = `${dir}allegro-sync.json`
  const auth = basic(syncKey)

  // 先写"较新"的一份（exportedAt 大）
  await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      schema: 2,
      exportedAt: 5000,
      device: '新设备',
      folders: [],
      bookmarks: [
        { url: 'https://a.com', title: '新标题', folderId: null, position: 0, createdAt: 1 },
      ],
      siteSettings: {},
      adblock: [],
      prefs: {},
    }),
  })

  // 再写"较旧"的一份（exportedAt 小）→ 应保留新标题
  await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({
      schema: 2,
      exportedAt: 100,
      device: '旧设备',
      folders: [],
      bookmarks: [
        { url: 'https://a.com', title: '旧标题', folderId: null, position: 0, createdAt: 1 },
      ],
      siteSettings: {},
      adblock: [],
      prefs: {},
    }),
  })

  const stored = await (await fetch(file, { headers: { Authorization: auth } })).json()
  const aCom = stored.bookmarks.find((b) => b.url === 'https://a.com')
  assert.equal(aCom.title, '新标题')
  // exportedAt 仍是较大值
  assert.equal(stored.exportedAt, 5000)
})

test('并发 PUT 不丢更新（读-合并-写在同事务里）', async () => {
  const dir = `${baseUrl}/dav/${encodeURIComponent('并发')}/`
  const file = `${dir}allegro-sync.json`
  const auth = basic(syncKey)
  const total = 8

  // 8 台"设备"同时上传，每台只带自己的一条书签
  const puts = Array.from({ length: total }, (_, i) =>
    fetch(file, {
      method: 'PUT',
      headers: { Authorization: auth, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        schema: 2,
        exportedAt: 1000 + i,
        device: `设备${i}`,
        folders: [],
        bookmarks: [
          {
            url: `https://concurrent-${i}.com`,
            title: `并发 ${i}`,
            folderId: null,
            position: i,
            createdAt: i,
          },
        ],
        siteSettings: {},
        adblock: [],
        prefs: {},
      }),
    }),
  )
  const results = await Promise.all(puts)
  for (const response of results) assert.equal(response.status, 204)

  const stored = await (await fetch(file, { headers: { Authorization: auth } })).json()
  const urls = new Set(stored.bookmarks.map((b) => b.url))
  // 关键：8 条都在，没有被后写者覆盖掉
  assert.equal(urls.size, total, `期望 ${total} 条书签，实际 ${urls.size} 条`)
  for (let i = 0; i < total; i += 1) {
    assert.ok(urls.has(`https://concurrent-${i}.com`), `缺 https://concurrent-${i}.com`)
  }
})

test('GET 带 If-None-Match 命中 → 304', async () => {
  const dir = `${baseUrl}/dav/${encodeURIComponent('缓存')}/`
  const file = `${dir}allegro-sync.json`
  const auth = basic(syncKey)

  await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({ schema: 2, exportedAt: 1, bookmarks: [], folders: [] }),
  })

  const first = await fetch(file, { headers: { Authorization: auth } })
  assert.equal(first.status, 200)
  const etag = first.headers.get('etag')
  assert.ok(etag, '应返回 ETag')
  await first.arrayBuffer()

  const second = await fetch(file, { headers: { Authorization: auth, 'If-None-Match': etag } })
  assert.equal(second.status, 304)
})

test('MKCOL 新目录 → 201', async () => {
  const response = await fetch(`${baseUrl}/dav/我的备份/`, {
    method: 'MKCOL',
    headers: { Authorization: basic(syncKey) },
  })
  assert.equal(response.status, 201)
})

test('中文目录名可用（客户端会 URL 编码）', async () => {
  const dir = `${baseUrl}/dav/${encodeURIComponent('我的备份')}/`
  const auth = basic(syncKey)
  const propfind = await fetch(dir, { method: 'PROPFIND', headers: { Authorization: auth } })
  assert.equal(propfind.status, 207)

  const put = await fetch(`${dir}${encodeURIComponent('同步 文件.json')}`, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: JSON.stringify({ schema: 2, exportedAt: 1, bookmarks: [], folders: [] }),
  })
  assert.equal(put.status, 204)

  const get = await fetch(`${dir}${encodeURIComponent('同步 文件.json')}`, {
    headers: { Authorization: auth },
  })
  assert.equal(get.status, 200)
})

// ------------------------------------------------------------------ 安全

test('路径穿越被拒 → 400', async () => {
  const response = await fetch(`${baseUrl}/dav/..%2F..%2Fetc/passwd`, {
    method: 'PUT',
    headers: { Authorization: basic(syncKey), 'Content-Type': 'application/json' },
    body: JSON.stringify({ schema: 2 }),
  })
  assert.equal(response.status, 400)
})

test('超大请求体被拒（413 或连接被断开）', async () => {
  const huge = 'x'.repeat(9 * 1024 * 1024)
  // 服务器超限后主动 destroy 连接以免继续占内存，客户端可能收到 413 也可能 ECONNRESET，
  // 两种都说明"没有把 9MB 读进内存"，达到目的。
  let rejected = false
  try {
    const response = await fetch(`${baseUrl}/dav/Allegro/huge.json`, {
      method: 'PUT',
      headers: { Authorization: basic(syncKey), 'Content-Type': 'application/json' },
      body: huge,
    })
    rejected = response.status === 413 || response.status >= 400
  } catch {
    rejected = true // ECONNRESET 也算拒绝
  }
  assert.equal(rejected, true, '超大请求体必须被拒绝')
})

test('无法解析的载荷原样透传（不丢数据）', async () => {
  const file = `${baseUrl}/dav/Allegro/raw.json`
  const auth = basic(syncKey)
  const raw = 'this is not json but must survive'

  const put = await fetch(file, {
    method: 'PUT',
    headers: { Authorization: auth, 'Content-Type': 'application/json' },
    body: raw,
  })
  assert.equal(put.status, 204)

  const get = await fetch(file, { headers: { Authorization: auth } })
  assert.equal(await get.text(), raw)
})

// ------------------------------------------------------------------ 管理

test('管理接口：无口令 401，口令错 401', async () => {
  const none = await fetch(`${baseUrl}/admin/groups`)
  assert.equal(none.status, 401)
  const wrong = await fetch(`${baseUrl}/admin/groups`, {
    headers: { 'X-Admin-Token': 'nope' },
  })
  assert.equal(wrong.status, 401)
})

test('管理接口：列表不含密钥', async () => {
  const response = await fetch(`${baseUrl}/admin/groups`, {
    headers: { 'X-Admin-Token': ADMIN_TOKEN },
  })
  assert.equal(response.status, 200)
  const { groups } = await response.json()
  assert.ok(groups.length >= 1)
  const serialized = JSON.stringify(groups)
  assert.ok(!serialized.includes(syncKey), '列表绝不能包含密钥明文')
  assert.ok(!serialized.includes('key_hash'), '也不能泄漏哈希')
})

test('管理接口：统计', async () => {
  const response = await fetch(`${baseUrl}/admin/stats`, {
    headers: { 'X-Admin-Token': ADMIN_TOKEN },
  })
  assert.equal(response.status, 200)
  const body = await response.json()
  assert.ok(body.groups >= 1)
  assert.ok(body.files >= 1)
  assert.ok(body.bytes > 0)
})

test('吊销组后密钥立即失效', async () => {
  // 新建一个独立组来测试吊销，不影响主测试组
  const created = await fetch(`${baseUrl}/admin/groups`, {
    method: 'POST',
    headers: { 'X-Admin-Token': ADMIN_TOKEN },
  })
  const { id, key } = await created.json()

  // 吊销前可用
  const before401 = await fetch(`${baseUrl}/dav/Allegro/`, {
    method: 'PROPFIND',
    headers: { Authorization: basic(key) },
  })
  assert.equal(before401.status, 207)

  const removed = await fetch(`${baseUrl}/admin/groups/${id}`, {
    method: 'DELETE',
    headers: { 'X-Admin-Token': ADMIN_TOKEN },
  })
  assert.equal(removed.status, 200)

  // 吊销后 401
  const after401 = await fetch(`${baseUrl}/dav/Allegro/`, {
    method: 'PROPFIND',
    headers: { Authorization: basic(key) },
  })
  assert.equal(after401.status, 401)
})
