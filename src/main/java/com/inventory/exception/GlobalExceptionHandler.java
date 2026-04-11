package com.inventory.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import java.util.LinkedHashMap;
import java.util.Map;

@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public Object handleException(Exception ex, HttpServletRequest request) {
        logger.error("DIAGNOSTIC - Global Error caught: ", ex);

        String requestUri = request != null ? request.getRequestURI() : "";
        if (requestUri.startsWith("/api/")) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("status", "failed");
            error.put("message", ex.getMessage() != null ? ex.getMessage() : "Unexpected server error");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }

        ModelAndView mav = new ModelAndView("error");
        mav.addObject("error",
                "DIAGNOSTIC ERROR -> Class: " + ex.getClass().getName() + " | Message: " + ex.getMessage());
        return mav;
    }
}
