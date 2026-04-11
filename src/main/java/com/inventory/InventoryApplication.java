package com.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.context.ServletWebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class InventoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryApplication.class, args);
    }

    @EventListener
    public void onApplicationReady(ServletWebServerInitializedEvent event) {
        int port = event.getWebServer().getPort();
        String contextPath = event.getApplicationContext()
                .getEnvironment()
                .getProperty("server.servlet.context-path", "");

        if (!contextPath.isEmpty() && !contextPath.startsWith("/")) {
            contextPath = "/" + contextPath;
        }

        String url = "http://localhost:" + port + (contextPath.isEmpty() ? "/" : contextPath);
        System.out.println("\n\n\n\n============================================\n");
        System.out.println("Open SmartInv  : " + url);
        System.out.println("\n============================================\n");

    }
}
    