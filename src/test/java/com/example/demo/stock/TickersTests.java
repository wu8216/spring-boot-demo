package com.example.demo.stock;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class TickersTests {

	@ParameterizedTest
	@CsvSource({ "AAPL,AAPL", "aapl,AAPL", "'  msft  ',MSFT", "A,A", "ABCDEFGHIJ,ABCDEFGHIJ", "brk-b,BRK-B",
			"BRK.A,BRK.A", "^GSPC,^GSPC", "EURUSD=X,EURUSD=X", "7203.T,7203.T" })
	void normalizesValidTickers(String raw, String expected) {
		assertThat(Tickers.normalize(raw)).isEqualTo(expected);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t", "ABCDEFGHIJK", "AA PL", "AAPL$", "../etc", "<script>", "ÄPPLE", "AAPL/X",
			"AAPL;DROP" })
	void rejectsInvalidTickers(String raw) {
		assertThatExceptionOfType(InvalidTickerException.class).isThrownBy(() -> Tickers.normalize(raw))
			.withMessageContaining("1-10 characters");
	}

	@Test
	void maxLengthBoundary() {
		String max = "A".repeat(Tickers.MAX_LENGTH);
		assertThat(Tickers.normalize(max)).isEqualTo(max);
		assertThatExceptionOfType(InvalidTickerException.class).isThrownBy(() -> Tickers.normalize(max + "A"));
	}

}
