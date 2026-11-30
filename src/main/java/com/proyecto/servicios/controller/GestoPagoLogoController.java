package com.proyecto.servicios.controller;

import com.proyecto.servicios.service.LogoProveedorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/**
 * Entrega la imagen del proveedor. Es el unico GET con parametro en la ruta porque los widgets de imagen
 * de los clientes (Image.network) solo pueden pedir un recurso por URL.
 */
@RestController
@RequestMapping("/gestopago/logos")
@Tag(name = "GestoPago", description = "Catalogo de productos de GestoPago (PuntoRed)")
public class GestoPagoLogoController {

    private final LogoProveedorService logoProveedorService;

    public GestoPagoLogoController(LogoProveedorService logoProveedorService) {
        this.logoProveedorService = logoProveedorService;
    }

    @GetMapping("/{idServicio}")
    @Operation(summary = "Logotipo del proveedor (404 si no hay imagen para ese servicio)")
    public ResponseEntity<Resource> obtenerLogo(@PathVariable Integer idServicio) {
        return logoProveedorService.buscar(idServicio)
                .map(logo -> ResponseEntity.ok()
                        .contentType(logo.tipo())
                        .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
                        .body(logo.recurso()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
