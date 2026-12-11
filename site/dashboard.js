const $ = (id) => document.getElementById(id);
const INDEX_GROUP = "Indexes";
const MINOR_UNITS = { GBp: "GBP", GBX: "GBP", ZAc: "ZAR", ILA: "ILS" };
let data;
let group = "All";
let chart;

function fmt(value, currency) {
  if (value == null) return "–";
  const opts = { minimumFractionDigits: 2, maximumFractionDigits: 2 };
  if (currency) {
    const major = MINOR_UNITS[currency];
    if (major) {
      value /= 100;
      opts.maximumFractionDigits = 4;
    }
    Object.assign(opts, { style: "currency", currency: major || currency });
  }
  const abs = Math.abs(value);
  if (abs > 0 && abs < 1) {
    delete opts.minimumFractionDigits;
    delete opts.maximumFractionDigits;
    Object.assign(opts, { minimumSignificantDigits: 2, maximumSignificantDigits: 4 });
  }
  return value.toLocaleString(undefined, opts);
}
const fmtPct = (value) => value.toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const fmtCompact = (value) => value == null ? "–" : value.toLocaleString(undefined, { notation: "compact", maximumFractionDigits: 1 });
const signed = (value, text) => (value > 0 ? "+" : "") + text;
const trend = (value) => value == null ? "" : value >= 0 ? "up" : "down";
const isIndex = (q) => q.group === INDEX_GROUP;
const priceText = (q) => fmt(q.price, isIndex(q) ? null : q.currency);

function monthChange(q) {
  const first = q.history[0]?.close;
  return first ? (q.price - first) / first * 100 : null;
}

function escapeHtml(text) {
  return String(text ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
}

function sparkline(q) {
  const closes = q.history.map((p) => p.close);
  if (closes.length < 2) return "";
  const min = Math.min(...closes), max = Math.max(...closes), span = max - min || 1;
  const points = closes.map((c, i) => `${(i / (closes.length - 1) * 100).toFixed(2)},${(38 - (c - min) / span * 34).toFixed(2)}`);
  const color = closes.at(-1) >= closes[0] ? "var(--up)" : "var(--down)";
  return `<svg viewBox="0 0 100 40" preserveAspectRatio="none" aria-hidden="true">
    <polygon points="0,40 ${points.join(" ")} 100,40" fill="${color}" opacity=".1"/>
    <polyline points="${points.join(" ")}" fill="none" stroke="${color}" stroke-width="1.5" vector-effect="non-scaling-stroke"/></svg>`;
}

function card(q) {
  const pct = q.changePercent == null ? "" : signed(q.changePercent, `${fmtPct(q.changePercent)}%`);
  return `<button class="card" data-symbol="${escapeHtml(q.symbol)}" aria-label="${escapeHtml(q.name || q.symbol)} details">
    <div class="card-head"><span class="symbol">${escapeHtml(q.symbol)}</span><span class="chg num ${trend(q.change)}">${pct}</span></div>
    <span class="name">${escapeHtml(q.name || "")}</span>
    <span class="price num">${priceText(q)}</span>
    ${sparkline(q)}
  </button>`;
}

const SORTS = {
  group: () => 0,
  gain: (a, b) => (b.changePercent ?? -Infinity) - (a.changePercent ?? -Infinity),
  loss: (a, b) => (a.changePercent ?? Infinity) - (b.changePercent ?? Infinity),
  month: (a, b) => (monthChange(b) ?? -Infinity) - (monthChange(a) ?? -Infinity),
  name: (a, b) => (a.name || a.symbol).localeCompare(b.name || b.symbol),
};

function renderGrid() {
  const sort = $("sort").value;
  const stocks = data.quotes.filter((q) => !isIndex(q) && (group === "All" || q.group === group));
  let html;
  if (sort === "group" && group === "All") {
    html = data.groups.filter((g) => g !== INDEX_GROUP).map((g) => {
      const items = stocks.filter((q) => q.group === g);
      return items.length ? `<h2 class="group-title">${escapeHtml(g)}</h2>${items.map(card).join("")}` : "";
    }).join("");
  } else {
    html = stocks.slice().sort(SORTS[sort]).map(card).join("");
  }
  $("grid").innerHTML = html || `<p class="muted">No stocks in this sector.</p>`;
}

function renderGroups() {
  const names = ["All", ...data.groups.filter((g) => g !== INDEX_GROUP && data.quotes.some((q) => q.group === g))];
  $("groups").innerHTML = names.map((g) =>
    `<button role="tab" aria-selected="${g === group}" data-group="${escapeHtml(g)}">${escapeHtml(g)}</button>`).join("");
}

function openDetail(symbol, push = true) {
  const q = data.quotes.find((x) => x.symbol === symbol);
  if (!q) return;
  if (push) history.replaceState(null, "", `#${encodeURIComponent(symbol)}`);
  $("d-name").textContent = q.name ? `${q.name} (${q.symbol})` : q.symbol;
  $("d-meta").textContent = [q.group, q.exchange, q.currency].filter(Boolean).join(" · ");
  $("d-price").textContent = priceText(q);
  const change = $("d-change");
  change.className = trend(q.change);
  change.textContent = q.change == null ? "" : `${signed(q.change, fmt(q.change))} (${signed(q.changePercent, fmtPct(q.changePercent))}%) today`;
  $("d-time").textContent = q.marketTime ? `As of ${new Date(q.marketTime).toLocaleString()}` : "";

  const highs = q.history.map((p) => p.high ?? p.close), lows = q.history.map((p) => p.low ?? p.close);
  const volumes = q.history.map((p) => p.volume).filter((v) => v != null);
  const month = monthChange(q);
  const stats = [
    ["Previous close", fmt(q.previousClose)],
    ["1-month high", highs.length ? fmt(Math.max(...highs)) : "–"],
    ["1-month low", lows.length ? fmt(Math.min(...lows)) : "–"],
    ["1-month change", month == null ? "–" : `<span class="${trend(month)}">${signed(month, fmtPct(month))}%</span>`],
    ["Avg. volume", volumes.length ? fmtCompact(volumes.reduce((a, b) => a + b, 0) / volumes.length) : "–"],
  ];
  $("d-stats").innerHTML = stats.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join("");

  $("d-history").innerHTML = q.history.slice().reverse().map((p) => `<tr><td>${p.date}</td><td>${fmt(p.open)}</td>
    <td>${fmt(p.high)}</td><td>${fmt(p.low)}</td><td>${fmt(p.close)}</td><td>${p.volume == null ? "–" : p.volume.toLocaleString()}</td></tr>`).join("")
    || `<tr><td colspan="6">No history available.</td></tr>`;

  if (!$("detail").open) $("detail").showModal();
  drawChart(q);
}

function drawChart(q) {
  if (!window.Chart) return;
  const color = q.history.length < 2 || q.history.at(-1).close >= q.history[0].close ? "#15803d" : "#b91c1c";
  const config = {
    labels: q.history.map((p) => p.date),
    datasets: [{ label: `${q.symbol} close`, data: q.history.map((p) => p.close), borderColor: color,
      backgroundColor: color + "22", fill: true, tension: 0.25, pointRadius: 2 }],
  };
  if (chart) {
    chart.data = config;
    chart.update();
    return;
  }
  chart = new Chart($("d-chart"), {
    type: "line",
    data: config,
    options: { maintainAspectRatio: false, plugins: { legend: { display: false } },
      interaction: { mode: "index", intersect: false }, scales: { x: { ticks: { maxTicksLimit: 8 } } } },
  });
}

function closeDetail() {
  $("detail").close();
}

function bind() {
  document.addEventListener("click", (e) => {
    const target = e.target.closest(".card");
    if (target) openDetail(target.dataset.symbol);
    const chip = e.target.closest("[data-group]");
    if (chip) {
      group = chip.dataset.group;
      renderGroups();
      renderGrid();
    }
  });
  $("sort").addEventListener("change", renderGrid);
  $("close").addEventListener("click", closeDetail);
  $("detail").addEventListener("click", (e) => { if (e.target === $("detail")) closeDetail(); });
  $("detail").addEventListener("close", () => history.replaceState(null, "", location.pathname + location.search));
}

async function init() {
  bind();
  try {
    const res = await fetch("data/quotes.json", { cache: "no-cache" });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    data = await res.json();
  } catch (err) {
    $("updated").textContent = "";
    $("status").textContent = `Could not load stock data (${err.message}).`;
    $("status").classList.add("error");
    return;
  }
  $("updated").textContent = `Updated ${new Date(data.generatedAt).toLocaleString()}`;
  $("indexes").innerHTML = data.quotes.filter(isIndex).map(card).join("");
  renderGroups();
  renderGrid();
  openFromHash();
  window.addEventListener("hashchange", openFromHash);
}

function openFromHash() {
  const symbol = decodeURIComponent(location.hash.slice(1));
  if (symbol) openDetail(symbol, false);
}

init();
