package com.example.demo.stock;

import java.time.LocalDate;

public record PricePoint(LocalDate date, Double open, Double high, Double low, Double close, Long volume) {
}
