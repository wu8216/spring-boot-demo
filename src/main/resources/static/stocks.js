const $ = (id) => document.getElementById(id);
const form = $("form");
const input = $("ticker");
const submit = form.querySelector("button[type=submit]");
const status = $("status");
let chart;
let pending;

// Yahoo quotes some exchanges in minor units (e.g. London in pence, "GBp").
const MINOR_UNITS = { GBp: "GBP", GBX: "GBP", ZAc: "ZAR", ILA: "ILS" };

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
const fmtVolume = (value) => value == null ? "–" : value.toLocaleString();

function setStatus(text, isError = false) {
  status.textContent = text;
  status.classList.toggle("error", isError);
}

async function lookup(raw) {
  const ticker = raw.trim().toUpperCase();
  if (!ticker) {
    pending?.abort();
    $("result").hidden = true;
    setStatus("Enter a ticker symbol.", true);
    return;
  }
  input.value = ticker;
  history.replaceState(null, "", `?ticker=${encodeURIComponent(ticker)}`);

  pending?.abort();
  pending = new AbortController();
  submit.disabled = true;
  setStatus(`Loading ${ticker}…`);
  try {
    const res = await fetch(`api/stocks/${encodeURIComponent(ticker)}`, { signal: pending.signal });
    const body = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(body.detail || `Request failed (HTTP ${res.status})`);
    render(body);
    setStatus("");
  } catch (err) {
    if (err.name === "AbortError") return;
    $("result").hidden = true;
    setStatus(err.message, true);
  } finally {
    submit.disabled = false;
  }
}

function render(q) {
  $("name").textContent = q.name ? `${q.name} (${q.symbol})` : q.symbol;
  $("meta").textContent = [q.exchange, q.currency].filter(Boolean).join(" · ");
  $("price").textContent = fmt(q.price, q.currency);

  const change = $("change");
  if (q.change == null) {
    change.textContent = "";
  } else {
    const sign = q.change > 0 ? "+" : "";
    change.textContent = `${sign}${fmt(q.change)} (${sign}${q.changePercent == null ? "–" : q.changePercent.toFixed(2)}%)`;
    change.className = q.change >= 0 ? "up" : "down";
  }
  $("time").textContent = q.marketTime ? `As of ${new Date(q.marketTime).toLocaleString()}` : "";

  $("history").innerHTML = q.history.slice().reverse().map((p) => `
    <tr><td>${p.date}</td><td>${fmt(p.open)}</td><td>${fmt(p.high)}</td><td>${fmt(p.low)}</td>
    <td>${fmt(p.close)}</td><td>${fmtVolume(p.volume)}</td></tr>`).join("")
    || `<tr><td colspan="6">No history available.</td></tr>`;

  $("result").hidden = false;
  drawChart(q);
}

function drawChart(q) {
  if (!window.Chart) return;
  const up = q.history.length < 2 || q.history.at(-1).close >= q.history[0].close;
  const color = up ? "#15803d" : "#b91c1c";
  const data = {
    labels: q.history.map((p) => p.date),
    datasets: [{ label: `${q.symbol} close`, data: q.history.map((p) => p.close), borderColor: color,
      backgroundColor: color + "22", fill: true, tension: 0.25, pointRadius: 2 }],
  };
  if (chart) {
    chart.data = data;
    chart.update();
    return;
  }
  chart = new Chart($("chart"), {
    type: "line",
    data,
    options: {
      maintainAspectRatio: false,
      plugins: { legend: { display: false } },
      interaction: { mode: "index", intersect: false },
      scales: { x: { ticks: { maxTicksLimit: 8 } } },
    },
  });
}

form.addEventListener("submit", (e) => { e.preventDefault(); lookup(input.value); });
document.querySelectorAll(".chips button").forEach((b) =>
  b.addEventListener("click", () => lookup(b.dataset.ticker)));

const initial = new URLSearchParams(location.search).get("ticker");
if (initial) lookup(initial);
