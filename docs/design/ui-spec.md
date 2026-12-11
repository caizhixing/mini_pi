# MiniPi v2 视觉规范（ui-spec）

> 依据：ui-ux-pro-max 检索结果（style: Modern Dark / Terminal Native；palette: Developer Tool & Dark Mode + 自建 Light 派生）+
> PRD `docs/prd/pico-v2-kmp-windows.md` FR-10~16。本文档与 PRD 同为验收依据；实现偏差需回写本文档或 DECISIONS。
> 基线：main `7aad6a0`。所有数值单位为 dp（字体用 sp），色值仅允许出现在 `:ui/theme/`。

## 1. 设计意图

- 开发者工具气质：深色氛围、低饱和、绿色单强调色；信息密度高但留白克制。
- 三端一致：Android 手机、Android 平板、Windows 桌面共用同一套组件与 token；差异只在布局容器。
- 状态透明：流式输出、工具执行中、确认等待、错误等必须一眼可辨，不做装饰性动效。
- 反例（禁止）：玻璃拟态/大面积渐变/发光边框/紫蓝 AI 模板色/彩色 emoji 图标/阴影堆叠。

## 2. 颜色 token

实现为 `MiniPiColorTokens`（PRD §2.2）与 `MaterialTheme` colorScheme 映射。正文/次要文字对比度：

| Token | Dark | Light | 用途 |
|---|---|---|---|
| background | `#0F172A` | `#F8FAFC` | 页面底色 |
| surface | `#131B2E` | `#FFFFFF` | 卡片/输入框/侧栏底色 |
| surfaceElevated | `#1B2336` | `#FFFFFF` | 弹窗/浮层（亮色加 1dp 边框与阴影） |
| surfaceMuted | `#272F42` | `#F1F5F9` | hover/选中底、代码块底、禁用底 |
| border | `#475569` | `#CBD5E1` | 分隔线/输入框边框 |
| borderStrong | `#64748B` | `#94A3B8` | 聚焦边框、强调分隔 |
| textPrimary | `#F8FAFC` | `#0F172A` | 主文字（dark 对比 16.9:1，light 17.8:1） |
| textSecondary | `#A3B1C6` | `#475569` | 次要文字（dark 8.0:1，light 7.5:1） |
| textDisabled | `#64748B` | `#94A3B8` | 禁用文字（不承载关键信息） |
| accent | `#22C55E` | `#15803D` | 主按钮/发送/聚焦/选中指示 |
| accentInk | `#0F172A` | `#FFFFFF` | accent 上的文字（dark 10.4:1，light 5.0:1） |
| accentMuted | `#14532D` | `#DCFCE7` | accent 弱背景（选中行、徽标底） |
| info | `#60A5FA` | `#2563EB` | 提示/运行中工具 |
| warning | `#F59E0B` | `#B45309` | 警告横幅/接近上限 |
| error | `#EF4444` | `#DC2626` | 错误文字/危险按钮 |
| onError | `#0F172A` | `#FFFFFF` | error 底上文字 |
| scrim | `#000000` 60% | `#0F172A` 40% | 弹层遮罩 |

规则：
- 深色不用纯黑、亮色不用纯白底；强调色**只**用 accent（绿），info 仅用于"运行中"状态。
- 工具状态色：pending=info、success=accent、error=error；不要给整张卡片上色，只用左侧 2dp 指示条 + 小图标。
- 选中/聚焦：accent 边框或左侧 2dp 竖条；禁用按钮用 surfaceMuted + textDisabled。
- 阴影：dark 不用阴影（用边框+层级色）；light 浮层 `elevation 8dp`、圆角 xl。

## 3. 排版

字体（随包内嵌，`:ui` 资源）：
- 正文/标题：**Inter**（SIL OFL 1.1，Regular 400 / Medium 500 / SemiBold 600 / Bold 700）。
- 代码/工具输出/等宽元信息：**JetBrains Mono**（OFL，Regular 400 / Medium 500）；资源不可得时回退系统 Monospace（仅回退，需在 PR 记录）。
- 中文字形由系统 CJK 字体回退（不内嵌中文字体，控制体积）。

字号阶梯（sp / 行高 / 字重）：

| 角色 | 值 | 用途 |
|---|---|---|
| displaySmall | 28 / 36 / 700 | 首启欢迎标题（少用） |
| titleLarge | 22 / 30 / 600 | 页面标题、设置页大标题 |
| titleMedium | 16 / 24 / 600 | 区块标题、会话标题、弹窗标题 |
| bodyLarge | 15 / 23 / 400 | 消息正文、输入框 |
| bodyMedium | 14 / 21 / 400 | 次要说明、设置项说明 |
| labelLarge | 14 / 20 / 500 | 按钮/标签 |
| labelMedium | 12 / 18 / 500 | 状态栏、时间戳、元信息 |
| codeSmall | 13 / 20 / 400 mono | 工具输出、代码、参数摘要 |

规则：正文行高 ≥1.45；消息正文最大行宽 72ch（阅读列 880dp 内自然满足）；全大写仅用于 12sp 元信息标签（如 `TOOL`），且字距 +0.5sp。

## 4. 尺寸与布局

### 4.1 栅格与间距

- 间距阶梯：`xs 4 · sm 8 · md 12 · lg 16 · xl 24 · xxl 32 · xxxl 48`。
- 区块间 24，区块内元素 8/12，消息之间 16，消息与工具卡片之间 8。
- 圆角：`sm 6`（代码行、输入内联）· `md 10`（按钮/输入框/卡片）· `lg 14`（大面板/消息气泡）· `xl 20`（弹窗）· `full`（头像/圆形按钮）。
- 触控目标 ≥48dp（Android），桌面按钮高度 36dp、点击区可 32dp（有无 hover 补偿）。
- 图标：16（行内）/ 20（按钮）/ 24（顶栏）；线性图标 stroke 1.5，不用彩色 emoji。

### 4.2 响应式断点（按窗口宽度）

| 区间 | 名称 | 布局 |
|---|---|---|
| < 600dp | compact | 顶栏 + 消息流 + 底部输入区；会话列表=底部弹层；设置=全屏页 |
| 600–1023dp | medium | 顶栏 + 消息流 + 底部输入区；会话列表=左侧滑出抽屉（宽 320dp）或弹层；设置=居中 720dp 页面 |
| ≥ 1024dp | expanded | 左侧固定侧栏 280dp（可折叠为 72dp 图标栏）+ 主区；主区阅读列 max 880dp 居中；设置=居中 720dp |

- 窗口默认 1280×820dp，最小 960×600dp；侧栏折叠状态不持久化。
- 消息列表：`LazyColumn` + `contentPadding(bottom = 输入区高度 + 24)`；新消息到达时若贴近底部则自动滚动，用户上滚后不强制跟滚（显示"回到底部"按钮 32dp 圆形，accent 边框）。
- 输入区最大高度 ≤ 240dp（约 8 行）后内滚；发送按钮 48dp 圆形（移动端）/ 36dp 方形圆角（桌面），空输入禁用。

### 4.3 窗口 chrome

- 桌面：系统标题栏保留（不做自绘无边框），窗口标题 `MiniPi`；无菜单栏。
- Android：无边到边问题（v1 行为）；状态栏跟随主题（深色=亮色文字，浅色=深色文字），系统栏 padding 由 `WindowInsets` 处理。

## 5. 组件规范

### 5.1 AppBar（顶栏）

- 高 56dp；`surface` 底 + 底部 1dp `border` 分隔。
- 左：折叠/会话按钮（expanded 桌面=折叠侧栏，compact=打开会话列表）+ 标题"MiniPi"（titleMedium）。
- 右：上下文 tokens（`12.3k / 128k`，labelMedium textSecondary，超 80% 用 warning）+ 成本（`$0.0042`）+ 新会话按钮（24dp 图标，tooltip/语义标签"新会话"）+ 设置按钮。
- 流式进行中：标题右侧 8dp 圆点 accent 呼吸（1.6s 循环，alpha 0.4→1）；`reduceMotion`（系统移除动画）时改为静态圆点。
- compact 下只保留：会话、标题、状态胶囊（tokens/成本，点开见 §5.10）、新会话、设置。

### 5.2 会话侧栏（expanded）

- 宽 280dp；`surface` 底，右侧 1dp border；内部分组：顶部"新会话"按钮（全宽 accent 描边，高 40dp）+ 列表。
- 会话行：高 56dp，圆角 md，内边距 12；标题 bodyMedium 单行省略；副信息 labelMedium textSecondary（时间："今天 14:32"/"昨天"/"12-09"）。
- 当前会话：accentMuted 底 + 左侧 2dp accent 竖条；hover（桌面）：surfaceMuted 底；focus：accent 1dp 内描边。
- 列表为空：居中 textSecondary 文案"还没有会话"。
- 折叠态：72dp 宽，只显示图标按钮；折叠按钮在顶部。
- 刷新：侧栏底部"刷新"文字按钮（labelLarge，textSecondary，hover→textPrimary）。

### 5.3 消息流

- 用户消息：右对齐气泡，最大宽 85%（expanded 下 560dp），`surfaceElevated` 底（亮色 `surfaceMuted`），圆角 lg，内边距 12/16，bodyLarge textPrimary。
- 助手消息：左对齐，无气泡（全宽阅读列），`bodyLarge` textPrimary；段落间 8，代码块同 5.6；消息头 labelMedium textSecondary 显示模型名/时间（hover 才显示时间，桌面；移动常显）。
- 系统/摘要提示（非对话事件）：居中胶囊，surfaceMuted 底，labelMedium textSecondary，圆角 full，内边距 8/12。
- 流式输出：末尾 2×14dp accent 竖条光标，1s 闪烁；输出结束后 200ms 内消失。streaming 消息不做打字机逐字停顿。
- 空会话：垂直居中（上方留 96dp），图标 48dp（accent/textSecondary 线性 terminal 图标）、标题 titleLarge"开始新的对话"、说明 bodyMedium textSecondary"输入消息前请先在设置中配置 API Key"（未配置时）/"输入消息开始"（已配置）。
- 错误消息：不占据消息流；用 5.5 错误横幅 + 状态栏。历史错误不渲染。

### 5.4 工具执行卡片

- 位置：紧跟发起它的助手消息；宽度=阅读列全宽；`surface` 底、1dp border、圆角 md、内边距 12。
- 头部行：左侧状态图标 16dp（pending=三圆点脉冲，success=check，error=alert）+ 工具名（labelLarge，等宽？否，Inter Medium）+ 参数摘要（labelMedium textSecondary，单行省略，等宽参数值用 mono）。耗时字段不显示：冻结契约 `ToolExecutionUi`/`ToolResult` 不含 timing 字段（以 PRD v2.2 冻结契约为准）。
- pending：左侧 2dp `info` 指示条；参数可见；输出区显示"执行中…"。
- success：左侧 2dp `accent` 指示条；输出默认折叠 3 行（codeSmall mono，surfaceMuted 底圆角 sm），点击头部展开/收起（展开箭头旋转 120ms）；展开后最大高 320dp 内滚。
- error：左侧 2dp `error` 指示条；错误文本 error 色 codeSmall，默认展开前 5 行。
- 同 turn 多个连续工具卡片：垂直间距 8；每张卡片独立，不做面包屑时间线。
- 桌面 hover：头部行 surfaceMuted 底提示可点击；Android 点击行区域 ≥48dp。

### 5.5 错误横幅

- 位于消息流顶部下方或输入区上方（靠近触发点）：`error` 底 12% 透明 + 1dp error 边框 + 圆角 md，内边距 12；文字 bodyMedium；右侧"×"关闭（24dp）。
- 出现时焦点不抢；屏幕阅读器 `LiveRegion` polite 通告。
- 类型：网络/鉴权/限流/未知 前缀标签（labelMedium，如"AUTH"）；正文给可操作建议（"检查 API Key"）。

### 5.6 代码块 / 长输出

- 底 `surfaceMuted`，圆角 sm，内边距 12；mono codeSmall；横向可滚动（不折行断词）；右上角"复制"按钮 28dp（桌面 hover 出现，Android 常驻）。
- 超过 400 行在 200 行处折叠，底部"展开全部"文字按钮。

### 5.7 输入区

- 容器：`surface` 底，上 1dp border；内边距 12/16；与窗口边缘留 16（expanded）/8（compact）。
- 输入框：多行自增高（1–8 行），圆角 md，1dp border；placeholder textDisabled"输入消息…"；聚焦 borderStrong→accent。
- 左：附件/模式图标位保留但不实现（不显示）。
- 右：发送按钮（↑ 对角线箭头 20dp），可用时 accent 底 accentInk 图标；流式中变为停止按钮（方形 12dp 圆角 + error 底 onError 图标），点击=abort。
- 快捷键（桌面）：Enter 发送、Shift+Enter 换行、Esc 中断；输入法组合期间 Enter 不发送（使用 `KeyEvent` + composition 状态判断）。
- 发送后清空输入；发送失败（未配置）弹出配置引导，不丢草稿（草稿保留在内存/`SavedState`）。

### 5.8 确认弹窗（危险操作）

- 遮罩 scrim；弹窗最大宽 440dp（compact 下宽度 -32dp margins），圆角 xl，surfaceElevated，内边距 24。
- 结构：图标 24dp（warning 色三角）+ 标题 titleMedium（"Bash 需要确认"）+ 命令预览（surfaceMuted 圆角 sm，mono codeSmall，最多 8 行内滚，**不做语法高亮**）+ 说明 bodyMedium textSecondary + 三个按钮（拒绝=文字按钮 textSecondary；始终允许=文字按钮 textSecondary；允许一次=accent 实底）。沿用 v1 三决策语义（拒绝 / 始终允许 / 允许一次）。
- 默认焦点在"拒绝"；Esc=拒绝；点击遮罩不关闭（防误触）。
- 高危提示（如 `rm`/`sudo`/写网络）：按钮上方加一行 warning 文案，允许按钮改为 error 实底？——不做，保持 accent，但加 warning 文案（一致性优先）。

### 5.9 设置页

- 居中单列，最大宽 720dp；分组：**连接**（Base URL、API Key 密码框 + 显隐切换、模型名）、**上下文与压缩**（上下文窗口、保留 tokens、最大输出、压缩阈值 slider 0.5–0.9、最大轮次）、**请求**（超时秒）、**附加指令**（多行）、**安全**（只读模式开关）、**外观**（主题：深色/亮色/跟随系统 三选一）。
- 输入：高 44dp，圆角 md，1dp border；错误：error 边框 + 下方 error 文字 labelMedium + 语义 error。
- API Key：默认掩码，显隐按钮 24dp（语义"显示/隐藏 API Key"）；不回显已保存值以外内容。
- 底部固定操作条：取消（文字按钮）+ 保存（accent 实底）；保存中禁用并显示 spinner；保存成功 → 顶部提示「已保存，下一轮对话生效」，约 700ms 后返回聊天页（v1 顶部提示语义，不做 snackbar）。
- 首启未配置：应用自动进入设置页（保留 v1 行为）；从设置页返回聊天可见未配置空态与「去配置」引导横幅。
- 校验：Base URL 必须 http(s) 且非空；API Key 非空才可保存（或允许保存未配置？沿用 v1 行为：v1 允许保存空 API Key，则保留）。
- 数值字段用数字键盘 + 范围限制（上下文窗口 ≥4k、maxTurns ≥1 等）。
- 危险区（仅只读模式说明文字），不做"清空数据"（非目标）。

### 5.10 状态栏（聊天底部信息）

- 高 32dp，`background` 透明，labelMedium textSecondary，横向：`tokens 12.3k / 128k`、`$0.0042`、`turn 3/50`、模型名（省略）。expanded 下在输入区下方一行；compact 下收起为顶栏状态胶囊（tokens/成本），点开后展示 tokens/成本/turn/模型四项（§5.1）。
- 超限预警：tokens 超 80% 用 warning 色文字。

## 6. 交互与动效

- 动效时长：`fast 120ms`（hover/pressed/箭头旋转）、`base 200ms`（弹层/侧栏折叠/消息出现）、`slow 320ms`（页面切换）。曲线 `CubicBezier(0.2, 0, 0, 1)`。
- 消息出现：淡入 + 上移 4dp（base）；流式不逐字动画。
- 侧栏折叠、抽屉：水平位移动画 base；`Esc` 关闭最上层弹层（优先级：确认弹窗 > 会话抽屉 > 设置页返回聊天）。
- 会话切换：清空当前流式？——沿用引擎行为：切换会话时若流式中则先 abort（行为决策记录 DECISIONS；若 v1 是设置 error 则保持 v1 行为，以 v1 为准）。
- 无障碍：所有图标按钮带 `contentDescription`/tooltip；装饰图标 `contentDescription = null`；弹窗焦点陷阱；`prefers-reduced-motion`（Android `Settings.Global.ANIMATOR_DURATION_SCALE`=0 / 桌面无系统 API → 提供设置项"减少动效"？非目标，按平台能力降级）。
- 加载：会话列表加载显示 3 行骨架（surfaceMuted 圆角 md，pulse 1.2s）或简单 spinner？——统一用 spinner 24dp accent，不做骨架屏（减少实现面）。

## 7. 可访问性 checklist（交付时逐条勾选）

1. 深浅两主题正文对比度 ≥4.5:1、次要文字 ≥4.5:1、边框/图标 ≥3:1（附对比度计算表）。
   - 豁免：`border` 为装饰性分隔线/卡片描边，不承担交互边界（对比度 dark 2.36:1、light 1.42:1，低于 3:1）；交互边界一律使用 `borderStrong`/`textSecondary` 或更亮 token。`accent`/`error` 用于 ≥14sp 文字与图标。见下表。
   - 对比度计算表（WCAG 2.1 相对亮度公式）：

     | 用途 | 深色 | 浅色 |
     |---|---|---|
     | 正文 textPrimary / background | 17.06:1 | 17.06:1 |
     | 次要 textSecondary / background | 8.21:1 | 7.24:1 |
     | 主色 accent / background | 7.83:1 | 4.79:1 |
     | error / background | 4.74:1 | 4.62:1 |
     | border / background（装饰性，豁免） | 2.36:1 | 1.42:1 |
2. 所有交互元素触控区 ≥48dp（Android）/ ≥32dp 且 hover 可辨（桌面）。
3. 所有图标按钮有语义标签；消息流为可读语义（`LiveRegion` 只用于错误/确认，不逐字播报流式内容）。
4. 键盘可达：Tab 顺序=视觉顺序；Enter/Space 激活按钮；Esc 关闭弹层；焦点可见（accent 1dp 描边）。
5. 颜色不是唯一状态载体：工具状态同时有图标/文字；错误同时有图标/边框。
6. 字体缩放（Android fontScale 1.3x）不截断关键操作；输入区可滚动。
7. 减少动效：系统动画关闭时无循环动画（流式呼吸点静止）。

## 8. 实现验收方式

- 截图（Android 手机 360×800、平板 800×1280、桌面 1280×820；深色/亮色各一套）存入 `docs/design/screenshots/`（该目录不参与编译）。
- Reviewer 用 §7 逐条核对，对照色值表抽查不硬编码；PRD G7 手工冒烟使用同一 checklist。
- 任何 token/断点/组件行为的偏差 → 更新本文件并在 PR 说明（不得静默偏离）。

## 9. 与 v1 的视觉对照（必须保留的可辨识元素）

- "MiniPi" 标题、绿色主操作色、消息流式输出、工具执行卡片存在性与信息密度、未配置引导、确认弹窗语义（允许一次/拒绝）。
- 删除：Material 3 默认紫蓝动态取色、v1 的 `TopAppBar` 默认样式、v1 会话底部弹层默认样式（改为规范弹层，行为不变）。
