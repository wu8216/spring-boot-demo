package com.example.demo.stock;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class StockServiceCacheTests {

	@MockitoBean
	private YahooFinanceClient client;

	@Autowired
	private StockService service;

	@Autowired
	private CacheManager cacheManager;

	@BeforeEach
	void clearCache() {
		this.cacheManager.getCache(StockService.CACHE_NAME).clear();
	}

	private static YahooChartResponse.Result result(String symbol) {
		return new YahooChartResponse.Result(new YahooChartResponse.Meta(symbol, "USD", "NMS", symbol, symbol, 1.0,
				null, null, "UTC"), List.of(), null);
	}

	@Test
	void cachesQuotesPerTicker() {
		given(this.client.fetchChart("AAPL")).willReturn(result("AAPL"));
		given(this.client.fetchChart("MSFT")).willReturn(result("MSFT"));

		StockQuote first = this.service.getQuote("AAPL");
		StockQuote second = this.service.getQuote("AAPL");
		this.service.getQuote("MSFT");

		assertThat(second).isSameAs(first);
		verify(this.client, times(1)).fetchChart("AAPL");
		verify(this.client, times(1)).fetchChart("MSFT");
	}

	@Test
	void doesNotCacheFailures() {
		given(this.client.fetchChart("AAPL")).willThrow(new UpstreamServiceException("down"))
			.willReturn(result("AAPL"));

		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.service.getQuote("AAPL"));
		assertThat(this.service.getQuote("AAPL").symbol()).isEqualTo("AAPL");
		verify(this.client, times(2)).fetchChart("AAPL");
	}

}
