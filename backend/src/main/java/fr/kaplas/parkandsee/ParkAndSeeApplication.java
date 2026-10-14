package fr.kaplas.parkandsee;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class ParkAndSeeApplication {

    public static void main(String[] args) {
        SpringApplication.run(ParkAndSeeApplication.class, args);
    }
}
