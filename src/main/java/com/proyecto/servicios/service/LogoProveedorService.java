package com.proyecto.servicios.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Logotipos de proveedores.
 * 1. Primero busca un archivo local en src/main/resources/logos/{idServicio}.png (o jpg, webp).
 * 2. Si no existe local, lo descarga del endpoint oficial de GestoPago/PuntoRed:
 *    https://gestopago.portalventas.net/sistema/images/gestopago/servicios/{idServicio}.png
 *    y lo guarda en memoria para servirlo de inmediato sin volver a hacer peticiones remotas.
 * 3. Si no existe en GestoPago (404), el cliente de Flutter muestra un avatar con las iniciales del proveedor.
 */
@Service
@Slf4j
public class LogoProveedorService {

    private static final String CARPETA = "logos/";
    private static final String RUTA_PUBLICA = "/gestopago/logos/";
    private static final String URL_GESTOPAGO_LOGOS = "https://gestopago.portalventas.net/sistema/images/gestopago/servicios/";

    @Value("${gestopago.pagos.api-key:}")
    private String apiKey;

    private final Optional<GestoPagoTokenService> tokenService;
    private final Map<Integer, byte[]> cacheLogosRemotos = new ConcurrentHashMap<>();
    private final HttpClient httpClient;

    /** Logo encontrado: el recurso y su tipo de contenido. */
    public record Logo(Resource recurso, MediaType tipo) {
    }

    public LogoProveedorService(Optional<GestoPagoTokenService> tokenService) {
        this.tokenService = tokenService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public Optional<Logo> buscar(Integer idServicio) {
        if (idServicio == null || idServicio <= 0) {
            return Optional.empty();
        }

        // 1. Recursos locales (classpath)
        Optional<Logo> local = Optional.ofNullable(existente(idServicio, "png", MediaType.IMAGE_PNG))
                .or(() -> Optional.ofNullable(existente(idServicio, "jpg", MediaType.IMAGE_JPEG)))
                .or(() -> Optional.ofNullable(existente(idServicio, "jpeg", MediaType.IMAGE_JPEG)))
                .or(() -> Optional.ofNullable(existente(idServicio, "webp", MediaType.parseMediaType("image/webp"))));

        if (local.isPresent()) {
            return local;
        }

        // 2. Cache en memoria
        byte[] enCache = cacheLogosRemotos.get(idServicio);
        if (enCache != null) {
            return Optional.of(new Logo(new ByteArrayResource(enCache), MediaType.IMAGE_PNG));
        }

        // 3. Descargar desde el endpoint oficial de GestoPago
        try {
            URI uri = URI.create(URL_GESTOPAGO_LOGOS + idServicio + ".png");
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(6))
                    .GET();

            if (apiKey != null && !apiKey.isBlank()) {
                reqBuilder.header("X-API-Key", apiKey.trim());
            }

            if (tokenService != null && tokenService.isPresent()) {
                try {
                    String token = tokenService.get().obtenerTokenBearer();
                    if (token != null && !token.isBlank()) {
                        reqBuilder.header("Authorization", "Bearer " + token.trim());
                    }
                } catch (Exception e) {
                    log.debug("Token Bearer no disponible para descargar logo: {}", e.getMessage());
                }
            }

            HttpResponse<byte[]> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200 && response.body() != null && response.body().length > 0) {
                byte[] bytes = response.body();
                cacheLogosRemotos.put(idServicio, bytes);
                return Optional.of(new Logo(new ByteArrayResource(bytes), MediaType.IMAGE_PNG));
            }
        } catch (Exception e) {
            log.debug("No se pudo obtener el logo remoto para servicio {}: {}", idServicio, e.getMessage());
        }

        return Optional.empty();
    }

    /** Ruta publica del logo del servicio. */
    public String urlPara(Integer idServicio) {
        if (idServicio == null || idServicio <= 0) {
            return null;
        }
        return RUTA_PUBLICA + idServicio;
    }

    private static Logo existente(Integer idServicio, String extension, MediaType tipo) {
        Resource recurso = new ClassPathResource(CARPETA + idServicio + "." + extension);
        return recurso.exists() ? new Logo(recurso, tipo) : null;
    }
}
