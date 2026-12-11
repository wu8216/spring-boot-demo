package com.example.demo.stock;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.demo.stock.YahooChartResponse.Indicators;
import com.example.demo.stock.YahooChartResponse.Meta;
import com.example.demo.stock.YahooChartResponse.Quote;
import com.example.demo.stock.YahooChartResponse.Result;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class StockServiceTests {

	private static final long DEC_8 = 1796740200L;

	private static final long DAY = 86_400L;

	private final YahooFinanceClient client = mock(YahooFinanceClient.class);

	private final StockService service = new StockService(this.client);

	private static Meta meta(Double price, Double chartPreviousClose, String zone) {
		return new Meta("AAPL", "USD", "NMS", "Apple Inc.", "Apple", price, 1797022801L, chartPreviousClose, zone);
	}

	private static Result result(Meta meta, Double... closes) {
		List<Long> timestamps = new java.util.ArrayList<>();
		for (int i = 0; i < closes.length; i++) {
			timestamps.add(DEC_8 + i * DAY);
		}
		List<Double> closeList = Arrays.asList(closes);
		Quote quote = new Quote(closeList, closeList, closeList, closeList,
				closeList.stream().map((c) -> (c != null) ? 1000L : null).toList());
		return new Result(meta, timestamps, new Indicators(List.of(quote)));
	}

	@Test
	void mapsQuoteAndHistory() {
		given(this.client.fetchChart("AAPL")).willReturn(result(meta(338.65, 320.0, "America/New_York"), 330.0,
				335.5, null, 338.65));

		StockQuote quote = this.service.getQuote("AAPL");

		assertThat(quote.symbol()).isEqualTo("AAPL");
		assertThat(quote.name()).isEqualTo("Apple Inc.");
		assertThat(quote.currency()).isEqualTo("USD");
		assertThat(quote.exchange()).isEqualTo("NMS");
		assertThat(quote.price()).isEqualTo(338.65);
		assertThat(quote.previousClose()).isEqualTo(335.5);
		assertThat(quote.change()).isEqualTo(3.15);
		assertThat(quote.changePercent()).isEqualTo(0.94);
		assertThat(quote.marketTime()).isEqualTo(Instant.ofEpochSecond(1797022801L));
		assertThat(quote.history()).extracting(PricePoint::date)
			.containsExactly(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 11));
		assertThat(quote.history().get(0)).isEqualTo(
				new PricePoint(LocalDate.of(2026, 12, 8), 330.0, 330.0, 330.0, 330.0, 1000L));
	}

	@Test
	void negativeChange() {
		Result result = result(meta(90.0, null, "UTC"), 100.0, 90.0);
		StockQuote quote = this.service.toQuote("AAPL", result);
		assertThat(quote.change()).isEqualTo(-10.0);
		assertThat(quote.changePercent()).isEqualTo(-10.0);
	}

	@Test
	void singleDataPointFallsBackToChartPreviousClose() {
		StockQuote quote = this.service.toQuote("AAPL", result(meta(110.0, 100.0, "UTC"), 110.0));
		assertThat(quote.history()).hasSize(1);
		assertThat(quote.previousClose()).isEqualTo(100.0);
		assertThat(quote.changePercent()).isEqualTo(10.0);
	}

	@Test
	void noPreviousCloseLeavesChangeEmpty() {
		StockQuote quote = this.service.toQuote("AAPL", result(meta(110.0, null, "UTC"), 110.0));
		assertThat(quote.previousClose()).isNull();
		assertThat(quote.change()).isNull();
		assertThat(quote.changePercent()).isNull();
	}

	@Test
	void zeroPreviousCloseAvoidsDivisionByZero() {
		StockQuote quote = this.service.toQuote("AAPL", result(meta(5.0, null, "UTC"), 0.0, 5.0));
		assertThat(quote.change()).isEqualTo(5.0);
		assertThat(quote.changePercent()).isNull();
	}

	@Test
	void missingMarketPriceUsesLastClose() {
		StockQuote quote = this.service.toQuote("AAPL", result(meta(null, null, "UTC"), 10.0, 12.5));
		assertThat(quote.price()).isEqualTo(12.5);
	}

	@Test
	void roundsToFourDecimals() {
		StockQuote quote = this.service.toQuote("AAPL", result(meta(1.234567, null, "UTC"), 1.0, 1.234567));
		assertThat(quote.price()).isEqualTo(1.2346);
		assertThat(quote.history().get(1).close()).isEqualTo(1.2346);
	}

	@Test
	void keepsSignificantDigitsForSubUnitPrices() {
		StockQuote quote = this.service.toQuote("SHIB-USD",
				result(meta(0.0000032412, null, "UTC"), 0.0000031234, 0.0000032412));
		assertThat(quote.price()).isEqualTo(0.000003241);
		assertThat(quote.previousClose()).isEqualTo(0.000003123);
		assertThat(quote.change()).isCloseTo(0.0000001182, org.assertj.core.api.Assertions.within(1e-12));
		assertThat(quote.history().get(0).close()).isEqualTo(0.000003123);
	}

	@Test
	void nanAndInfinityBecomeNull() {
		StockQuote quote = this.service.toQuote("AAPL",
				result(meta(Double.NaN, null, "UTC"), Double.POSITIVE_INFINITY, 2.0));
		assertThat(quote.price()).isNull();
		assertThat(quote.history().get(0).close()).isNull();
	}

	@Test
	void unknownOrMissingTimezoneFallsBackToUtc() {
		StockQuote invalid = this.service.toQuote("AAPL", result(meta(1.0, null, "Mars/Olympus"), 1.0));
		StockQuote missing = this.service.toQuote("AAPL", result(meta(1.0, null, null), 1.0));
		assertThat(invalid.history().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 8));
		assertThat(missing.history().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 8));
	}

	@Test
	void fallsBackToShortNameAndRequestedTicker() {
		Meta meta = new Meta(null, "USD", null, null, "Short", 1.0, null, null, "UTC");
		StockQuote quote = this.service.toQuote("XYZ", new Result(meta, null, null));
		assertThat(quote.symbol()).isEqualTo("XYZ");
		assertThat(quote.name()).isEqualTo("Short");
		assertThat(quote.marketTime()).isNull();
		assertThat(quote.history()).isEmpty();
	}

	@Test
	void missingOrShortIndicatorListsAreTolerated() {
		Quote quote = new Quote(null, List.of(2.0), null, Arrays.asList(1.0, 2.0), List.of());
		Result result = new Result(meta(2.0, null, "UTC"), Arrays.asList(DEC_8, null, DEC_8 + DAY),
				new Indicators(List.of(quote)));
		StockQuote stock = this.service.toQuote("AAPL", result);
		assertThat(stock.history()).singleElement().satisfies((p) -> {
			assertThat(p.open()).isNull();
			assertThat(p.high()).isEqualTo(2.0);
			assertThat(p.volume()).isNull();
		});
	}

	@Test
	void emptyIndicatorsGiveEmptyHistory() {
		assertThat(this.service.toQuote("AAPL", new Result(meta(1.0, null, "UTC"), List.of(DEC_8), null))
			.history()).isEmpty();
		assertThat(this.service.toQuote("AAPL",
				new Result(meta(1.0, null, "UTC"), List.of(DEC_8), new Indicators(null))).history()).isEmpty();
		assertThat(this.service.toQuote("AAPL",
				new Result(meta(1.0, null, "UTC"), List.of(DEC_8), new Indicators(List.of()))).history()).isEmpty();
		assertThat(this.service.toQuote("AAPL",
				new Result(meta(1.0, null, "UTC"), List.of(DEC_8), new Indicators(Arrays.asList((Quote) null))))
			.history()).isEmpty();
	}

	@Test
	void missingMetadataIsUpstreamError() {
		assertThatExceptionOfType(UpstreamServiceException.class)
			.isThrownBy(() -> this.service.toQuote("AAPL", new Result(null, List.of(), null)))
			.withMessageContaining("no metadata");
	}

	@Test
	void noPriceAtAllIsUpstreamError() {
		assertThatExceptionOfType(UpstreamServiceException.class)
			.isThrownBy(() -> this.service.toQuote("AAPL", result(meta(null, null, "UTC"), (Double) null)))
			.withMessageContaining("no price");
	}

}
