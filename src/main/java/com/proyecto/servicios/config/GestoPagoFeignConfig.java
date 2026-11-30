package com.proyecto.servicios.config;

import com.proyecto.servicios.client.GestoPagoFeignErrorDecoder;
import feign.Client;
import feign.Logger;
import feign.Request;
import feign.codec.ErrorDecoder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.security.KeyStore;
import java.util.concurrent.TimeUnit;

/**
 * Configuracion comun para los clientes Feign de GestoPago (autenticacion, catalogo y pagos).
 * NO lleva @Configuration a nivel de clase a proposito: se usa como
 * "configuration = GestoPagoFeignConfig.class" dentro de cada @FeignClient.
 * Incluye soporte de SSL/TLS (TLSv1.3) y TrustStore configurables desde properties.
 */
@Slf4j
public class GestoPagoFeignConfig {

    @Value("${gestopago.client.connect-timeout-ms:5000}")
    private long connectTimeoutMs;

    @Value("${gestopago.client.read-timeout-ms:15000}")
    private long readTimeoutMs;

    @Value("${gestopago.ssl.enabled:true}")
    private boolean sslEnabled;

    @Value("${gestopago.ssl.protocol:TLSv1.3}")
    private String sslProtocol;

    @Value("${gestopago.ssl.trust-store:classpath:truststore.p12}")
    private String trustStorePath;

    @Value("${gestopago.ssl.trust-store-password:changeit}")
    private String trustStorePassword;

    @Value("${gestopago.ssl.trust-store-type:PKCS12}")
    private String trustStoreType;

    private final ResourceLoader resourceLoader;

    public GestoPagoFeignConfig(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Bean
    public Client feignClient() {
        if (!sslEnabled) {
            return new Client.Default(null, null);
        }
        try {
            SSLContext sslContext = SSLContext.getInstance(sslProtocol != null ? sslProtocol : "TLSv1.3");
            TrustManagerFactory tmf = null;

            if (trustStorePath != null && !trustStorePath.isBlank()) {
                Resource resource = resourceLoader.getResource(trustStorePath);
                if (resource.exists()) {
                    KeyStore trustStore = KeyStore.getInstance(trustStoreType != null ? trustStoreType : "PKCS12");
                    try (InputStream in = resource.getInputStream()) {
                        trustStore.load(in, trustStorePassword != null ? trustStorePassword.toCharArray() : null);
                    }
                    tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                    tmf.init(trustStore);
                    log.info("TrustStore cargado exitosamente para clientes GestoPago desde: {}", trustStorePath);
                }
            }

            sslContext.init(null, tmf != null ? tmf.getTrustManagers() : null, null);
            SSLSocketFactory socketFactory = sslContext.getSocketFactory();
            return new Client.Default(socketFactory, null);
        } catch (Exception e) {
            log.warn("No se pudo inicializar SSLContext personalizado para Feign (usando default): {}", e.getMessage());
            return new Client.Default(null, null);
        }
    }

    @Bean
    public ErrorDecoder errorDecoder() {
        return new GestoPagoFeignErrorDecoder();
    }

    @Bean
    public Logger.Level feignLoggerLevel() {
        return Logger.Level.NONE;
    }

    @Bean
    public Request.Options options() {
        return new Request.Options(
                connectTimeoutMs, TimeUnit.MILLISECONDS,
                readTimeoutMs, TimeUnit.MILLISECONDS,
                true);
    }
}