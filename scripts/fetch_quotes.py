"""Fetch one-month quotes for the preset tickers into site/data/quotes.json for the GitHub Pages dashboard.

Mirrors the mapping in StockService so the static data has the same shape as GET /api/stocks/{ticker}.
"""
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path
from zoneinfo import ZoneInfo

GROUPS = {
    "Indexes": ["^GSPC", "^DJI", "^IXIC", "^RUT"],
    "Technology": ["AAPL", "MSFT", "NVDA", "GOOGL", "AMZN", "META", "TSLA", "AMD", "NFLX"],
    "Finance": ["JPM", "BRK-B", "V", "MA", "GS"],
    "Consumer": ["WMT", "KO", "PEP", "MCD", "DIS"],
    "Healthcare": ["UNH", "JNJ", "LLY"],
    "Energy": ["XOM", "CVX"],
}
URL = "https://query1.finance.yahoo.com/v8/finance/chart/{}?range=1mo&interval=1d"
HEADERS = {"User-Agent": "Mozilla/5.0",
           "Accept": "application/json"}
OUT = Path(__file__).resolve().parent.parent / "site" / "data" / "quotes.json"


def round_price(value):
    if value is None:
        return None
    d = Decimal(str(value))
    if abs(d) < 1:
        return float(d.normalize().quantize(Decimal(1).scaleb(d.adjusted() - 3), rounding=ROUND_HALF_UP)) if d else 0.0
    return float(d.quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP))


def round_to(value, places):
    return None if value is None else float(Decimal(str(value)).quantize(Decimal(1).scaleb(-places), rounding=ROUND_HALF_UP))


def fetch(ticker, attempts=3):
    request = urllib.request.Request(URL.format(urllib.parse.quote(ticker, safe="")), headers=HEADERS)
    for attempt in range(attempts):
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                return json.load(response)["chart"]["result"][0]
        except (urllib.error.URLError, TimeoutError, KeyError, IndexError, TypeError, ValueError) as error:
            if attempt == attempts - 1:
                raise RuntimeError(f"{ticker}: {error}") from error
            time.sleep(2 ** attempt)


def to_quote(ticker, group, result):
    meta = result.get("meta") or {}
    try:
        zone = ZoneInfo(meta.get("exchangeTimezoneName") or "UTC")
    except Exception:
        zone = timezone.utc
    quote = ((result.get("indicators") or {}).get("quote") or [{}])[0] or {}
    at = lambda key, i: (quote.get(key) or [])[i] if i < len(quote.get(key) or []) else None
    history = []
    for i, ts in enumerate(result.get("timestamp") or []):
        close = at("close", i)
        if close is None or ts is None:
            continue
        history.append({"date": datetime.fromtimestamp(ts, zone).date().isoformat(),
                        "open": round_price(at("open", i)), "high": round_price(at("high", i)),
                        "low": round_price(at("low", i)), "close": round_price(close), "volume": at("volume", i)})
    price = meta.get("regularMarketPrice")
    if price is None and history:
        price = history[-1]["close"]
    if price is None:
        raise RuntimeError(f"{ticker}: no price")
    previous = history[-2]["close"] if len(history) >= 2 else meta.get("chartPreviousClose")
    market_time = meta.get("regularMarketTime")
    return {
        "symbol": meta.get("symbol") or ticker,
        "name": meta.get("longName") or meta.get("shortName"),
        "group": group,
        "currency": meta.get("currency"),
        "exchange": meta.get("exchangeName"),
        "price": round_price(price),
        "previousClose": round_price(previous),
        "change": round_price(price - previous) if previous is not None else None,
        "changePercent": round_to((price - previous) / previous * 100, 2) if previous else None,
        "marketTime": datetime.fromtimestamp(market_time, timezone.utc).isoformat().replace("+00:00", "Z") if market_time else None,
        "history": history,
    }


def main():
    quotes, failures = [], []
    for group, tickers in GROUPS.items():
        for ticker in tickers:
            try:
                quotes.append(to_quote(ticker, group, fetch(ticker)))
            except Exception as error:  # keep going so one bad ticker doesn't break the dashboard
                failures.append(str(error))
            time.sleep(0.3)
    total = sum(len(t) for t in GROUPS.values())
    for failure in failures:
        print(f"warning: {failure}", file=sys.stderr)
    if len(quotes) < total / 2:
        sys.exit(f"Only {len(quotes)}/{total} tickers fetched; not publishing")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    generated = datetime.now(timezone.utc).isoformat(timespec="seconds").replace("+00:00", "Z")
    OUT.write_text(json.dumps({"generatedAt": generated, "groups": list(GROUPS), "quotes": quotes}, separators=(",", ":")))
    print(f"Wrote {len(quotes)}/{total} quotes to {OUT}")


if __name__ == "__main__":
    main()
