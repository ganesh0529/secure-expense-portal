package com.example.expenseportal;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ExpensePortalApplication {

    public static void main(String[] args) {
        SpringApplication.run(ExpensePortalApplication.class, args);
    }
}
