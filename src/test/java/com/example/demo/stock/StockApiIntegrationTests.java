package com.example.demo.stock;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end through the real HTTP client against a local fake Yahoo server. */
@SpringBootTest
@AutoConfigureMockMvc
class StockApiIntegrationTests {

	private static final AtomicReference<String> lastUserAgent = new AtomicReference<>();

	private static final HttpServer yahoo = startFakeYahoo();

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void yahooProperties(DynamicPropertyRegistry registry) {
		registry.add("yahoo.finance.base-url", () -> "http://localhost:" + yahoo.getAddress().getPort());
		registry.add("yahoo.finance.read-timeout", () -> "300ms");
	}

	@AfterAll
	static void stopFakeYahoo() {
		yahoo.stop(0);
	}

	private static HttpServer startFakeYahoo() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.setExecutor(Executors.newCachedThreadPool());
			server.createContext("/v8/finance/chart/", StockApiIntegrationTests::handle);
			server.start();
			return server;
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static void handle(HttpExchange exchange) throws IOException {
		lastUserAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
		String path = exchange.getRequestURI().getPath();
		if (path.endsWith("/SLOW")) {
			try {
				Thread.sleep(1500);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
		}
		if (path.endsWith("/MISSING")) {
			respond(exchange, 404,
					"{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\",\"description\":\"No data\"}}}"
						.getBytes(StandardCharsets.UTF_8));
			return;
		}
		try (InputStream fixture = StockApiIntegrationTests.class.getResourceAsStream("/yahoo/aapl-chart.json")) {
			respond(exchange, 200, fixture.readAllBytes());
		}
	}

	private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		try {
			exchange.sendResponseHeaders(status, body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		}
		catch (IOException ex) {
			// client already gave up (timeout test)
		}
	}

	@Test
	void returnsQuoteFromYahoo() throws Exception {
		this.mockMvc.perform(get("/api/stocks/aapl"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.symbol").value("AAPL"))
			.andExpect(jsonPath("$.price").value(338.65))
			.andExpect(jsonPath("$.previousClose").value(335.5))
			.andExpect(jsonPath("$.history.length()").value(3));
		assertThat(lastUserAgent.get()).startsWith("Mozilla/5.0");
	}

	@Test
	void unknownTickerIs404() throws Exception {
		this.mockMvc.perform(get("/api/stocks/MISSING")).andExpect(status().isNotFound());
	}

	@Test
	void slowYahooIs504() throws Exception {
		this.mockMvc.perform(get("/api/stocks/SLOW")).andExpect(status().isGatewayTimeout());
	}

	@Test
	void openApiDocumentsStockEndpoint() throws Exception {
		this.mockMvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/stocks/{ticker}'].get.summary").exists())
			.andExpect(jsonPath("$.paths['/api/stocks/{ticker}'].get.responses['504']").exists());
	}

	@Test
	void swaggerUiIsAvailable() throws Exception {
		this.mockMvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
	}

	@Test
	void servesStockUi() throws Exception {
		this.mockMvc.perform(get("/")).andExpect(forwardedUrl("index.html"));
		this.mockMvc.perform(get("/index.html"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Stock Price Lookup")));
	}

}
