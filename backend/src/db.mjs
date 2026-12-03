/**
 * SQLite 存储层（node:sqlite，Node 22.5+ 内置，无原生依赖）。
 *
 * 设计取舍：P1 只存「同步组 + 目录 + 文件」三张表。
 * 规范化表（sync_bookmarks 等）留到 P4——那时才需要按记录做墓碑合并；
 * P1 的合并直接在 payload JSON 上做（文件只有几十 KB，内存里合完全够）。
 */
import { DatabaseSync } from 'node:sqlite'

const SCHEMA = `
CREATE TABLE IF NOT EXISTS sync_groups (
  id          TEXT PRIMARY KEY,
  key_hash    TEXT UNIQUE NOT NULL,
  created_at  INTEGER NOT NULL,
  last_sync   INTEGER,
  revoked     INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS dirs (
  group_id    TEXT NOT NULL,
  dir         TEXT NOT NULL,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (group_id, dir)
);

CREATE TABLE IF NOT EXISTS files (
  group_id    TEXT NOT NULL,
  dir         TEXT NOT NULL,
  name        TEXT NOT NULL,
  body        BLOB NOT NULL,
  version     INTEGER NOT NULL DEFAULT 1,
  updated_at  INTEGER NOT NULL,
  PRIMARY KEY (group_id, dir, name)
);

CREATE INDEX IF NOT EXISTS idx_files_group ON files(group_id);
`

/**
 * 打开数据库并建表。
 * @param {string} path 文件路径，或 ':memory:'（测试用）
 */
export function openDatabase(path) {
  const db = new DatabaseSync(path)
  db.exec('PRAGMA journal_mode = WAL')
  db.exec('PRAGMA foreign_keys = ON')
  db.exec(SCHEMA)
  return db
}

/** 简单事务包装：出错回滚。 */
export function tx(db, fn) {
  db.exec('BEGIN IMMEDIATE')
  try {
    const result = fn()
    db.exec('COMMIT')
    return result
  } catch (error) {
    try {
      db.exec('ROLLBACK')
    } catch {
      // 回滚失败不掩盖原始错误
    }
    throw error
  }
}

// ---------------------------------------------------------------- 同步组

export function createGroup(db, { id, keyHash, now }) {
  db.prepare(
    'INSERT INTO sync_groups (id, key_hash, created_at) VALUES (?, ?, ?)',
  ).run(id, keyHash, now)
}

export function findGroupByKeyHash(db, keyHash) {
  return db
    .prepare('SELECT * FROM sync_groups WHERE key_hash = ? AND revoked = 0')
    .get(keyHash)
}

export function findGroupById(db, id) {
  return db.prepare('SELECT * FROM sync_groups WHERE id = ?').get(id)
}

export function listGroups(db) {
  return db
    .prepare(
      `SELECT id, created_at, last_sync, revoked,
              (SELECT COUNT(*) FROM files f WHERE f.group_id = g.id) AS file_count
         FROM sync_groups g ORDER BY created_at DESC`,
    )
    .all()
}

export function revokeGroup(db, id) {
  const result = db.prepare('UPDATE sync_groups SET revoked = 1 WHERE id = ?').run(id)
  return result.changes > 0
}

export function deleteGroup(db, id) {
  return tx(db, () => {
    db.prepare('DELETE FROM files WHERE group_id = ?').run(id)
    db.prepare('DELETE FROM dirs WHERE group_id = ?').run(id)
    const result = db.prepare('DELETE FROM sync_groups WHERE id = ?').run(id)
    return result.changes > 0
  })
}

export function touchGroup(db, id, now) {
  db.prepare('UPDATE sync_groups SET last_sync = ? WHERE id = ?').run(now, id)
}

// ---------------------------------------------------------------- 目录

export function hasDir(db, groupId, dir) {
  return !!db
    .prepare('SELECT 1 FROM dirs WHERE group_id = ? AND dir = ?')
    .get(groupId, dir)
}

/** 幂等创建目录；已存在返回 false。 */
export function ensureDir(db, groupId, dir, now) {
  if (hasDir(db, groupId, dir)) return false
  db.prepare('INSERT INTO dirs (group_id, dir, created_at) VALUES (?, ?, ?)').run(
    groupId,
    dir,
    now,
  )
  return true
}

// ---------------------------------------------------------------- 文件

export function readFile(db, groupId, dir, name) {
  const row = db
    .prepare(
      'SELECT body, version, updated_at FROM files WHERE group_id = ? AND dir = ? AND name = ?',
    )
    .get(groupId, dir, name)
  if (!row) return null
  return {
    // node:sqlite 返回 Uint8Array，转成 Buffer 便于当字符串读
    body: Buffer.from(row.body),
    version: row.version,
    updatedAt: row.updated_at,
  }
}

/**
 * 写入核心（**不自己开事务**）——供调用方把它和"读"放进同一个事务，
 * 避免两台设备同时同步时「读-合并-写」交错而丢更新。
 */
export function writeFileUnsafe(db, groupId, dir, name, body, now) {
  const existing = db
    .prepare('SELECT version FROM files WHERE group_id = ? AND dir = ? AND name = ?')
    .get(groupId, dir, name)
  const nextVersion = existing ? existing.version + 1 : 1
  if (existing) {
    db.prepare(
      'UPDATE files SET body = ?, version = ?, updated_at = ? WHERE group_id = ? AND dir = ? AND name = ?',
    ).run(body, nextVersion, now, groupId, dir, name)
  } else {
    db.prepare(
      'INSERT INTO files (group_id, dir, name, body, version, updated_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(groupId, dir, name, body, nextVersion, now)
  }
  ensureDir(db, groupId, dir, now)
  touchGroup(db, groupId, now)
  return nextVersion
}

/** 写入（覆盖）文件，自带事务。返回新版本号。 */
export function writeFile(db, groupId, dir, name, body, now) {
  return tx(db, () => writeFileUnsafe(db, groupId, dir, name, body, now))
}

export function listFiles(db, groupId, dir) {
  return db
    .prepare(
      'SELECT name, version, updated_at, LENGTH(body) AS size FROM files WHERE group_id = ? AND dir = ? ORDER BY name',
    )
    .all(groupId, dir)
}

// ---------------------------------------------------------------- 统计

export function stats(db) {
  const groups = db.prepare('SELECT COUNT(*) AS n FROM sync_groups WHERE revoked = 0').get()
  const files = db.prepare('SELECT COUNT(*) AS n FROM files').get()
  const bytes = db.prepare('SELECT COALESCE(SUM(LENGTH(body)), 0) AS n FROM files').get()
  return { groups: groups.n, files: files.n, bytes: bytes.n }
}
