package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.exception.clientes.CuentaNoEncontradaException;
import com.proyecto.servicios.exception.clientes.ValidacionNegocioException;
import com.proyecto.servicios.model.CuentaResponse;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.service.Impl.CuentaServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CuentaServiceImplTest {

    private static final String NUMERO = "1234567890123456";

    @Mock
    private CuentaRepository cuentaRepository;

    @InjectMocks
    private CuentaServiceImpl service;

    private Cuenta cuenta(double saldo, String estatus) {
        Cliente cliente = new Cliente();
        cliente.setId(7);
        Cuenta cuenta = new Cuenta();
        cuenta.setId(1);
        cuenta.setCliente(cliente);
        cuenta.setNumeroCuenta(NUMERO);
        cuenta.setSaldo(saldo);
        cuenta.setEstatus(estatus);
        return cuenta;
    }

    @Test
    void obtenerPorNumeroCuenta_devuelveLosDatosDeLaCuenta() {
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.of(cuenta(100.0, "ACTIVA")));

        CuentaResponse r = service.obtenerPorNumeroCuenta("  " + NUMERO + " ");

        assertEquals(NUMERO, r.getNumeroCuenta());
        assertEquals(100.0, r.getSaldo());
        assertEquals("ACTIVA", r.getEstatus());
        assertEquals(7, r.getClienteId());
    }

    @Test
    void obtenerPorNumeroCuenta_noExiste_lanzaExcepcion() {
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.empty());
        assertThrows(CuentaNoEncontradaException.class, () -> service.obtenerPorNumeroCuenta(NUMERO));
    }

    @Test
    void obtenerPorNumeroCuenta_nulo_seTrataComoVacio() {
        when(cuentaRepository.findByNumeroCuenta("")).thenReturn(Optional.empty());
        assertThrows(CuentaNoEncontradaException.class, () -> service.obtenerPorNumeroCuenta(null));
    }

    @Test
    void obtenerActivas_convierteCadaCuenta() {
        when(cuentaRepository.findByEstatus("ACTIVA")).thenReturn(List.of(cuenta(10.0, "ACTIVA")));

        List<CuentaResponse> r = service.obtenerActivas();

        assertEquals(1, r.size());
        assertEquals(NUMERO, r.get(0).getNumeroCuenta());
    }

    @Test
    void consultarSaldo_devuelveElSaldo() {
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.of(cuenta(250.5, "ACTIVA")));
        assertEquals(250.5, service.consultarSaldo(NUMERO));
    }

    @Test
    void abonarSaldo_sumaElMontoConDosDecimales() {
        Cuenta existente = cuenta(100.0, "ACTIVA");
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.of(existente));
        when(cuentaRepository.findByIdForUpdate(1)).thenReturn(Optional.of(existente));

        CuentaResponse r = service.abonarSaldo(NUMERO, new BigDecimal("50.255"));

        assertEquals(150.26, r.getSaldo());
        verify(cuentaRepository).save(existente);
    }

    @Test
    void abonarSaldo_saldoNulo_seTomaComoCero() {
        Cuenta existente = cuenta(0.0, "ACTIVA");
        existente.setSaldo(null);
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.of(existente));
        when(cuentaRepository.findByIdForUpdate(1)).thenReturn(Optional.empty());

        CuentaResponse r = service.abonarSaldo(NUMERO, new BigDecimal("20"));

        assertEquals(20.0, r.getSaldo());
    }

    @Test
    void abonarSaldo_cuentaInactiva_noGuarda() {
        Cuenta existente = cuenta(100.0, "INACTIVA");
        when(cuentaRepository.findByNumeroCuenta(NUMERO)).thenReturn(Optional.of(existente));
        when(cuentaRepository.findByIdForUpdate(1)).thenReturn(Optional.of(existente));

        assertThrows(ValidacionNegocioException.class, () -> service.abonarSaldo(NUMERO, BigDecimal.TEN));
        verify(cuentaRepository, never()).save(any());
    }
}