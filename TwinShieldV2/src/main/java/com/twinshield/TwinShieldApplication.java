package com.twinshield;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TwinShieldApplication {
    public static void main(String[] args) {
        SpringApplication.run(TwinShieldApplication.class, args);
        System.out.println("\n==========================================");
        System.out.println("  TwinShield v2.0 CTI System RUNNING");
        System.out.println("  http://localhost:8080");
        System.out.println("==========================================\n");
    }
}
