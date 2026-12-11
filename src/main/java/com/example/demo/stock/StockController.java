package com.example.demo.stock;

import java.time.Duration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.CacheControl;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stocks")
@Tag(name = "Stocks", description = "Stock quotes and one-month price history from Yahoo Finance")
public class StockController {

	static final Duration CLIENT_CACHE = Duration.ofSeconds(60);

	private final StockService stockService;

	public StockController(StockService stockService) {
		this.stockService = stockService;
	}

	@GetMapping("/{ticker}")
	@Operation(summary = "Get the latest price and one-month daily price history for a ticker")
	@ApiResponse(responseCode = "200", description = "Quote found",
			content = @Content(schema = @Schema(implementation = StockQuote.class)))
	@ApiResponse(responseCode = "400", description = "Invalid ticker", content = @Content(
			mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "Unknown ticker", content = @Content(
			mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "502", description = "Yahoo Finance returned an error or unusable data",
			content = @Content(mediaType = "application/problem+json",
					schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "504", description = "Yahoo Finance timed out", content = @Content(
			mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	public ResponseEntity<StockQuote> getQuote(@Parameter(description = "Ticker symbol, e.g. AAPL, BRK-B, ^GSPC",
			example = "AAPL") @PathVariable String ticker) {
		StockQuote quote = this.stockService.getQuote(Tickers.normalize(ticker));
		return ResponseEntity.ok().cacheControl(CacheControl.maxAge(CLIENT_CACHE).cachePublic()).body(quote);
	}

}
