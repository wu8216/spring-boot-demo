package com.example.demo.stock;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class YahooFinanceClient {

	private static final String CHART_URI = "/v8/finance/chart/{ticker}?range=1mo&interval=1d";

	private final RestClient restClient;

	public YahooFinanceClient(RestClient yahooRestClient) {
		this.restClient = yahooRestClient;
	}

	public YahooChartResponse.Result fetchChart(String ticker) {
		YahooChartResponse response;
		try {
			response = this.restClient.get()
				.uri(CHART_URI, ticker)
				.retrieve()
				.onStatus((status) -> status.isSameCodeAs(HttpStatus.NOT_FOUND), (request, res) -> {
					throw new StockNotFoundException(ticker);
				})
				.onStatus(HttpStatusCode::isError, (request, res) -> {
					throw new UpstreamServiceException(
							"Yahoo Finance returned HTTP " + res.getStatusCode().value() + " for " + ticker);
				})
				.body(YahooChartResponse.class);
		}
		catch (ResourceAccessException ex) {
			if (isTimeout(ex)) {
				throw new UpstreamTimeoutException("Yahoo Finance timed out for " + ticker, ex);
			}
			throw new UpstreamServiceException("Could not reach Yahoo Finance", ex);
		}
		catch (RestClientException ex) {
			throw new UpstreamServiceException("Unreadable response from Yahoo Finance for " + ticker, ex);
		}
		return firstResult(ticker, response);
	}

	private static YahooChartResponse.Result firstResult(String ticker, YahooChartResponse response) {
		if (response == null || response.chart() == null) {
			throw new UpstreamServiceException("Empty response from Yahoo Finance for " + ticker);
		}
		YahooChartResponse.Chart chart = response.chart();
		if (chart.result() == null || chart.result().isEmpty() || chart.result().get(0) == null) {
			YahooChartResponse.Error error = chart.error();
			if (error != null && "Not Found".equalsIgnoreCase(error.code())) {
				throw new StockNotFoundException(ticker);
			}
			String detail = (error != null) ? error.description() : "no chart data";
			throw new UpstreamServiceException("Yahoo Finance returned " + detail + " for " + ticker);
		}
		return chart.result().get(0);
	}

	private static boolean isTimeout(Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
				return true;
			}
		}
		return false;
	}

}
