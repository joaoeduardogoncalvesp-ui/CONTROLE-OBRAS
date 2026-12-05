package br.ueg.sgo;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class SgoApplication {

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
        SpringApplication.run(SgoApplication.class, args);
    }

    @PostConstruct
    void configurarFusoHorario() {
        // Datas de negócio (diárias, despesas e relatórios) seguem o horário de Brasília.
        TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
    }
}
