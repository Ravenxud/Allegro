# Allegro 配套后端（Node.js）设计

> 状态：**P1 已实现**（`backend/`，35 个测试全通过）；P2–P4 仍为设计
> 依据：客户端源码实证（`sync/`、`update/`、`adblock/`）
> 两个关键结论：
> 1. **不需要新造协议** —— 后端演一个 4 动词的 WebDAV 门面，同步**零客户端改动**
> 2. **不需要账号体系** —— 用同步密钥（Pairing Key），符合 `AGENTS.md` §7「不加账号系统」

---

## 0. 结论先行

| 价值 | 解决什么 | 客户端改动 |
|---|---|---|
| **① 托管同步**（WebDAV 门面） | 用户不必自己搭坚果云/Nextcloud | **零改动**（只填服务器地址 + 密钥）|
| **② 更新分发** | GitHub API 国内常不可达；`/releases/latest` 跳过 prerelease | 小改（base URL 可配）|
| **③ 广告规则聚合** | EasyList 直连慢；4 组规则客户端各自下载解析 | 小改（规则源可配）|

设计纪律：**复用客户端已实现的协议，不定义新协议**。一期零客户端改动即可验证价值。

---

## 1. 为什么需要后端（客户端实证）

### 1.1 同步要求用户自备 WebDAV

`sync/WebDavConfig.kt:12`：

```kotlin
data class WebDavConfig(
    val baseUrl: String, val user: String, val password: String,
    val directory: String = "Allegro", val fileName: String = "allegro-sync.json",
)
```

普通用户要么有坚果云账号，要么会搭 Nextcloud。**这是同步功能最大的使用门槛。**

### 1.2 同步没有版本与冲突处理

`sync/WebDavClient.kt:56` 的 `upload()` 是无条件 PUT 覆盖；
`sync/SyncRepository.kt:150` 的 `applyPayload()` 是加法式合并（按 url 覆盖书签），**不处理删除**。

后果：
- 设备 A 删掉的标签不会在设备 B 消失
- 谁最后上传谁覆盖，无冲突提示

### 1.3 更新直连 GitHub 且 host 写死

`update/UpdateRepository.kt:68`：

```kotlin
URL("https://api.github.com/repos/$repository/releases?per_page=30")
```

`repository` 可在设置改（`data/SettingsRepository.kt:116`），但 **host 写死**，国内常超时。

### 1.4 广告规则 4 组源、8 个 URL、客户端各自下载解析

`adblock/AdBlockRepository.kt:29-55` 硬编码 EasyList China / EasyList / EasyPrivacy / cjxlist
各两个镜像。每次更新下 4 个文件并在设备上解析。

---

## 2. 关键决策一：WebDAV 门面（Facade）

### 2.1 客户端实际只用 4 个动词

`sync/WebDavClient.kt` 全文只有 `PROPFIND` / `MKCOL` / `PUT` / `GET`，语义明确：

| 动词 | 客户端期望 | 位置 |
|---|---|---|
| `PROPFIND` + `Depth: 0` | 2xx 存在；401/403 认证失败；404 目录不存在 | `:24` |
| `MKCOL` | 2xx / **405 / 301 / 409 均视为已存在** | `:42` |
| `PUT`（JSON body）| 2xx 成功；507 空间不足 | `:56` |
| `GET` | 2xx 返回字节；**404 = 首次同步（正常）** | `:72` |
| 认证 | `Authorization: Basic base64(user:password)` | `:86` |

**实现这 4 个动词，Allegro 就能把我们的服务器当 WebDAV 用，客户端一行不改。**

### 2.2 为什么不新造 REST API

新 REST 要改客户端（新客户端类、配置模型、错误处理），收益不增——服务端内部随便做版本管理，
门面只负责协议翻译。要做深度整合（真三方合并/增量）再走 v2，见 §11。

---

## 3. 关键决策二：同步密钥（无账号）

### 3.1 为什么不用账号

项目 `AGENTS.md` §7 明确：**不做「不加账号系统」**。而且邮箱+密码会带来：
注册、找回、验证、隐私合规、密码泄露风险——对"同步书签"这件事全是负担。

### 3.2 同步密钥模型

```
同步组（Sync Group）= 一把高熵密钥
   密钥：32 字节随机，base64url 编码，共 43 字符
          例：k7Qm2xR9fLp4vN8sT1wY6zB3cD5eH0jA2nM4oP7rS9u
```

- **无注册**：服务端首启生成，或用户在 Web 界面点"新建同步组"拿到一串密钥
- **无邮箱、无密码、无个人信息**——服务端只知道"存在某个密钥哈希"
- **多设备接入**：其他设备填同一把密钥即可（手动输入或扫码）
- **吊销**：删除该同步组（其所有设备立即失效）

客户端侧完全不需要改：把密钥填进 WebDAV 的 **password** 字段即可：

```kotlin
WebDavConfig(
    baseUrl  = "https://sync.example.com/dav/",
    user     = "allegro",      // 固定占位，服务端不校验
    password = "k7Qm2xR9...",   // ← 同步密钥
)
```

服务端从 Basic 头取出 password，`sha256` 后查同步组。**天然兼容现有客户端。**

### 3.3 安全边界（诚实说明）

| 项 | 说明 |
|---|---|
| 密钥即凭证 | 拿到密钥就能读写该组数据（类似共享文件夹密码）|
| 泄露风险 | 无邮箱可找回，泄露只能由用户"新建组 + 重新配置" |
| 强度 | 32 字节随机，暴力破解不可行；限流在服务端 |
| 升级路径 | 若将来需要真账号，加一层可选 OAuth 包住密钥即可，不影响门面 |

---

## 4. 技术栈（实现后修正）

**实际实现是零依赖**——只用 Node 标准库，不需要 `npm install`，没有原生编译：

| 层 | 实际选型 | 为什么不是原计划 |
|---|---|---|
| 运行时 | **Node.js 24**（需要 ≥22.5）| — |
| HTTP | **`node:http`** | 原计划 Fastify；但只有 4 个 WebDAV 动词 + 5 个管理端点，手写路由更可控，且零依赖意味着部署不会挂在 npm 上 |
| 存储 | **`node:sqlite`（内置）** | 原计划 better-sqlite3；内置模块免去原生编译，容器镜像更小 |
| 校验 | **手写归一化**（`payload.mjs`）| 原计划 JSON Schema；实际需要"宽容解析 + 失败透传"，手写更直接 |
| 日志 | **手写结构化日志**（一行一个 JSON）| 原计划 pino；几十行就够，且能严格保证不打印密钥 |
| 反向代理 | **Caddy** | 不变 |

**取舍理由**：这个后端要长期无维护地跑在一台小 VPS 上。
零依赖 = 没有 `npm audit`、没有依赖失效、没有原生模块跟 Node 版本打架。
代价是失去 Fastify 的生态（schema、插件），但本服务只有 ~700 行，不值得。

## 5. 接口设计

### 5.1 WebDAV 门面（一期，零客户端改动）

```
PROPFIND /dav/:dir/        → 207/200 存在；401；404
MKCOL    /dav/:dir/        → 201；405 已存在
PUT      /dav/:dir/:file   → 201/204
GET      /dav/:dir/:file   → 200 + JSON；404
```

认证：`Authorization: Basic base64("allegro:" + syncKey)`

路径映射到存储：`(group_id, dir, file)` 唯一。

```http
PUT /dav/Allegro/allegro-sync.json
Authorization: Basic YWxsZWdybzpLN1FtMng...
Content-Type: application/json; charset=utf-8

{"schema":1,"exportedAt":1764...,"device":"Pixel 8","folders":[...],"bookmarks":[...]}

→ HTTP/1.1 204 No Content
  ETag: "v42"
```

服务端在 PUT 时做合并（§7），GET 返回合并后的内容。

### 5.2 建组/管理（最小）

```
POST /admin/groups              → {"key":"k7Qm2xR9..."}  （仅本机/管理口令保护）
GET  /healthz                   → {"ok":true}
```

不做 Web 注册页。密钥由管理员创建后线下交给用户（或后续加简单 Web 面板）。

### 5.3 更新分发（二期，客户端小改）

返回**与 GitHub Releases 同构**的 JSON，客户端只改 base URL：

```http
GET /v1/releases?per_page=30
→ 200
[
  {
    "tag_name": "v0.99.2-beta",
    "name": "Allegro 0.99.2-beta",
    "body": "取消菜单跳页下滑动画…",
    "prerelease": true,
    "draft": false,
    "assets": [
      { "name": "Allegro-0.99.2-beta-debug.apk",
        "browser_download_url": "https://dl.example.com/apk/...",
        "size": 12345678 }
    ]
  }
]
```

APK 走 `GET /dl/:file`（支持 Range 断点续传 + 缓存头）。

### 5.4 规则聚合（三期，客户端小改）

```http
GET /v1/filters/manifest
→ {"lists":[{"id":"easylistchina","url":"/v1/filters/easylistchina.txt","etag":"...","updatedAt":...}]}

GET /v1/filters/:id.txt
→ 200 text/plain; ETag: "..."
  （If-None-Match → 304，省流量）
```

服务端每 12h 拉上游 4 组规则 → 归一化 → 落库/落盘 → 对外稳定 URL。
可选：服务端合并成单文件，客户端只下一次。

---

## 6. 数据模型（SQLite）

**P1 实际只建 3 张表**（`backend/src/db.mjs`）：

```sql
CREATE TABLE sync_groups (
  id          TEXT PRIMARY KEY,
  key_hash    TEXT UNIQUE NOT NULL,      -- sha256(syncKey)，不存明文
  created_at  INTEGER NOT NULL,
  last_sync   INTEGER,
  revoked     INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE dirs (
  group_id    TEXT NOT NULL,
  dir         TEXT NOT NULL,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (group_id, dir)
);

CREATE TABLE files (
  group_id    TEXT NOT NULL,
  dir         TEXT NOT NULL,
  name        TEXT NOT NULL,
  body        BLOB NOT NULL,             -- 合并后的完整 payload
  version     INTEGER NOT NULL DEFAULT 1,-- 自增，作为 ETag
  updated_at  INTEGER NOT NULL,
  PRIMARY KEY (group_id, dir, name)
);
```

规范化表（`sync_bookmarks` / `sync_folders`）**推迟到 P4**：
P1 的合并直接在 payload JSON 上做（文件只有几十 KB，内存里合完全够），
只有引入墓碑做增量同步时才需要按记录存储。

`releases` 与 `filter_lists` 表属于 P2/P3，尚未建。

## 7. 同步合并算法

### 7.1 一期（无客户端改动）—— 保守合并

客户端 PUT 的是**完整本地状态**，服务端：

```
1. 解析 incoming payload
2. 读已有 payload（若有）
3. 合并：
   - folders     : 按 id 并集；同 id 以 incoming 的 name/position 为准
   - bookmarks   : 按 url 并集；同 url 以 exportedAt 较新方为准
   - siteSettings: 按 host 覆盖
   - adblockSites: 并集
   - prefs       : 以 exportedAt 较新方为准
4. 写入 files.body，version += 1，返回 ETag
```

**诚实说明局限**：客户端不发送"删除"事实，所以**删除无法跨设备传播**（与现状一致，不会更差）。
服务端不能擅自删除并集外的记录——那会误删另一台设备的书签。

### 7.2 二期（schema v2）—— 真三方合并

payload 增加 `updatedAt` / `deletedAt`，服务端按记录做 LWW，删除变成墓碑覆盖，
两侧都能正确传播。这是唯一真正解决"删了又回来"的方案。

---

## 8. 更新分发实现

```
定时任务（每 30 min）
  → fetch GitHub Releases（服务端网络条件好，可配代理）
  → upsert 到 releases 表
  → 可选：预先下载 APK 到本地磁盘

GET /v1/releases
  → 从表输出 GitHub 同构 JSON
  → 保留 prerelease 字段（客户端自己比版本号，见 ReleaseFeed.kt:26）
```

**不要实现 `/releases/latest` 语义**——客户端明确不用它（会跳过 prerelease）。

---

## 9. 安全

| 项 | 做法 |
|---|---|
| 传输 | 必须 HTTPS（Caddy 自动证书）+ HSTS |
| 密钥 | 32 字节随机；库里只存 `sha256` |
| 限流 | `@fastify/rate-limit`：门面 60/min/组；管理接口 5/min/IP |
| 请求体上限 | 同步文件 **8 MB**（正常几十 KB）；超限 413 |
| 路径穿越 | `dir`/`name` 只允许 `[A-Za-z0-9._-]`，拒绝 `..`、`/` |
| CORS | 默认关闭（原生客户端不需要）|
| 删除数据 | `DELETE /admin/groups/:id` 立即物理删除该组全部数据 |
| 日志 | 不记录密钥、不记录 payload 内容 |

---

## 10. 部署

```yaml
# docker-compose.yml
services:
  api:
    build: ./backend
    environment:
      - DATABASE_PATH=/data/allegro.db
      - ADMIN_TOKEN=${ADMIN_TOKEN}
      - GITHUB_TOKEN=${GITHUB_TOKEN}   # 更新分发，提高 API 限额
    volumes: ["./data:/data"]
    restart: unless-stopped
  caddy:
    image: caddy:2
    ports: ["80:80", "443:443"]
    volumes: ["./Caddyfile:/etc/caddy/Caddyfile", "caddy_data:/data"]
```

```
# Caddyfile
sync.example.com {
  reverse_proxy api:3000
  encode gzip
}
```

单机 1C1G 足够数百用户（同步是低频小文件）。

---

## 11. 分阶段落地

| 阶段 | 内容 | 客户端改动 | 验收 |
|---|---|---|---|
| **P1** | 同步密钥 + **WebDAV 门面 4 动词** + 保守合并 | **0 行** | 填地址+密钥即同步；两台设备互见书签 |
| **P2** | 更新分发（GitHub 镜像 + 同构 JSON + APK 下载）| 1 处 base URL 可配 | 断 GitHub 也能检查更新、收到 beta |
| **P3** | 规则聚合（4 组 + ETag + 可选合并）| 规则源可配 | 规则更新时间↓ 流量↓ |
| **P4** | schema v2 墓碑 + 真三方合并 | payload 增字段 | 删除能跨设备传播 |

**P1 是关键**：零客户端改动就能验证后端是否有价值。

---

## 12. 客户端需要改的点（精确位置）

| 阶段 | 文件 | 改动 |
|---|---|---|
| P1 | — | **无** |
| P2 | `update/UpdateRepository.kt:68` | host 改为读设置（新增 `update_base_url`）|
| P2 | `data/SettingsRepository.kt` | 增加 `updateBaseUrl()` getter/setter |
| P3 | `adblock/AdBlockRepository.kt:29-55` | 规则源可配（默认仍走原地址）|
| P4 | `sync/SyncPayload.kt` | `SyncedBookmark` 增 `updatedAt`/`deletedAt`，`schema` 升 2 |
| P4 | `sync/SyncRepository.kt:150` | `applyPayload` 处理墓碑 |

共同纪律：**每项都保持"默认退回现有行为"**——后端挂了或没配，就和今天完全一样。

---

## 13. 不做什么（明确边界）

- **不做账号体系**（`AGENTS.md` §7）：无邮箱、无密码、无注册，只有同步密钥
- **不做历史/下载同步**：客户端已明确排除（`SyncPayload.kt:27`），隐私与体量都不合适
- **不做端到端加密**（一期）：明文 JSON；若要做需客户端加密后 PUT（P4 之后）
- **不做多地域/水平扩展**：单机 SQLite 先跑；有真实压力再换 Postgres
- **不自己造 APK 分发协议**：保持 GitHub Releases JSON 同构
- **不做 Web 注册页**：密钥由管理员创建后线下交付

---

## 13.5 实现时的两个关键发现

### ① 目录必须"隐式存在"

原计划 PROPFIND 在目录不存在时返回 404（标准 WebDAV 行为）。
但客户端的 `testConnection()` 就是调 `check()` → PROPFIND，**新建组的第一次"测试连接"会直接失败**
（提示"目录不存在"），体验不对。

实现改为：**已认证的同步组，PROPFIND 一律 207**；MKCOL 幂等（首次 201，之后 405，客户端都当成功）。
标准 WebDAV 客户端（cadaver 等）也能正常工作。

### ② "读→合并→写"必须在一个事务里

最初实现先 `readFile` 再 `writeFile`（各自开事务）。两台设备同时点同步时会出现：
双方都读到旧基线 → 各自合并 → 后写者覆盖前者 → **丢更新**。

修法：把读、合并、写放进同一个 `BEGIN IMMEDIATE` 事务（`tx()`）。
已加回归测试 `并发 PUT 不丢更新`（8 台设备同时 PUT，断言 8 条书签全在）。

### ③ 载荷解析失败要透传，不能丢

若未来客户端升级 schema、或用户上传了非 JSON，
严格校验会导致"同步把数据搞坏"。实现选择**原样透传并记 warn 日志**：
这次不合并，但字节一字不改地存下去。同样有测试覆盖。

---

## 14. 一句话总结

后端不新造协议：**演一个 4 动词的 WebDAV 门面 + 一把同步密钥**，
Allegro 零改动就能用上托管同步；在此之上再补更新镜像与规则聚合。
这个顺序让后端从第一天就有真实用途，而不是先造一堆没人对接的 REST 接口。
