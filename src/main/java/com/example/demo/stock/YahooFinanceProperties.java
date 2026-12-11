package com.example.demo.stock;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("yahoo.finance")
public record YahooFinanceProperties(
		@DefaultValue("https://query1.finance.yahoo.com") String baseUrl,
		@DefaultValue("3s") Duration connectTimeout,
		@DefaultValue("5s") Duration readTimeout) {
}
