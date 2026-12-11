package com.example.demo.stock;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class YahooFinanceClientTests {

	private static final String BASE = "https://yahoo.test";

	private MockRestServiceServer server;

	private YahooFinanceClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
		this.server = MockRestServiceServer.bindTo(builder).build();
		this.client = new YahooFinanceClient(builder.build());
	}

	private void expect(String ticker, org.springframework.test.web.client.ResponseCreator response) {
		this.server.expect(requestTo(BASE + "/v8/finance/chart/" + ticker + "?range=1mo&interval=1d"))
			.andExpect(method(HttpMethod.GET))
			.andRespond(response);
	}

	private static org.springframework.test.web.client.ResponseCreator json(String body) {
		return withSuccess(body, MediaType.APPLICATION_JSON);
	}

	@Test
	void parsesChartResponse() {
		expect("AAPL", withSuccess(new ClassPathResource("yahoo/aapl-chart.json"), MediaType.APPLICATION_JSON));

		YahooChartResponse.Result result = this.client.fetchChart("AAPL");

		assertThat(result.meta().symbol()).isEqualTo("AAPL");
		assertThat(result.meta().regularMarketPrice()).isEqualTo(338.65);
		assertThat(result.meta().exchangeTimezoneName()).isEqualTo("America/New_York");
		assertThat(result.timestamp()).hasSize(4);
		assertThat(result.indicators().quote().get(0).close()).containsExactly(330.0, 335.5, null, 338.65);
		this.server.verify();
	}

	@Test
	void encodesSpecialCharactersInTicker() {
		expect("%5EGSPC", withSuccess(new ClassPathResource("yahoo/aapl-chart.json"), MediaType.APPLICATION_JSON));
		assertThat(this.client.fetchChart("^GSPC")).isNotNull();
		this.server.verify();
	}

	@Test
	void http404MeansUnknownTicker() {
		expect("NOPE", withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
			.body("{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\",\"description\":\"No data found\"}}}"));
		assertThatExceptionOfType(StockNotFoundException.class).isThrownBy(() -> this.client.fetchChart("NOPE"))
			.withMessageContaining("NOPE");
	}

	@Test
	void notFoundErrorInSuccessfulResponseMeansUnknownTicker() {
		expect("NOPE", json("{\"chart\":{\"result\":[],\"error\":{\"code\":\"Not Found\",\"description\":\"x\"}}}"));
		assertThatExceptionOfType(StockNotFoundException.class).isThrownBy(() -> this.client.fetchChart("NOPE"));
	}

	@Test
	void serverErrorIsUpstreamError() {
		expect("AAPL", withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("HTTP 500");
	}

	@Test
	void rateLimitIsUpstreamError() {
		expect("AAPL", withStatus(HttpStatus.TOO_MANY_REQUESTS));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("HTTP 429");
	}

	@Test
	void socketTimeoutIsUpstreamTimeout() {
		expect("AAPL", withException(new SocketTimeoutException("read timed out")));
		assertThatExceptionOfType(UpstreamTimeoutException.class).isThrownBy(() -> this.client.fetchChart("AAPL"));
	}

	@Test
	void httpClientTimeoutIsUpstreamTimeout() {
		expect("AAPL", withException(new HttpTimeoutException("request timed out")));
		assertThatExceptionOfType(UpstreamTimeoutException.class).isThrownBy(() -> this.client.fetchChart("AAPL"));
	}

	@Test
	void connectionFailureIsUpstreamError() {
		expect("AAPL", withException(new IOException("connection refused")));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.isNotInstanceOf(UpstreamTimeoutException.class)
			.withMessageContaining("Could not reach");
	}

	@Test
	void malformedJsonIsUpstreamError() {
		expect("AAPL", json("{not json"));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("Unreadable");
	}

	@Test
	void emptyBodyIsUpstreamError() {
		expect("AAPL", json("{}"));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("Empty response");
	}

	@Test
	void nullResultWithoutErrorIsUpstreamError() {
		expect("AAPL", json("{\"chart\":{\"result\":null,\"error\":null}}"));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("no chart data");
	}

	@Test
	void otherYahooErrorIsUpstreamError() {
		expect("AAPL", json("{\"chart\":{\"result\":null,\"error\":{\"code\":\"Bad Request\",\"description\":\"Invalid range\"}}}"));
		assertThatExceptionOfType(UpstreamServiceException.class).isThrownBy(() -> this.client.fetchChart("AAPL"))
			.withMessageContaining("Invalid range");
	}

}
