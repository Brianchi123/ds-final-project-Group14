// 首頁、Stage 1、Stage 2 共用：跳脫、圖示、關鍵字表、樹狀結構、搜尋中畫面（DESIGN.md）
const $ = s => document.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const f1 = n => Number(n).toFixed(1);

const ICON = {
    up: '<svg class="ic" viewBox="0 0 8 8" aria-hidden="true"><path d="M4 1l3.5 6h-7z"/></svg>',
    down: '<svg class="ic" viewBox="0 0 8 8" aria-hidden="true"><path d="M4 7L.5 1h7z"/></svg>',
    check: '<svg class="ic stroke" viewBox="0 0 10 10" aria-hidden="true"><path d="M1.5 5.5l2.3 2.3L8.5 2.5"/></svg>',
    x: '<svg class="ic stroke" viewBox="0 0 10 10" aria-hidden="true"><path d="M1.5 1.5l7 7M8.5 1.5l-7 7"/></svg>',
    spin: '<svg class="spin" viewBox="0 0 16 16" aria-hidden="true"><circle cx="8" cy="8" r="6"/></svg>'
};

function kwTable(n) {
    if (!n.keywords.length) return '<p class="kw">沒有比對到任何關鍵字</p>';
    return `<div class="kwscroll"><table class="kwtable"><thead><tr><th>關鍵字</th><th>標題</th><th>小標</th><th>內文</th><th>分數</th></tr></thead><tbody>${
        n.keywords.map(k => `<tr><td>${esc(k.keyword)}</td><td>${k.title}</td><td>${k.head}</td><td>${k.body}</td><td class="${k.score < 0 ? 'neg' : ''}">${f1(k.score)}</td></tr>`).join('')
    }</tbody></table></div>`;
}

// 顯示用：把 %E8%A1%8C 之類的編碼還原成中文；壞掉的編碼就照原樣
function decodeUrl(u) {
    try { return decodeURI(u); } catch { return u; }
}

function shortUrl(u) {
    try { const x = new URL(u); return decodeURI(x.pathname + x.search) || '/'; } catch { return u; }
}

// 縮排與左側格線表示父子關係，不另外標 depth
function nodeHtml(n) {
    const path = n.depth > 0 ? `<span class="path">${esc(shortUrl(n.url))}</span>` : '';
    if (!n.fetched) {
        return `<div class="node failed">${path}<span class="fail">讀不到：${esc(n.error)}</span></div>`;
    }
    const head = `頁面 <b>${f1(n.nodeScore)}</b>`
        + (n.domainBonus ? ` · 網域 +${f1(n.domainBonus)}` : '')
        + (n.children.length ? ` · 含子頁 <b>${f1(n.treeScore)}</b>` : '');
    const note = n.fallback ? `<p class="kw">網頁讀不到（${esc(n.error)}），改用搜尋摘要計分</p>` : '';
    const exp = n.expCount ? `<p class="kw neg">要求工作經驗的句子 ${n.expCount} 句</p>` : '';
    return `<details class="node"${n.depth === 0 ? ' open' : ''}><summary>${path}<span class="node-score">${head}</span></summary>
        ${note}${kwTable(n)}${exp}${n.children.map(nodeHtml).join('')}</details>`;
}

// 搜尋中：清單位置放骨架列，上方一行經過秒數（這行不朗讀，避免螢幕閱讀器每秒唸一次）
// 延遲 300 ms 才出現：讀快取時很快就有結果，不讓骨架閃一下
function busyView(list, line, expected, doing) {
    const t0 = Date.now();
    const tick = () => {
        const s = Math.floor((Date.now() - t0) / 1000);
        line.textContent = s < expected ? `${doing} · ${s} 秒（約需 ${expected} 秒）` : `比平常久，還在讀取 · ${s} 秒`;
    };
    let timer = null;
    const show = setTimeout(() => {
        tick();
        timer = setInterval(tick, 1000);
        line.hidden = false;
        const rows = '<li class="item skeleton" aria-hidden="true"><span></span><div><i></i><i></i><i></i></div></li>'.repeat(4);
        list.innerHTML = /^[OU]L$/.test(list.tagName) ? rows : `<ol class="list">${rows}</ol>`;
        list.hidden = false;
    }, 300);
    list.setAttribute('aria-busy', 'true');
    return () => { clearTimeout(show); clearInterval(timer); line.hidden = true; list.removeAttribute('aria-busy'); };
}

// 只在開始與結束時通知螢幕閱讀器
function announce(msg) {
    const el = document.getElementById('sr-status');
    if (el) el.textContent = msg;
}

// PWA：註冊 service worker（只快取頁面外框，見 sw.js）
if ('serviceWorker' in navigator) {
    window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js').catch(() => {}));
}
