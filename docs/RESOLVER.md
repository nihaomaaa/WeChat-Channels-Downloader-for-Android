# 双解析方式与 V2.2 原画质协议说明

应用内置两种纯手机端独立解析路线，均无需自建服务器、无需电脑伴侣端、无需 Root 或 LSPosed：
1. **下载网站（`https://sph.miuistore.com/`）**：免登录默认入口；启动时通过 `WebsiteProbe` 自动探测可用性（5 秒上限、60 秒防抖），不可用时临时回退至腾讯元宝且不覆盖用户偏好。
2. **腾讯元宝直连（推荐）**：通过应用内官方网页登录保存本机元宝会话，直连腾讯接口解析视频号链接并支持直接获取上传者原画（含 1080p HDR 500MB+ 大文件）。

## V2.2 原画质解析根因与修复（`TencentStreamSpecs.kt`）

### 为什么旧版元宝只能解析出 ~27 MB？
- 已登录元宝后，通过 `POST https://yuanbao.tencent.com/api/weixin/get_parse_result` 获取 `playable_url`（`token` + `eid`），再请求 `POST https://channels.weixin.qq.com/finder-preview/api/feed/get_feed_info`（或辅以 `POST https://yuanbao.tencent.com/api/findergetobjecturl`），返回的腾讯 CDN 地址同时携带 `X-snsvideoflag=xWT113` 以及带签名的 `basedata` protobuf 参数，其中 **`field 1 = 3`**、`field 2 = "xWT113"`。
- V2.1 仅移除了 `X-snsvideoflag`，但原样保留了 `basedata` 中的 `field 1 = 3`，导致腾讯 CDN 仍返回约 `27.05 MB`（`28,365,225` B）的压缩转码流；而完全删除 `basedata` 参数时 CDN 会直接返回 HTTP 400。

### V2.2 修复方案
1. **`patchBasedata` 原画重写**：移除 `X-snsvideoflag`，并将 `basedata` protobuf 中的 `field 1` 从 `3` 安全改写为 `2`（完整保留 `f8` 签名、`f9` 过期时间以及 URL 中的 `sign` 参数）。改写后腾讯 CDN 直接返回未加密的上传者原画流（实测示例视频 `https://weixin.qq.com/sph/ARyjADOr6H` 从 `27.1 MB` 解锁至 **`539.59 MB`** 1080p HLG HDR 原画）。
2. **多锚点并行探针与 `findergetobjecturl`**：同步探测 `videoUrl`、`h265VideoInfo`、`h264VideoInfo`、`findergetobjecturl` 以及 `basedata` 内全部候选规格，通过 `Range: bytes=0-15` 获取真实体积并验证 MP4 `ftyp` 头，按体积降序去重，默认选中最高原画。
3. **`xA2` 音频体积碰撞防护**：在 `field 1 = 2` 场景下，部分视频的 `xA2` 探针会返回完整原画视频流而非纯音频；新增体积阈值防护（`sizeBytes < smallestVideoSize / 2`），避免将大视频误标为“纯音频”，自动回退至本地无损 AAC → M4A 音轨提取。
4. **纯 Kotlin `WxIsaac64` 解密与 `prefixId` 隔离**：实现与标准向量逐比特一致的 `Isaac64Cipher`（前 131,072 字节流式异或，支持任意偏移断点续传），并在 `VideoOption` / `ResolvedVideoCache` / `DownloadEngine` 中按选项隔离 `prefixId`，防止链接过期重解析时混淆不同画质的掩码。

## 隐私与安全边界

- 腾讯元宝 Cookie 通过显式白名单（`ALLOWED_YUANBAO_COOKIE_URLS`）严格限制仅发送给 `yuanbao.tencent.com` 接口，绝不发送给 `channels.weixin.qq.com`、`sph.miuistore.com` 或视频 CDN，也不写入日志。
- `MiuiSiteClient` 仅在临时同源 HTTPS WebView 中加载公开页面脚本，不复制第三方签名算法、不暴露原生 JS 桥、禁用文件访问与第三方 Cookie。
- 所有下载记录、缓存与登录态仅保留在本机沙盒内，无任何作者后台服务器。
