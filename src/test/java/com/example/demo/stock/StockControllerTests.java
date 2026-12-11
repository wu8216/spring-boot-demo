package com.example.demo.stock;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StockController.class)
class StockControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private StockService stockService;

	private static StockQuote quote() {
		return new StockQuote("AAPL", "Apple Inc.", "USD", "NMS", 338.65, 335.5, 3.15, 0.94,
				Instant.parse("2026-12-11T21:00:01Z"),
				List.of(new PricePoint(LocalDate.of(2026, 12, 11), 336.4, 339.9, 335.7, 338.65, 46_000_000L)));
	}

	@Test
	void returnsQuote() throws Exception {
		given(this.stockService.getQuote("AAPL")).willReturn(quote());

		this.mockMvc.perform(get("/api/stocks/AAPL"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(header().string("Cache-Control", "max-age=60, public"))
			.andExpect(jsonPath("$.symbol").value("AAPL"))
			.andExpect(jsonPath("$.price").value(338.65))
			.andExpect(jsonPath("$.changePercent").value(0.94))
			.andExpect(jsonPath("$.marketTime").value("2026-12-11T21:00:01Z"))
			.andExpect(jsonPath("$.history[0].date").value("2026-12-11"))
			.andExpect(jsonPath("$.history[0].volume").value(46_000_000));
	}

	@Test
	void normalizesTickerBeforeCallingService() throws Exception {
		given(this.stockService.getQuote("BRK-B")).willReturn(quote());
		this.mockMvc.perform(get("/api/stocks/{ticker}", " brk-b ")).andExpect(status().isOk());
		verify(this.stockService).getQuote("BRK-B");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ABCDEFGHIJK", "AA PL", "AAPL$", "<b>", " " })
	void rejectsInvalidTicker(String ticker) throws Exception {
		this.mockMvc.perform(get("/api/stocks/{ticker}", ticker))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.title").value("Invalid ticker"))
			.andExpect(jsonPath("$.status").value(400));
		verify(this.stockService, never()).getQuote(anyString());
	}

	@Test
	void unknownTickerIs404() throws Exception {
		given(this.stockService.getQuote("NOPE")).willThrow(new StockNotFoundException("NOPE"));
		this.mockMvc.perform(get("/api/stocks/NOPE"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("No stock data found for ticker 'NOPE'"));
	}

	@Test
	void upstreamErrorIs502() throws Exception {
		given(this.stockService.getQuote("AAPL")).willThrow(new UpstreamServiceException("Yahoo returned HTTP 500"));
		this.mockMvc.perform(get("/api/stocks/AAPL"))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.title").value("Upstream error"));
	}

	@Test
	void upstreamTimeoutIs504() throws Exception {
		given(this.stockService.getQuote("AAPL"))
			.willThrow(new UpstreamTimeoutException("timed out", new java.net.SocketTimeoutException()));
		this.mockMvc.perform(get("/api/stocks/AAPL"))
			.andExpect(status().isGatewayTimeout())
			.andExpect(jsonPath("$.title").value("Upstream timeout"));
	}

	@Test
	void missingTickerIs404() throws Exception {
		this.mockMvc.perform(get("/api/stocks/")).andExpect(status().isNotFound());
	}

}
