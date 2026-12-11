package com.example.demo.stock;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Tickers {

	public static final int MAX_LENGTH = 10;

	private static final Pattern VALID = Pattern.compile("[A-Z0-9.\\-^=]{1," + MAX_LENGTH + "}");

	private Tickers() {
	}

	/** Trims and upper-cases a ticker, rejecting anything that is not a plausible symbol. */
	public static String normalize(String raw) {
		String ticker = (raw == null) ? "" : raw.trim().toUpperCase(Locale.ROOT);
		if (!VALID.matcher(ticker).matches()) {
			throw new InvalidTickerException();
		}
		return ticker;
	}

}
