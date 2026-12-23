package cl.baldovinos.flotas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FlotasLiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(FlotasLiteApplication.class, args);
    }
}
