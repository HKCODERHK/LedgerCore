package com.himanshu.ledgercore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point. @SpringBootApplication = @Configuration + @EnableAutoConfiguration + @ComponentScan.
 * Running main() starts an embedded Tomcat server on port 8080.
 */
@SpringBootApplication
public class LedgerCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(LedgerCoreApplication.class, args);
    }
}
