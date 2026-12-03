/**
 * Allegro 配套后端（P1）：WebDAV 门面 + 同步密钥。
 *
 * 零依赖：只用 Node 标准库（node:http / node:sqlite / node:crypto），
 * 不需要 npm install，也没有原生编译。
 *
 * 启动：
 *   ADMIN_TOKEN=secret node src/server.mjs
 *
 * 环境变量：
 *   PORT             监听端口（默认 3000）
 *   DATABASE_PATH    SQLite 路径（默认 ./data/allegro.db）
 *   ADMIN_TOKEN      管理口令；不设则管理接口整体关闭
 *   MAX_BODY_BYTES   请求体上限（默认 8 MiB）
 *   LOG_LEVEL        debug | info | warn | error（默认 info）
 */
import { createServer } from 'node:http'
import { mkdirSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { randomUUID } from 'node:crypto'

import {
  createGroup,
  deleteGroup,
  findGroupByKeyHash,
  listGroups,
  openDatabase,
  stats,
} from './db.mjs'
import { checkAdminToken, extractSyncKey, generateSyncKey, hashKey } from './auth.mjs'
import { handleDav, parseDavPath } from './webdav.mjs'

// ---------------------------------------------------------------- 配置

const PORT = Number(process.env.PORT ?? 3000)
const DATABASE_PATH = process.env.DATABASE_PATH ?? './data/allegro.db'
const ADMIN_TOKEN = process.env.ADMIN_TOKEN ?? ''
const MAX_BODY_BYTES = Number(process.env.MAX_BODY_BYTES ?? 8 * 1024 * 1024)
const LOG_LEVEL = process.env.LOG_LEVEL ?? 'info'

// ---------------------------------------------------------------- 日志

const LEVELS = { debug: 10, info: 20, warn: 30, error: 40 }
const threshold = LEVELS[LOG_LEVEL] ?? LEVELS.info

/**
 * 极简结构化日志：一行一个 JSON。
 * 纪律：**绝不记录密钥、绝不记录 payload 内容**。
 */
function emit(level, fields, message) {
  if ((LEVELS[level] ?? 0) < threshold) return
  const line = { level, time: new Date().toISOString(), msg: message, ...fields }
  process.stdout.write(`${JSON.stringify(line)}\n`)
}

const log = {
  debug: (f, m) => emit('debug', f, m),
  info: (f, m) => emit('info', f, m),
  warn: (f, m) => emit('warn', f, m),
  error: (f, m) => emit('error', f, m),
}

// ---------------------------------------------------------------- 限流

/**
 * 滑动窗口限流（进程内）。单机部署够用；将来多实例换 Redis。
 * key 用「密钥哈希前缀」或 IP，不存明文。
 */
function createRateLimiter({ windowMs, max }) {
  const buckets = new Map()
  return function allow(key) {
    const now = Date.now()
    const entry = buckets.get(key)
    if (!entry || now - entry.start > windowMs) {
      buckets.set(key, { start: now, count: 1 })
      // 顺带清理过期桶，避免无界增长
      if (buckets.size > 10_000) {
        for (const [k, v] of buckets) {
          if (now - v.start > windowMs) buckets.delete(k)
        }
      }
      return true
    }
    entry.count += 1
    return entry.count <= max
  }
}

const davLimiter = createRateLimiter({ windowMs: 60_000, max: 120 })
const adminLimiter = createRateLimiter({ windowMs: 60_000, max: 30 })

// ---------------------------------------------------------------- 工具

function sendJson(res, status, payload) {
  const body = Buffer.from(JSON.stringify(payload), 'utf8')
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': body.length,
    'Cache-Control': 'no-store',
  })
  res.end(body)
}

function sendText(res, status, text) {
  const body = Buffer.from(text, 'utf8')
  res.writeHead(status, {
    'Content-Type': 'text/plain; charset=utf-8',
    'Content-Length': body.length,
  })
  res.end(body)
}

/** 读取请求体，超过上限直接 413 并断开。 */
function readBody(req, limit) {
  return new Promise((resolvePromise) => {
    const chunks = []
    let size = 0
    let aborted = false

    req.on('data', (chunk) => {
      if (aborted) return
      size += chunk.length
      if (size > limit) {
        aborted = true
        resolvePromise({ ok: false, reason: 'too-large' })
        // 停止读取，避免继续占用内存
        req.destroy()
        return
      }
      chunks.push(chunk)
    })
    req.on('end', () => {
      if (aborted) return
      resolvePromise({ ok: true, body: Buffer.concat(chunks) })
    })
    req.on('error', () => {
      if (aborted) return
      aborted = true
      resolvePromise({ ok: false, reason: 'aborted' })
    })
  })
}

function clientIp(req) {
  const forwarded = req.headers['x-forwarded-for']
  if (typeof forwarded === 'string' && forwarded.length > 0) {
    return forwarded.split(',')[0].trim()
  }
  return req.socket?.remoteAddress ?? 'unknown'
}

// ---------------------------------------------------------------- 数据库

mkdirSync(dirname(resolve(DATABASE_PATH)), { recursive: true })
const db = openDatabase(DATABASE_PATH)
log.info({ path: resolve(DATABASE_PATH) }, 'database ready')

// ---------------------------------------------------------------- 请求处理

async function handleAdmin(req, res, pathname) {
  if (!ADMIN_TOKEN) {
    return sendJson(res, 404, { error: 'admin_disabled' })
  }
  if (!adminLimiter(clientIp(req))) {
    return sendJson(res, 429, { error: 'rate_limited' })
  }
  if (!checkAdminToken(req.headers['x-admin-token'], ADMIN_TOKEN)) {
    return sendJson(res, 401, { error: 'unauthorized' })
  }

  // POST /admin/groups —— 新建同步组，返回密钥（只返回这一次）
  if (pathname === '/admin/groups' && req.method === 'POST') {
    const key = generateSyncKey()
    const id = randomUUID()
    createGroup(db, { id, keyHash: hashKey(key), now: Date.now() })
    log.info({ group: id }, 'group created')
    return sendJson(res, 201, { id, key })
  }

  // GET /admin/groups —— 列表（不含密钥）
  if (pathname === '/admin/groups' && req.method === 'GET') {
    return sendJson(res, 200, { groups: listGroups(db) })
  }

  // DELETE /admin/groups/:id —— 物理删除该组全部数据
  const deleteMatch = /^\/admin\/groups\/([0-9a-fA-F-]{36})$/.exec(pathname)
  if (deleteMatch && req.method === 'DELETE') {
    const removed = deleteGroup(db, deleteMatch[1])
    log.info({ group: deleteMatch[1], removed }, 'group deleted')
    return sendJson(res, removed ? 200 : 404, { removed })
  }

  // GET /admin/stats
  if (pathname === '/admin/stats' && req.method === 'GET') {
    return sendJson(res, 200, stats(db))
  }

  return sendJson(res, 404, { error: 'not_found' })
}

async function route(req, res) {
  const url = new URL(req.url ?? '/', `http://${req.headers.host ?? 'localhost'}`)
  const pathname = url.pathname

  // 健康检查（不需要认证，给负载均衡/容器探活用）
  if (pathname === '/healthz') {
    return sendJson(res, 200, { ok: true })
  }

  if (pathname.startsWith('/admin/')) {
    return handleAdmin(req, res, pathname)
  }

  // ---------------- WebDAV 门面 ----------------
  if (pathname === '/dav' || pathname.startsWith('/dav/')) {
    const key = extractSyncKey(req.headers.authorization)
    if (!key) {
      res.writeHead(401, { 'WWW-Authenticate': 'Basic realm="Allegro", charset="UTF-8"' })
      return res.end()
    }

    const keyHash = hashKey(key)
    // 限流键用哈希前 16 位，不落明文
    if (!davLimiter(keyHash.slice(0, 16))) {
      return sendJson(res, 429, { error: 'rate_limited' })
    }

    const group = findGroupByKeyHash(db, keyHash)
    if (!group) {
      log.warn({ ip: clientIp(req) }, 'dav auth failed')
      res.writeHead(401, { 'WWW-Authenticate': 'Basic realm="Allegro", charset="UTF-8"' })
      return res.end()
    }

    const parsed = parseDavPath(pathname)
    if (!parsed.ok) {
      log.warn({ group: group.id, reason: parsed.reason }, 'dav bad path')
      return sendJson(res, 400, { error: parsed.reason })
    }

    const method = (req.method ?? 'GET').toUpperCase()
    let body = Buffer.alloc(0)
    if (method === 'PUT') {
      const read = await readBody(req, MAX_BODY_BYTES)
      if (!read.ok) {
        if (read.reason === 'too-large') {
          // 客户端把 507 当"空间不足"，语义接近
          return sendJson(res, 413, { error: 'payload_too_large', limit: MAX_BODY_BYTES })
        }
        return
      }
      body = read.body
    }

    return handleDav(req, res, {
      db,
      group,
      segments: parsed.segments,
      trailingSlash: parsed.trailingSlash,
      body,
      method,
      now: Date.now(),
      log,
    })
  }

  return sendJson(res, 404, { error: 'not_found' })
}

// ---------------------------------------------------------------- 服务器

const server = createServer((req, res) => {
  const started = process.hrtime.bigint()
  res.on('finish', () => {
    const ms = Number(process.hrtime.bigint() - started) / 1e6
    // 成功路径用 debug，避免刷屏；错误状态打 warn
    const fields = {
      method: req.method,
      path: (req.url ?? '').split('?')[0],
      status: res.statusCode,
      ms: Number(ms.toFixed(1)),
    }
    if (res.statusCode >= 400) log.warn(fields, 'request')
    else log.debug(fields, 'request')
  })

  Promise.resolve()
    .then(() => route(req, res))
    .catch((error) => {
      log.error({ err: String(error?.message ?? error) }, 'unhandled')
      if (!res.headersSent) {
        sendJson(res, 500, { error: 'internal' })
      } else {
        res.end()
      }
    })
})

server.listen(PORT, () => {
  log.info({ port: PORT, bodyLimit: MAX_BODY_BYTES, admin: !!ADMIN_TOKEN }, 'listening')
})

// 优雅退出：先停止接受新连接，再关库
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => {
    log.info({ signal }, 'shutting down')
    server.close(() => {
      try {
        db.close()
      } catch {
        // 关库失败不影响退出
      }
      process.exit(0)
    })
    // 兜底：5s 后强退
    setTimeout(() => process.exit(0), 5000).unref()
  })
}

export { server, db }
