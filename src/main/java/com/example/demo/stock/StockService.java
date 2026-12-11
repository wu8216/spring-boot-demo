package com.example.demo.stock;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
public class StockService {

	public static final String CACHE_NAME = "stockQuotes";

	private final YahooFinanceClient client;

	public StockService(YahooFinanceClient client) {
		this.client = client;
	}

	/** Expects an already normalized ticker (see {@link Tickers#normalize(String)}). */
	@Cacheable(cacheNames = CACHE_NAME, key = "#ticker")
	public StockQuote getQuote(String ticker) {
		return toQuote(ticker, this.client.fetchChart(ticker));
	}

	StockQuote toQuote(String ticker, YahooChartResponse.Result result) {
		YahooChartResponse.Meta meta = result.meta();
		if (meta == null) {
			throw new UpstreamServiceException("Yahoo Finance response for " + ticker + " has no metadata");
		}
		List<PricePoint> history = history(result, zoneOf(meta.exchangeTimezoneName()));
		Double lastClose = history.isEmpty() ? null : history.get(history.size() - 1).close();
		Double price = (meta.regularMarketPrice() != null) ? meta.regularMarketPrice() : lastClose;
		if (price == null) {
			throw new UpstreamServiceException("Yahoo Finance returned no price for " + ticker);
		}
		Double previousClose = (history.size() >= 2) ? history.get(history.size() - 2).close()
				: meta.chartPreviousClose();
		Double change = (previousClose != null) ? round(price - previousClose, 4) : null;
		Double changePercent = (previousClose != null && previousClose != 0)
				? round((price - previousClose) / previousClose * 100, 2) : null;
		Instant marketTime = (meta.regularMarketTime() != null) ? Instant.ofEpochSecond(meta.regularMarketTime())
				: null;
		return new StockQuote((meta.symbol() != null) ? meta.symbol() : ticker,
				(meta.longName() != null) ? meta.longName() : meta.shortName(), meta.currency(), meta.exchangeName(),
				round(price, 4), round(previousClose, 4), change, changePercent, marketTime, history);
	}

	private static List<PricePoint> history(YahooChartResponse.Result result, ZoneId zone) {
		List<Long> timestamps = result.timestamp();
		YahooChartResponse.Indicators indicators = result.indicators();
		if (timestamps == null || indicators == null || indicators.quote() == null || indicators.quote().isEmpty()
				|| indicators.quote().get(0) == null) {
			return List.of();
		}
		YahooChartResponse.Quote quote = indicators.quote().get(0);
		List<PricePoint> points = new ArrayList<>(timestamps.size());
		for (int i = 0; i < timestamps.size(); i++) {
			Double close = at(quote.close(), i);
			Long timestamp = timestamps.get(i);
			if (close == null || timestamp == null) {
				continue;
			}
			points.add(new PricePoint(Instant.ofEpochSecond(timestamp).atZone(zone).toLocalDate(),
					round(at(quote.open(), i), 4), round(at(quote.high(), i), 4), round(at(quote.low(), i), 4),
					round(close, 4), at(quote.volume(), i)));
		}
		return List.copyOf(points);
	}

	private static <T> T at(List<T> values, int index) {
		return (values != null && index < values.size()) ? values.get(index) : null;
	}

	private static ZoneId zoneOf(String name) {
		if (name == null) {
			return ZoneOffset.UTC;
		}
		try {
			return ZoneId.of(name);
		}
		catch (DateTimeException ex) {
			return ZoneOffset.UTC;
		}
	}

	private static Double round(Double value, int scale) {
		if (value == null || value.isNaN() || value.isInfinite()) {
			return null;
		}
		return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
	}

}
