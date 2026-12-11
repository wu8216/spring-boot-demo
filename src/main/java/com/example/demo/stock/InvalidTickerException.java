package com.example.demo.stock;

public class InvalidTickerException extends RuntimeException {

	public InvalidTickerException() {
		super("Ticker must be 1-" + Tickers.MAX_LENGTH
				+ " characters long and contain only letters, digits, '.', '-', '^' or '='");
	}

}
