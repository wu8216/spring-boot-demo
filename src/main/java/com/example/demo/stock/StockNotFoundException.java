package com.example.demo.stock;

public class StockNotFoundException extends RuntimeException {

	public StockNotFoundException(String ticker) {
		super("No stock data found for ticker '" + ticker + "'");
	}

}
