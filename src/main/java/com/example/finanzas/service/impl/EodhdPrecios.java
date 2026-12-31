package com.example.finanzas.service.impl;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

/**
 * Último cierre de un ISIN en EODHD. Usa su buscador porque, a diferencia de los
 * precios en directo, dice en qué divisa está cada uno. Cada consulta gasta una del día.
 */
@Component
public class EodhdPrecios {

    /** Un mercado donde cotiza el ISIN. */
    public record Cotizacion(
            @JsonProperty("Exchange") String mercado,
            @JsonProperty("Currency") String divisa,
            @JsonProperty("ISIN") String isin,
            @JsonProperty("isPrimary") Boolean principal,
            @JsonProperty("previousClose") BigDecimal cierre,
            @JsonProperty("previousCloseDate") LocalDate fecha) {
    }

    private final RestClient cliente;
    private final String clave;

    public EodhdPrecios(@Value("${EODHD_API_KEY:}") String clave,
                        @Value("${EODHD_URL:https://eodhd.com}") String url) {
        SimpleClientHttpRequestFactory conexion = new SimpleClientHttpRequestFactory();
        conexion.setConnectTimeout(Duration.ofSeconds(5));
        conexion.setReadTimeout(Duration.ofSeconds(10));
        this.cliente = RestClient.builder().baseUrl(url).requestFactory(conexion).build();
        this.clave = clave.trim();
    }

    public boolean configurado() {
        return !clave.isEmpty();
    }

    /** Vacío si no lo conoce. Lanza RestClientException si no responde o ya no quedan consultas. */
    public List<Cotizacion> buscar(String isin) {
        // La clave va en la URL porque EODHD lo pide así: que ningún log escriba la URL.
        List<Cotizacion> lista = cliente.get()
                .uri("/api/search/{isin}?api_token={clave}&fmt=json", isin, clave)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        return lista == null ? List.of() : lista;
    }
}
