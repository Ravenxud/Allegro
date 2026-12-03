/**
 * 同步密钥认证。
 *
 * 设计要点（对齐 AGENTS.md「不加账号系统」）：
 * - 没有邮箱、没有密码、没有注册，只有一把 32 字节随机密钥
 * - 库里只存 sha256(key)，不存明文——库泄露也拿不到可用密钥
 * - 客户端无需改动：把密钥填进 WebDAV 的 password 字段，user 随便填
 */
import { createHash, randomBytes, timingSafeEqual } from 'node:crypto'

/** 生成一把同步密钥：32 字节 → base64url，43 字符。 */
export function generateSyncKey() {
  return randomBytes(32).toString('base64url')
}

/** 密钥哈希（十六进制定长 64 字符）。 */
export function hashKey(key) {
  return createHash('sha256').update(String(key), 'utf8').digest('hex')
}

/**
 * 哈希比较用定长比较，避免计时侧信道。
 * sha256 输出固定 64 字符，长度不会泄漏信息。
 */
export function safeEqualHex(a, b) {
  const bufA = Buffer.from(a, 'hex')
  const bufB = Buffer.from(b, 'hex')
  if (bufA.length !== bufB.length || bufA.length === 0) return false
  return timingSafeEqual(bufA, bufB)
}

/**
 * 解析 `Authorization: Basic <base64>`，返回密钥（password 部分）。
 *
 * 兼容三种写法：
 * - `Basic base64("allegro:<key>")`  ← 客户端默认（user 可任意）
 * - `Basic base64("<key>:")`         ← 只填密钥在 user 位
 * - `Basic base64("<key>")`          ← 没有冒号（少数客户端）
 *
 * 返回 null 表示没有可用的 Basic 头。
 */
export function extractSyncKey(authorization) {
  if (!authorization || typeof authorization !== 'string') return null
  const match = /^Basic\s+(.+)$/i.exec(authorization.trim())
  if (!match) return null

  let decoded
  try {
    decoded = Buffer.from(match[1], 'base64').toString('utf8')
  } catch {
    return null
  }

  const colon = decoded.indexOf(':')
  if (colon < 0) return decoded.trim() || null

  const user = decoded.slice(0, colon).trim()
  const password = decoded.slice(colon + 1).trim()

  // 优先用 password；password 为空时退回 user（用户可能把密钥填在用户名）
  return password || user || null
}

/** 校验管理口令（用 X-Admin-Token 头），定长比较。 */
export function checkAdminToken(provided, expected) {
  if (!expected) return false
  if (!provided) return false
  const a = createHash('sha256').update(String(provided), 'utf8').digest()
  const b = createHash('sha256').update(String(expected), 'utf8').digest()
  return timingSafeEqual(a, b)
}
