package com.example.demo.stock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = StockController.class)
class StockExceptionHandler {

	private static final Logger logger = LoggerFactory.getLogger(StockExceptionHandler.class);

	@ExceptionHandler(InvalidTickerException.class)
	ProblemDetail invalidTicker(InvalidTickerException ex) {
		return problem(HttpStatus.BAD_REQUEST, "Invalid ticker", ex);
	}

	@ExceptionHandler(StockNotFoundException.class)
	ProblemDetail notFound(StockNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, "Ticker not found", ex);
	}

	@ExceptionHandler(UpstreamTimeoutException.class)
	ProblemDetail timeout(UpstreamTimeoutException ex) {
		logger.warn(ex.getMessage());
		return problem(HttpStatus.GATEWAY_TIMEOUT, "Upstream timeout", ex);
	}

	@ExceptionHandler(UpstreamServiceException.class)
	ProblemDetail upstream(UpstreamServiceException ex) {
		logger.warn(ex.getMessage(), ex.getCause());
		return problem(HttpStatus.BAD_GATEWAY, "Upstream error", ex);
	}

	private static ProblemDetail problem(HttpStatus status, String title, Exception ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
		problem.setTitle(title);
		return problem;
	}

}
