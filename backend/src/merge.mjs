/**
 * 同步合并（P1：保守合并，无删除传播）。
 *
 * 为什么是「保守」：客户端 PUT 的是**完整本地状态**，且 payload 里没有"删除"这个事实
 * （见 SyncPayload.kt 注释）。如果服务端把"本次没出现的记录"当删除处理，
 * 会误删另一台设备刚加的书签。
 *
 * 所以 P1 只做并集：
 * - folders     : 按 id 并集；同 id 以 incoming 的 name/position 为准
 * - bookmarks   : 按 url 并集；同 url 以 exportedAt 较新的一方为准
 * - siteSettings: 按 host 覆盖
 * - adblock     : 并集
 * - prefs       : 以 exportedAt 较新的一方为准
 *
 * 局限（如实记录）：删除不会跨设备传播——与现状（直接用 WebDAV）行为一致，不会更差。
 * 真正的删除传播需要 payload 带墓碑（deletedAt），那是 P4。
 */

/** 确定性排序：先 position，再 createdAt，最后按主键，保证输出稳定不抖动。 */
function sortFolders(folders) {
  return [...folders].sort(
    (a, b) => a.position - b.position || a.createdAt - b.createdAt || a.id.localeCompare(b.id),
  )
}

function sortBookmarks(bookmarks) {
  return [...bookmarks].sort(
    (a, b) => a.position - b.position || a.createdAt - b.createdAt || a.url.localeCompare(b.url),
  )
}

/**
 * @param {object|null} base     服务端已存的合并结果（首次为 null）
 * @param {object} incoming      客户端刚 PUT 上来的载荷
 * @returns {object} 合并结果
 */
export function mergePayloads(base, incoming) {
  if (!base) return normalize(incoming)

  const baseNewer = (base.exportedAt ?? 0) > (incoming.exportedAt ?? 0)

  // ---- folders：并集；同 id 以 incoming 为准
  const folderMap = new Map()
  for (const folder of base.folders ?? []) folderMap.set(folder.id, folder)
  for (const folder of incoming.folders ?? []) folderMap.set(folder.id, folder)

  // ---- bookmarks：并集；同 url 以较新的一方为准
  const bookmarkMap = new Map()
  for (const item of base.bookmarks ?? []) bookmarkMap.set(item.url, item)
  for (const item of incoming.bookmarks ?? []) {
    const existing = bookmarkMap.get(item.url)
    if (!existing) {
      bookmarkMap.set(item.url, item)
      continue
    }
    // 同 URL：新导出的一方覆盖旧导出的一方
    bookmarkMap.set(item.url, baseNewer ? existing : item)
  }

  // ---- siteSettings：按 host 覆盖（两个方向都保留对方独有的 host）
  const siteSettings = { ...(base.siteSettings ?? {}) }
  const incomingSites = incoming.siteSettings ?? {}
  for (const [host, value] of Object.entries(incomingSites)) {
    siteSettings[host] = baseNewer ? (siteSettings[host] ?? value) : value
  }

  // ---- adblock：并集
  const adblock = Array.from(new Set([...(base.adblock ?? []), ...(incoming.adblock ?? [])]))

  // ---- prefs：以较新一方为准
  const prefs = { ...(base.prefs ?? {}), ...(incoming.prefs ?? {}) }
  if (baseNewer) {
    Object.assign(prefs, base.prefs ?? {})
    for (const [key, value] of Object.entries(incoming.prefs ?? {})) {
      // 新字段仍然补进来（对方可能引入了新 key）
      if (!(key in (base.prefs ?? {}))) prefs[key] = value
    }
  }

  return normalize({
    schema: Math.max(base.schema ?? 0, incoming.schema ?? 0),
    // exportedAt 取较大值：表示这份合并结果至少反映到那一刻的状态
    exportedAt: Math.max(base.exportedAt ?? 0, incoming.exportedAt ?? 0),
    // device 记录「最后推动合并的设备」，纯展示用
    device: baseNewer ? base.device : incoming.device,
    folders: [...folderMap.values()],
    bookmarks: [...bookmarkMap.values()],
    siteSettings,
    adblock: adblock.sort(),
    prefs,
  })
}

/** 归一化：去重 + 稳定排序。 */
function normalize(payload) {
  const folderIds = new Set((payload.folders ?? []).map((f) => f.id))
  const bookmarkUrls = new Set()

  const folders = []
  for (const folder of payload.folders ?? []) {
    if (folders.some((f) => f.id === folder.id)) continue
    folders.push(folder)
  }

  const bookmarks = []
  for (const item of payload.bookmarks ?? []) {
    if (bookmarkUrls.has(item.url)) continue
    bookmarkUrls.add(item.url)
    bookmarks.push({
      ...item,
      // 文件夹不存在的引用置空，避免客户端导入时外键失败
      folderId: item.folderId && folderIds.has(item.folderId) ? item.folderId : null,
    })
  }

  return {
    schema: payload.schema ?? 2,
    exportedAt: payload.exportedAt ?? 0,
    device: payload.device ?? '',
    folders: sortFolders(folders),
    bookmarks: sortBookmarks(bookmarks),
    siteSettings: payload.siteSettings ?? {},
    adblock: [...new Set(payload.adblock ?? [])].sort(),
    prefs: payload.prefs ?? {},
  }
}
