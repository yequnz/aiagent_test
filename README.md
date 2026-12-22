# aiagent_test（Java 版）

把 Python 版的「会查资料的对话助手」搬成 Spring Boot 工程：**大模型 + 工具调用 + 简单记忆 + 网页对话界面**。

## 快速开始

1. 密钥单独放在 `src/main/resources/application-local.yml`（已被 `.gitignore` 忽略），从模板复制一份再填：

```bash
cp src/main/resources/application-local.yml.example src/main/resources/application-local.yml
```

```yaml
# application-local.yml
ark:
  api-key: ark-你的Key
```

非敏感配置（模型、接口地址、提示词、轮数）都在 `application.yml` 的 `ark.*` 下，`spring.profiles.active: local` 已默认打开，启动自动读取。

2. 运行：

- IDEA 里直接跑 `AiagentApplication`
- 或命令行：

```bash
# 本机没装 mvn，用 IDEA 自带的
MVN="/Applications/IntelliJ IDEA CE.app/Contents/plugins/maven/lib/maven3/bin/mvn"
"$MVN" package -DskipTests
java -jar target/aiagent-test-1.0.0.jar
```

3. 打开 http://localhost:8080

## 三个对话框（同一套后端，用 mode 区分）

聊天区顶部有三个 Tab，前端每次请求多带一个 `mode` 字段，后端据此决定「给不给工具、读不读记忆」：

| mode | 名字 | 记忆 | 工具 | 特点 |
|---|---|---|---|---|
| `simple` | 简单对话 | ✗ | ✗ | 只有 system + 当前这句，每轮独立请求，用来对比「没有记忆会怎样」 |
| `memory` | 带记忆 | ✓ | ✗ | 本对话最近 10 轮 + 跨对话用户档案，但不查资料 |
| `hero` | 英雄查询（默认） | ✓ | ✓ | 完整 Agent：模型决定查什么 → 查 heroes.json → 再回答 |

`mode` 不传或传了不认识的值都会落到 `hero`，老的调用方式不受影响。地址栏支持 `?mode=simple` 直达某个模式。

## 记忆：两层，一份用户档案 + 每个对话一份上下文

```
data/memory/
├── _profile.json        用户档案（跨对话，只有一份）：称呼 / 所在地 / 喜好 / 职业 / 身份
└── {sessionId}.json     单个对话的上下文：最近 N 轮 turns + 超窗口压成的 notes
```

- **事实是跨对话的**：不管在哪个对话里说过「我喜欢吃西瓜」，之后新建对话问「我喜欢吃什么」照样答得出来
- **对话内容是本对话的**：换对话看不到上一段对话的逐轮记录，只有用户档案跟过去
- 老版本把事实存在各会话文件里，启动时会自动搬到 `_profile.json`（搬完清空原文件的 facts，不会重复存）
- 简单对话模式不读不写任何记忆（`simple` 就是对照基线）

## 新增对话

左侧「对话」卡片：`＋ 新建` 起一个新会话，点列表切换，行尾 `×` 删除（确认后连后端记忆文件一起删掉）。

- 一个对话 = 一个 `sessionId`（`web-{mode}-xxxx`），后端按 sessionId 存 `data/memory/{id}.json`
- 消息历史存在浏览器里（`lol-agent-msgs-{id}`），刷新页面、切走再切回都会恢复；标题取你的第一句提问（超过 14 字截断）
- 三种模式的对话列表各自独立（`lol-agent-convs-{mode}`），切模式会回到该模式上次聊的那个对话
- 删掉最后一个对话会自动补一个空对话，不会出现「没有对话可聊」的死状态
- 记忆卡上两个按钮：`清空` 只清当前对话的上下文，`忘记` 清跨对话的用户档案

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/chat` | `{sessionId, mode?, message}` → 回答 + 工具轨迹 + 当前记忆 + 生效的 mode |
| GET | `/api/heroes` | 直接查英雄，支持 `keyword/pos/tag/diff` |
| GET | `/api/heroes/{keyword}` | 按名字/称号/别名/英文名查 |
| GET | `/api/memory/{sessionId}` | 查该对话：`facts`（跨对话档案）+ `rounds/notes`（本对话） |
| POST | `/api/memory/{sessionId}/fact` | 手动记一条到用户档案：`?label=喜好&value=吃西瓜` |
| DELETE | `/api/memory/{sessionId}` | 只清这个对话的上下文，档案保留 |
| DELETE | `/api/memory/profile` | 忘记所有对话共用的用户档案 |
| GET | `/api/health` | 自检：Key、模型、英雄数量 |

## 代码结构

```
src/main/java/com/youme/aiagent/
├── AiagentApplication.java      入口
├── config/
│   └── ArkProperties.java       ark.* 配置（Key/模型/提示词/轮数），自动绑定 yml
├── controller/
│   ├── ChatController.java      /api/chat
│   ├── HeroController.java      /api/heroes
│   ├── MemoryController.java    /api/memory
│   ├── SystemController.java    /api/health
│   └── ApiExceptionHandler.java 统一异常出口
├── dto/                         消息、工具、英雄等数据结构 / ChatMode 三种对话模式
└── service/
    ├── ArkClient.java           方舟 OpenAI 兼容接口（JDK HttpClient）
    ├── ChatService.java         按 mode 分三条路：纯对话 / 带记忆 / Agent 主循环
    ├── ToolRegistry.java        工具声明 + 执行
    ├── HeroService.java         英雄检索、筛选、模糊建议
    └── MemoryService.java       用户档案（跨对话）+ 会话上下文（滚动/落盘）
src/main/resources/
├── application.yml              公共配置（模型、提示词等）
├── application-local.yml        私有配置（Key），不进仓库
├── application-local.yml.example 模板
├── heroes.json                  36 位英雄的预设资料
└── static/                      前端页面（index.html / app.js / style.css）
```

## 和 Python 版的对应关系

| Python | Java |
|---|---|
| `main.py` 工具调用 | `ChatService` + `ToolRegistry` |
| `lol_hero.py` 查询 | `HeroService` + `/api/heroes` |
| `memory.py` 记忆 | `MemoryService`（`data/memory/*.json`） |
| `check_ark.py` 自检 | `/api/health` |
| 命令行交互 | 网页对话界面 |

## 提示词里的「数据边界」

`application.yml` 的 `ark.system-prompt` 把「库里有什么 / 没有什么」写死了，解决的是「模型把记忆里的东西说成是资料库查到的」：

- **库里有**：名字、称号、别名、英文名、位置、类型、上手难度、一句话简介 → 一律以工具返回为准，0 条就说没查到
- **库里没有**：技能、符文、出装、连招、数值、对线细节、克制关系、版本改动、皮肤 → 必须先声明「资料库里没有这部分，以下是通用的理解」，再保守回答；专有名词记不准就写「名称以游戏内为准」，不许编数值
- **说法对不上**：玩家用皮肤名/外号叫英雄（「赵云」= 赵信的皮肤），先按最接近的名字再查一次，命中就说明「你问的应该是某某」

边界只能防「冒充资料库」，防不住模型自己知识里的细节错（比如把赵信被动叫成别的名字）。要真准，得把技能写进 `heroes.json` 再让工具返回，这是下一步。

## 已知差异

- **非流式**：工具调用需要完整的 `tool_calls` 才能决定下一步，所以后端先用非流式，前端加载时显示打字动画。要逐字输出可以再把最后一轮换成 SSE。
- **记忆抽取仍是规则**：和 Python 版同一套正则，问句会被过滤（避免「我叫什么」把名字记成「什么」）。
- **配置分两层**：公共项在 `application.yml`，密钥在 `application-local.yml`（已 gitignore）。`spring.profiles.active: local` 写在主配置里，所以 IDEA 直接跑或 `java -jar` 都不用额外传 `--spring.profiles.active`；缺 Key 时服务照常启动，`/api/health` 会明确提示去哪填。
- **入口显式声明**：pom 的 `spring-boot-maven-plugin` 里写了 `mainClass`，以后再加别的 main 类也不会打包报错。
