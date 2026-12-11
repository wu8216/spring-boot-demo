package com.example.demo.stock;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Latest price and one-month daily price history for a ticker")
public record StockQuote(
		@Schema(example = "AAPL") String symbol,
		@Schema(example = "Apple Inc.") String name,
		@Schema(example = "USD") String currency,
		@Schema(example = "NMS") String exchange,
		@Schema(description = "Most recent price", example = "338.65") Double price,
		@Schema(description = "Previous trading day's close", example = "335.12") Double previousClose,
		@Schema(description = "price - previousClose", example = "3.53") Double change,
		@Schema(description = "Change in percent", example = "1.05") Double changePercent,
		@Schema(description = "Time of the most recent price") Instant marketTime,
		@Schema(description = "Daily prices for the last month, oldest first") List<PricePoint> history) {
}
