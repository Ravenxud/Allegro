/**
 * WebDAV 门面：只实现客户端真正用到的 4 个动词。
 *
 * 客户端 `sync/WebDavClient.kt` 全文只有 PROPFIND / MKCOL / PUT / GET，
 * 期望语义（逐条对应源码）：
 *
 * | 动词              | 期望                                                        |
 * |-------------------|-------------------------------------------------------------|
 * | PROPFIND Depth: 0 | 2xx 存在；401/403 认证失败；404 目录不存在                  |
 * | MKCOL             | 2xx 或 405/301/409 都当"已存在"                              |
 * | PUT (JSON)        | 2xx 成功；507 空间不足                                       |
 * | GET               | 2xx 返回字节；404 = 首次同步（正常）                          |
 *
 * 设计选择：目录**隐式存在**——PROPFIND 对已认证的同步组一律返回 207，
 * MKCOL 幂等返回 201/405。原因是客户端"测试连接"会先 PROPFIND，
 * 若我们在新建组时 404，用户第一次测试就会看到"目录不存在"，体验不对。
 *
 * 同时支持任意深度目录（客户端把 directory 按段编码拼进路径）。
 */
import { ensureDir, listFiles, readFile, tx, writeFileUnsafe } from './db.mjs'
import { mergePayloads } from './merge.mjs'
import { parsePayload, serializePayload } from './payload.mjs'

const MAX_SEGMENT = 255

/**
 * 校验并规范化路径段。
 *
 * 允许 CJK 等 Unicode（客户端目录名可能是「我的备份」），
 * 只挡真正的危险输入：空段、`.`/`..`、分隔符、控制字符。
 *
 * @returns {{ ok: true, segments: string[] } | { ok: false, reason: string }}
 */
export function parseDavPath(pathname) {
  // 去掉前导 /dav/
  const raw = pathname.replace(/^\/dav\/?/, '')
  const trailingSlash = raw.endsWith('/')
  const parts = raw.split('/').filter((segment) => segment.length > 0)

  const segments = []
  for (const part of parts) {
    let decoded
    try {
      decoded = decodeURIComponent(part)
    } catch {
      return { ok: false, reason: 'bad-encoding' }
    }
    if (decoded === '.' || decoded === '..') return { ok: false, reason: 'path-traversal' }
    if (decoded.includes('/') || decoded.includes('\\')) return { ok: false, reason: 'path-separator' }
    if (decoded.includes('\0')) return { ok: false, reason: 'nul-byte' }
    // eslint-disable-next-line no-control-regex
    if (/[\u0000-\u001f\u007f]/.test(decoded)) return { ok: false, reason: 'control-char' }
    if (decoded.length > MAX_SEGMENT) return { ok: false, reason: 'segment-too-long' }
    segments.push(decoded)
  }

  return { ok: true, segments, trailingSlash }
}

function xmlEscape(text) {
  return String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')
}

function encodeSegment(segment) {
  return encodeURIComponent(segment)
}

/** 拼回目录的存储键（用 / 连接，与 files.dir 列一致）。 */
function dirKey(segments) {
  return segments.join('/')
}

/**
 * PROPFIND：返回 207 Multi-Status。
 *
 * 客户端只看状态码，但这里给出合法的 multistatus，
 * 方便用普通 WebDAV 客户端（如 cadaver / Windows 资源管理器）调试。
 */
function handlePropfind(req, res, { db, group, segments }) {
  const dir = dirKey(segments)
  const files = listFiles(db, group.id, dir)
  const now = new Date().toUTCString()
  const selfHref = `/dav/${segments.map(encodeSegment).join('/')}/`

  const entries = files
    .map((file) => {
      const href = `${selfHref}${encodeSegment(file.name)}`
      return `  <d:response>
    <d:href>${xmlEscape(href)}</d:href>
    <d:propstat>
      <d:prop>
        <d:getcontentlength>${file.size ?? 0}</d:getcontentlength>
        <d:getlastmodified>${new Date(file.updated_at).toUTCString()}</d:getlastmodified>
        <d:getetag>&quot;v${file.version}&quot;</d:getetag>
        <d:resourcetype/>
      </d:prop>
      <d:status>HTTP/1.1 200 OK</d:status>
    </d:propstat>
  </d:response>`
    })
    .join('\n')

  const body = `<?xml version="1.0" encoding="utf-8"?>
<d:multistatus xmlns:d="DAV:">
  <d:response>
    <d:href>${xmlEscape(selfHref)}</d:href>
    <d:propstat>
      <d:prop>
        <d:displayname>${xmlEscape(segments[segments.length - 1] ?? '')}</d:displayname>
        <d:getlastmodified>${now}</d:getlastmodified>
        <d:resourcetype><d:collection/></d:resourcetype>
      </d:prop>
      <d:status>HTTP/1.1 200 OK</d:status>
    </d:propstat>
  </d:response>
${entries}
</d:multistatus>`

  res.writeHead(207, {
    'Content-Type': 'application/xml; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
  })
  res.end(body)
}

/** MKCOL：幂等创建目录；已存在按 405 返回（客户端视为成功）。 */
function handleMkcol(req, res, { db, group, segments, now }) {
  if (segments.length === 0) {
    res.writeHead(405)
    res.end()
    return
  }
  const dir = dirKey(segments)
  const created = ensureDir(db, group.id, dir, now)
  res.writeHead(created ? 201 : 405)
  res.end()
}

/**
 * PUT：解析 → 与已存内容合并 → 写回。
 *
 * 关键安全行为：**载荷解析失败时原样透传**（不合并、不丢弃），
 * 这样未来客户端加字段、或我们解析器遇到意外结构，都不会毁掉用户数据。
 */
function handlePut(req, res, { db, group, segments, body, now, log }) {
  if (segments.length === 0) {
    res.writeHead(409)
    res.end()
    return
  }

  const fileName = segments[segments.length - 1]
  const dir = dirKey(segments.slice(0, -1))
  const text = body.toString('utf8')
  const incoming = parsePayload(text)

  // 关键：读 + 合并 + 写 必须在**同一个事务**里。
  // 否则两台设备同时同步时，双方都读到旧基线、各自合并、后写者覆盖前者 → 丢更新。
  const { version, bytes, merged, bookmarkCount, folderCount } = tx(db, () => {
    let payloadBytes = body
    let didMerge = false
    let bookmarkTotal
    let folderTotal

    if (incoming.ok) {
      const existing = readFile(db, group.id, dir, fileName)
      let base = null
      if (existing) {
        const parsedExisting = parsePayload(existing.body.toString('utf8'))
        if (parsedExisting.ok) base = parsedExisting.payload
      }
      const result = mergePayloads(base, incoming.payload)
      payloadBytes = Buffer.from(serializePayload(result), 'utf8')
      didMerge = true
      bookmarkTotal = result.bookmarks.length
      folderTotal = result.folders.length
    }

    const nextVersion = writeFileUnsafe(db, group.id, dir, fileName, payloadBytes, now)
    return {
      version: nextVersion,
      bytes: payloadBytes.length,
      merged: didMerge,
      bookmarkCount: bookmarkTotal,
      folderCount: folderTotal,
    }
  })

  res.writeHead(204, { ETag: `"v${version}"` })
  res.end()

  log.info(
    {
      group: group.id,
      dir,
      file: fileName,
      version,
      bytes,
      merged,
      bookmarks: bookmarkCount,
      folders: folderCount,
    },
    merged ? 'put ok (merged)' : 'put ok (passthrough)',
  )
}

/** GET：返回文件；不存在 404（客户端视作首次同步）。 */
function handleGet(req, res, { db, group, segments }) {
  if (segments.length === 0) {
    res.writeHead(405)
    res.end()
    return
  }
  const fileName = segments[segments.length - 1]
  const dir = dirKey(segments.slice(0, -1))
  const row = readFile(db, group.id, dir, fileName)
  if (!row) {
    res.writeHead(404)
    res.end()
    return
  }

  // 客户端不用条件请求，但支持一下便于调试与将来的带宽优化
  const ifNoneMatch = req.headers['if-none-match']
  const etag = `"v${row.version}"`
  if (ifNoneMatch && ifNoneMatch.split(',').some((tag) => tag.trim() === etag)) {
    res.writeHead(304, { ETag: etag })
    res.end()
    return
  }

  res.writeHead(200, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': row.body.length,
    ETag: etag,
  })
  res.end(row.body)
}

/** DELETE：客户端暂未使用，留给管理/调试。 */
function handleDelete(req, res, { db, group, segments }) {
  if (segments.length === 0) {
    res.writeHead(405)
    res.end()
    return
  }
  const fileName = segments[segments.length - 1]
  const dir = dirKey(segments.slice(0, -1))
  const row = readFile(db, group.id, dir, fileName)
  if (!row) {
    res.writeHead(404)
    res.end()
    return
  }
  // 复用 writeFile 会写内容，这里直接删；保持简单
  db.prepare('DELETE FROM files WHERE group_id = ? AND dir = ? AND name = ?').run(
    group.id,
    dir,
    fileName,
  )
  res.writeHead(204)
  res.end()
}

/**
 * WebDAV 路由入口。
 *
 * @param {import('node:http').IncomingMessage} req
 * @param {import('node:http').ServerResponse} res
 * @param {{ db: object, group: object, segments: string[], trailingSlash: boolean,
 *           body: Buffer, method: string, now: number, log: object }} ctx
 */
export function handleDav(req, res, ctx) {
  const method = req.method.toUpperCase()

  switch (method) {
    case 'PROPFIND':
      return handlePropfind(req, res, ctx)
    case 'MKCOL':
      return handleMkcol(req, res, ctx)
    case 'PUT':
      return handlePut(req, res, ctx)
    case 'GET':
      return handleGet(req, res, ctx)
    case 'HEAD': {
      if (ctx.segments.length === 0) {
        res.writeHead(405)
        return res.end()
      }
      const dir = dirKey(ctx.segments.slice(0, -1))
      const row = readFile(ctx.db, ctx.group.id, dir, ctx.segments[ctx.segments.length - 1])
      if (!row) {
        res.writeHead(404)
        return res.end()
      }
      res.writeHead(200, {
        'Content-Type': 'application/json; charset=utf-8',
        'Content-Length': row.body.length,
        ETag: `"v${row.version}"`,
      })
      return res.end()
    }
    case 'DELETE':
      return handleDelete(req, res, ctx)
    case 'OPTIONS':
      res.writeHead(200, {
        Allow: 'OPTIONS, PROPFIND, MKCOL, PUT, GET, HEAD, DELETE',
        DAV: '1, 3',
        'Content-Length': 0,
      })
      return res.end()
    default:
      res.writeHead(405, { Allow: 'OPTIONS, PROPFIND, MKCOL, PUT, GET, HEAD, DELETE' })
      return res.end()
  }
}

export { dirKey }
