# spring-boot-demo

Spring Boot 4.2 (Java 17) sample app with a greeting endpoint and a stock price lookup backed by Yahoo Finance.

## Run

```bash
./mvnw spring-boot:run
```

| URL | What |
| --- | --- |
| http://localhost:8080/ | Stock price UI (search a ticker, latest price, one-month chart and table) |
| http://localhost:8080/swagger-ui.html | Swagger UI |
| http://localhost:8080/v3/api-docs | OpenAPI JSON |
| http://localhost:8080/api/hello?name=X | Greeting endpoint |

## Stock API

`GET /api/stocks/{ticker}` returns the most recent price and one month of daily history.

```bash
curl http://localhost:8080/api/stocks/AAPL
```

```json
{
  "symbol": "AAPL",
  "name": "Apple Inc.",
  "currency": "USD",
  "exchange": "NMS",
  "price": 338.65,
  "previousClose": 341.43,
  "change": -2.78,
  "changePercent": -0.81,
  "marketTime": "2026-12-11T21:00:01Z",
  "history": [
    { "date": "2026-12-11", "open": 341.13, "high": 342.3525, "low": 338.17, "close": 338.65, "volume": 40125085 }
  ]
}
```

- Tickers are trimmed and upper-cased; 1-10 characters of letters, digits, `.`, `-`, `^`, `=` (e.g. `BRK-B`, `^GSPC`, `EURUSD=X`).
- Errors use RFC 7807 problem details: `400` invalid ticker, `404` unknown ticker, `502` Yahoo error, `504` Yahoo timeout.
- Results are cached per ticker for 60 seconds (Caffeine), and responses carry `Cache-Control: max-age=60`.
- Data comes from Yahoo Finance's unofficial chart API, which can rate-limit or change without notice.

Settings (`application.properties`): `yahoo.finance.base-url`, `yahoo.finance.connect-timeout` (3s), `yahoo.finance.read-timeout` (5s), `spring.cache.caffeine.spec`.

## GitHub Pages dashboard

https://wu8216.github.io/spring-boot-demo/ is a static dashboard (`site/`) of about 25 preset stocks and indexes, grouped by sector, with sparklines, sorting and a detail view (chart, stats, daily table). GitHub Pages can't run the Spring Boot API, and Yahoo blocks direct browser calls (no CORS), so the `Publish stock dashboard` workflow runs `scripts/fetch_quotes.py` to snapshot the data into `site/data/quotes.json` and deploys `site/` to Pages. It runs on every push to `main` that touches the site, every 30 minutes during U.S. market hours on weekdays, daily, and on demand (Actions → Run workflow). Pages must use **Settings → Pages → Source: GitHub Actions**.

Preview locally:

```bash
python3 scripts/fetch_quotes.py && python3 -m http.server -d site 8090
```

||||||| parent of affb7ef (Add Dockerfile and render.yaml for Render deployment)
## Deploy to Render (free)

The repo includes a `Dockerfile` and a `render.yaml` blueprint, and the app listens on `$PORT` (default 8080).

1. Sign in at https://render.com with GitHub.
2. **New → Blueprint**, pick `wu8216/spring-boot-demo`, and click **Apply**.
3. When the deploy finishes, open `https://<service>.onrender.com/` (UI) or `/swagger-ui.html`.

Free instances sleep after 15 minutes without traffic, so the first request afterwards takes about a minute. Pushes to `main` redeploy automatically.

Run the same container locally:

```bash
docker build -t spring-boot-demo . && docker run -p 8080:8080 spring-boot-demo
```

## Tests and coverage

```bash
./mvnw verify
```

Runs all tests (they never call the real Yahoo API) and fails if JaCoCo line coverage is below 80%. The report is written to `target/site/jacoco/index.html`.
