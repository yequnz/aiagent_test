/* ------------------------------------------------ 三种模式的配置
   一个页面挂三个「对话框」，差别只在请求里带的 mode：
   simple 无记忆无工具 / memory 有记忆无工具 / hero 记忆 + 工具 */

const MODES = {
    simple: {
        title: "简单对话",
        note: "无记忆 · 无工具",
        placeholder: "随便聊，例如：用一句话解释什么是 AI Agent",
        memory: false,
        greeting:
            "这是**简单对话**模式：每次提问都是一次独立的请求，没有历史、也不查资料。\n" +
            "先随便聊一句，再问它**我刚才说了什么**，看看它的反应。",
        chips: ["用一句话解释什么是 AI Agent", "我刚才说了什么？", "帮我想三个周末去处"],
        about: [
            "只有大模型本身，没有外壳",
            "不带历史：每轮都是独立请求",
            "不查资料：回答全凭模型参数里的知识"
        ],
        foot: "无记忆 · 无工具 · 每轮独立"
    },
    memory: {
        title: "带记忆的对话",
        note: "有记忆 · 无工具",
        placeholder: "随便聊，例如：我叫小明，我住在深圳",
        memory: true,
        greeting:
            "这是**带记忆**模式：最近几轮对话进上下文，长期事实（称呼、所在地、喜好…）存进用户档案，**所有对话共用**。\n" +
            "先告诉它**我喜欢吃火锅**，再点「＋ 新建」开个新对话问**我喜欢吃什么**，它照样答得出来。",
        chips: ["我喜欢吃火锅", "我叫小明，我住在深圳", "我喜欢吃什么？", "我叫什么？"],
        about: [
            "跨对话事实（称呼 / 所在地 / 喜好…）存 _profile.json",
            "本对话上下文：最近 10 轮对话 + 超窗口压缩笔记",
            "新建对话也认得出你；规则抽取，不用多调模型"
        ],
        foot: "记忆落盘在 data/memory/*.json"
    },
    hero: {
        title: "英雄资料助手",
        note: "记忆 + 工具",
        placeholder: "随便问，例如：打野里谁适合新手",
        memory: true,
        greeting:
            "这是**英雄查询**模式：工具调用 + 记忆。\n" +
            "问到具体英雄、位置、难度时，我会先去查本地 heroes.json 再回答，不凭印象编。",
        chips: ["盖伦怎么玩", "打野里谁适合新手", "刺客里最难的是谁", "辅助位有哪些坦克"],
        about: [
            "按名字 / 称号 / 别名 / 英文名查英雄",
            "按位置、类型、上手难度筛选",
            "记住你的偏好，下次接着聊"
        ],
        foot: "数据来自 heroes.json，纯本地查询"
    }
};

/* 三种模式各自记住「上次聊到哪个对话」，正好是这三个键 */
const STORE = {
    convs: mode => `lol-agent-convs-${mode}`,
    current: mode => `lol-agent-current-${mode}`,
    msgs: id => `lol-agent-msgs-${id}`,
    legacy: mode => `lol-agent-session-${mode}`
};

const MAX_CONVS = 30;
const MAX_MSGS = 80;

const state = {
    mode: normalizeMode(new URLSearchParams(location.search).get("mode")),
    convs: {},      // mode -> [{id, title, createdAt}]，最新的在最前
    current: {},    // mode -> 当前对话 id
    busy: false
};

const el = {
    messages: document.getElementById("messages"),
    facts: document.getElementById("facts"),
    status: document.getElementById("status"),
    input: document.getElementById("input"),
    send: document.getElementById("send"),
    composer: document.getElementById("composer"),
    chips: document.getElementById("chips"),
    tabs: document.getElementById("tabs"),
    note: document.getElementById("tabs-note"),
    brandTitle: document.getElementById("brand-title"),
    about: document.getElementById("about"),
    foot: document.getElementById("foot"),
    memoryCard: document.getElementById("memory-card"),
    memoryTip: document.getElementById("memory-tip"),
    clear: document.getElementById("clear-memory"),
    forget: document.getElementById("forget-facts"),
    convCard: document.getElementById("conv-card"),
    convList: document.getElementById("conv-list"),
    newChat: document.getElementById("new-chat")
};

/* ------------------------------------------------ 工具函数 */

function normalizeMode(raw) {
    return Object.prototype.hasOwnProperty.call(MODES, raw) ? raw : "hero";
}

function newId(mode) {
    return `web-${mode}-${Math.random().toString(36).slice(2, 8)}`;
}

function sessionId() {
    return state.current[state.mode];
}

function escapeHtml(text) {
    return String(text).replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
}

/** 极简 markdown：**加粗** + 换行 + 列表，够用且不会被注入 */
function format(text) {
    const lines = escapeHtml(text).split(/\r?\n/);
    const out = [];
    for (const raw of lines) {
        const line = raw.trim();
        if (!line) {
            continue;
        }
        const bold = line.replace(/\*\*(.+?)\*\*/g, "<strong>$1</strong>");
        if (/^[-•]\s+/.test(line)) {
            out.push(`<div class="li">• ${bold.replace(/^[-•]\s+/, "")}</div>`);
        } else if (/^\d+[.、)]\s*/.test(line)) {
            out.push(`<div class="li">${bold}</div>`);
        } else {
            out.push(`<p>${bold}</p>`);
        }
    }
    return out.join("");
}

function scrollToBottom() {
    el.messages.scrollTop = el.messages.scrollHeight;
}

function clip(text, max) {
    const value = String(text || "").replace(/\s+/g, " ").trim();
    return value.length <= max ? value : value.slice(0, max) + "…";
}

/* ------------------------------------------------ 对话（会话）存取
   前端只存「列表 + 标题 + 消息」，真正的记忆与事实在后端 data/memory/{id}.json */

function createConversation(mode) {
    return { id: newId(mode), title: "新对话", createdAt: Date.now() };
}

function saveConvs(mode) {
    localStorage.setItem(STORE.convs(mode), JSON.stringify(state.convs[mode]));
}

function saveCurrent(mode) {
    localStorage.setItem(STORE.current(mode), state.current[mode]);
}

function loadConvs(mode) {
    let list = [];
    try {
        list = JSON.parse(localStorage.getItem(STORE.convs(mode))) || [];
    } catch (e) {
        list = [];
    }
    list = list.filter(item => item && item.id);

    // 兼容改造前的老版本：那时每个模式只有一个固定会话 id，把它变成一个「历史对话」
    const legacy = localStorage.getItem(STORE.legacy(mode));
    if (legacy && !list.some(item => item.id === legacy)) {
        list.unshift({ id: legacy, title: "历史对话", createdAt: Date.now() });
    }
    if (!list.length) {
        list.push(createConversation(mode));
    }
    state.convs[mode] = list.slice(0, MAX_CONVS);
    saveConvs(mode);
}

function loadCurrent(mode) {
    const list = state.convs[mode];
    const saved = localStorage.getItem(STORE.current(mode));
    const hit = list.find(item => item.id === saved);
    state.current[mode] = (hit || list[0]).id;
    saveCurrent(mode);
}

function loadMessages(id) {
    try {
        return JSON.parse(localStorage.getItem(STORE.msgs(id))) || [];
    } catch (e) {
        return [];
    }
}

function pushMessage(message) {
    const id = sessionId();
    const list = loadMessages(id);
    list.push(message);
    localStorage.setItem(STORE.msgs(id), JSON.stringify(list.slice(-MAX_MSGS)));
}

function dropMessages(id) {
    localStorage.removeItem(STORE.msgs(id));
}

/** 有了第一句用户提问，就把「新对话」改成它的摘要 */
function touchTitle(text) {
    const mode = state.mode;
    const conv = state.convs[mode].find(item => item.id === sessionId());
    if (!conv || conv.title !== "新对话") {
        return;
    }
    conv.title = clip(text, 14);
    saveConvs(mode);
    renderConvList();
}

/* ------------------------------------------------ 渲染 */

function addMessage(role, html, options = {}) {
    const wrapper = document.createElement("div");
    wrapper.className = `msg ${role}`;

    const avatar = document.createElement("div");
    avatar.className = "avatar";
    avatar.textContent = role === "user" ? "我" : "L";

    const bubble = document.createElement("div");
    bubble.className = "bubble" + (options.error ? " error" : "");
    if (options.tools && options.tools.length) {
        bubble.appendChild(renderTools(options.tools));
    }
    const body = document.createElement("div");
    body.innerHTML = html;
    bubble.appendChild(body);

    wrapper.appendChild(avatar);
    wrapper.appendChild(bubble);
    el.messages.appendChild(wrapper);
    scrollToBottom();
    return body;
}

function renderTools(tools) {
    const box = document.createElement("div");
    box.className = "tools";
    for (const tool of tools) {
        const chip = document.createElement("span");
        chip.className = "tool";
        chip.textContent = `已查数据 ${describeArgs(tool.args)} · ${tool.resultCount} 条`;
        box.appendChild(chip);
    }
    return box;
}

function describeArgs(args) {
    if (!args || !Object.keys(args).length) {
        return "全部英雄";
    }
    return Object.entries(args)
        .filter(([, v]) => v !== "" && v !== null && v !== false)
        .map(([k, v]) => `${k}=${v}`)
        .join(" ");
}

function renderFacts(facts) {
    el.facts.innerHTML = "";
    const entries = Object.entries(facts || {});
    if (!entries.length) {
        el.facts.innerHTML = '<li class="empty">还没有记住你的信息</li>';
        return;
    }
    for (const [key, value] of entries) {
        const li = document.createElement("li");
        li.innerHTML = `<span class="key">${escapeHtml(key)}</span><span class="val">${escapeHtml(value)}</span>`;
        el.facts.appendChild(li);
    }
}

function typingBubble() {
    return addMessage("bot", '<span class="typing"><i></i><i></i><i></i></span>');
}

/* ------------------------------------------------ 对话列表 */

function renderConvList() {
    const list = state.convs[state.mode];
    el.convList.innerHTML = "";
    for (const conv of list) {
        const li = document.createElement("li");
        li.className = "conv" + (conv.id === sessionId() ? " active" : "");
        li.dataset.id = conv.id;
        li.title = conv.title;
        li.innerHTML =
            `<span class="conv-name">${escapeHtml(conv.title || "新对话")}</span>` +
            `<button type="button" class="conv-del" data-del="${escapeHtml(conv.id)}" title="删除这个对话">×</button>`;
        el.convList.appendChild(li);
    }
}

/** 把当前对话的历史消息重画一遍（换对话、刷新页面都走这里） */
function renderMessages() {
    el.messages.innerHTML = "";
    addMessage("bot", format(MODES[state.mode].greeting));
    for (const message of loadMessages(sessionId())) {
        const html = message.role === "user" ? `<p>${escapeHtml(message.text)}</p>` : format(message.text || "");
        addMessage(message.role, html, { tools: message.tools, error: message.error });
    }
    scrollToBottom();
}

function renderConversation() {
    renderConvList();
    renderMessages();
    if (MODES[state.mode].memory) {
        loadMemory();
    } else {
        renderFacts({});
    }
}

/* ------------------------------------------------ 模式切换 */

function renderMode() {
    const cfg = MODES[state.mode];

    for (const button of el.tabs.querySelectorAll("button[data-mode]")) {
        button.classList.toggle("active", button.dataset.mode === state.mode);
    }
    el.note.textContent = cfg.note;
    el.brandTitle.textContent = cfg.title;
    el.input.placeholder = cfg.placeholder;
    el.about.innerHTML = cfg.about.map(item => `<li>${escapeHtml(item)}</li>`).join("");
    el.foot.textContent = cfg.foot;
    el.chips.innerHTML = cfg.chips
        .map(q => `<button type="button" data-q="${escapeHtml(q)}">${escapeHtml(q)}</button>`)
        .join("");

    // 记忆面板只在带记忆的模式里出现
    el.memoryCard.hidden = !cfg.memory;
    el.memoryTip.textContent = cfg.memory ? "跨对话生效：新建对话也认得出你，试着说「我喜欢吃火锅」" : "";

    renderConversation();
}

function switchMode(mode) {
    if (state.busy || mode === state.mode || !MODES[mode]) {
        return;
    }
    state.mode = mode;
    history.replaceState(null, "", `?mode=${mode}`);
    renderMode();
    el.input.value = "";
    autoGrow();
    el.input.focus();
}

/* ------------------------------------------------ 新建 / 切换 / 删除对话 */

function startNewChat() {
    if (state.busy) {
        return;
    }
    const mode = state.mode;
    const conv = createConversation(mode);
    state.convs[mode].unshift(conv);
    state.convs[mode] = state.convs[mode].slice(0, MAX_CONVS);
    state.current[mode] = conv.id;
    saveConvs(mode);
    saveCurrent(mode);
    renderConversation();
    el.input.value = "";
    autoGrow();
    el.input.focus();
}

function switchConversation(id) {
    if (state.busy || !id || id === sessionId()) {
        return;
    }
    if (!state.convs[state.mode].some(conv => conv.id === id)) {
        return;
    }
    state.current[state.mode] = id;
    saveCurrent(state.mode);
    renderConversation();
    el.input.focus();
}

async function deleteConversation(id) {
    if (state.busy) {
        return;
    }
    const mode = state.mode;
    const conv = state.convs[mode].find(item => item.id === id);
    if (!conv || !confirm(`删除对话「${clip(conv.title, 12)}」？它的记忆也会一起清掉。`)) {
        return;
    }

    state.convs[mode] = state.convs[mode].filter(item => item.id !== id);
    dropMessages(id);
    // 后端的记忆文件也删掉，别留一堆孤儿 json
    try {
        await fetch(`/api/memory/${encodeURIComponent(id)}`, { method: "DELETE" });
    } catch (e) {
        /* 后端没起来也不影响前端列表 */
    }

    if (!state.convs[mode].length) {
        state.convs[mode].push(createConversation(mode));
    }
    if (state.current[mode] === id) {
        state.current[mode] = state.convs[mode][0].id;
    }
    saveConvs(mode);
    saveCurrent(mode);
    renderConversation();
}

/* ------------------------------------------------ 请求 */

async function loadHealth() {
    try {
        const resp = await fetch("/api/health");
        const data = await resp.json();
        if (data.ok) {
            el.status.innerHTML = `<span class="dot ok"></span>${escapeHtml(data.model)} · ${data.heroes} 位英雄`;
        } else {
            el.status.innerHTML = `<span class="dot bad"></span>${escapeHtml(data.message || "模型未就绪")}`;
        }
    } catch (e) {
        el.status.innerHTML = '<span class="dot bad"></span>服务未连接';
    }
}

async function loadMemory() {
    try {
        const resp = await fetch(`/api/memory/${encodeURIComponent(sessionId())}`);
        const data = await resp.json();
        renderFacts(data.facts);
    } catch (e) {
        renderFacts({});
    }
}

async function send(text) {
    if (state.busy || !text.trim()) {
        return;
    }
    state.busy = true;
    el.send.disabled = true;
    el.chips.style.opacity = ".4";

    const mode = state.mode;
    const convId = sessionId();
    const question = text.trim();

    addMessage("user", `<p>${escapeHtml(question)}</p>`);
    pushMessage({ role: "user", text: question });
    touchTitle(question);

    el.input.value = "";
    autoGrow();
    const body = typingBubble();

    try {
        const resp = await fetch("/api/chat", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ sessionId: convId, mode, message: question })
        });
        const data = await resp.json();

        if (!resp.ok) {
            const message = data.message || "请求失败";
            body.closest(".bubble").classList.add("error");
            body.innerHTML = format(message);
            pushMessage({ role: "bot", text: message, error: true });
        } else {
            const bubble = body.closest(".bubble");
            if (data.tools && data.tools.length) {
                bubble.insertBefore(renderTools(data.tools), bubble.firstChild);
            }
            const answer = data.reply || "（模型没有返回内容）";
            body.innerHTML = format(answer);
            pushMessage({ role: "bot", text: answer, tools: data.tools });
            // 简单对话模式没有记忆，不去碰左侧面板
            if (MODES[mode].memory) {
                renderFacts(data.facts);
            }
        }
    } catch (e) {
        const message = "网络异常：" + e.message;
        body.closest(".bubble").classList.add("error");
        body.innerHTML = format(message);
        pushMessage({ role: "bot", text: message, error: true });
    } finally {
        state.busy = false;
        el.send.disabled = false;
        el.chips.style.opacity = "1";
        scrollToBottom();
        el.input.focus();
    }
}

/* ------------------------------------------------ 交互 */

function autoGrow() {
    el.input.style.height = "auto";
    el.input.style.height = Math.min(el.input.scrollHeight, 160) + "px";
}

el.tabs.addEventListener("click", event => {
    const button = event.target.closest("button[data-mode]");
    if (button) {
        switchMode(button.dataset.mode);
    }
});

el.newChat.addEventListener("click", startNewChat);

el.convList.addEventListener("click", event => {
    const del = event.target.closest("button[data-del]");
    if (del) {
        event.stopPropagation();
        deleteConversation(del.dataset.del);
        return;
    }
    const row = event.target.closest(".conv");
    if (row) {
        switchConversation(row.dataset.id);
    }
});

el.composer.addEventListener("submit", event => {
    event.preventDefault();
    send(el.input.value);
});

el.input.addEventListener("input", autoGrow);

el.input.addEventListener("keydown", event => {
    if (event.key === "Enter" && !event.shiftKey) {
        event.preventDefault();
        send(el.input.value);
    }
});

el.chips.addEventListener("click", event => {
    const button = event.target.closest("button[data-q]");
    if (button) {
        send(button.dataset.q);
    }
});

el.clear.addEventListener("click", async () => {
    if (!confirm("清空当前对话的聊天上下文？跨对话记忆（称呼、喜好等）会保留。")) {
        return;
    }
    const id = sessionId();
    try {
        await fetch(`/api/memory/${encodeURIComponent(id)}`, { method: "DELETE" });
    } catch (e) {
        /* ignore */
    }
    dropMessages(id);
    renderMessages();
});

el.forget.addEventListener("click", async () => {
    if (!confirm("忘掉跨对话的长期记忆（称呼、喜好、所在地等）？所有对话都会忘记。")) {
        return;
    }
    try {
        await fetch("/api/memory/profile", { method: "DELETE" });
    } catch (e) {
        /* ignore */
    }
    renderFacts({});
});

/* ------------------------------------------------ 启动 */

for (const mode of Object.keys(MODES)) {
    loadConvs(mode);
    loadCurrent(mode);
}

renderMode();
loadHealth();
el.input.focus();
