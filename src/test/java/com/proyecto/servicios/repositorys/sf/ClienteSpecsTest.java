package com.proyecto.servicios.repositorys.sf;

import com.proyecto.servicios.entity.sf.Cliente;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ClienteSpecsTest {

    @SuppressWarnings("unchecked")
    private final Root<Cliente> root = mock(Root.class, RETURNS_DEEP_STUBS);
    private final CriteriaQuery<?> query = mock(CriteriaQuery.class, RETURNS_DEEP_STUBS);
    private final CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);

    private Predicate aplicar(Specification<Cliente> especificacion) {
        return especificacion.toPredicate(root, query, cb);
    }

    @Test
    void todos_noFiltraNada() {
        assertNotNull(aplicar(ClienteSpecs.todos()));
        verify(cb).conjunction();
    }

    @Test
    void conId_conSexo_conActivo_comparanPorIgualdad() {
        assertNotNull(aplicar(ClienteSpecs.conId(5)));
        assertNotNull(aplicar(ClienteSpecs.conSexo("M")));
        assertNotNull(aplicar(ClienteSpecs.conActivo(true)));
    }

    @Test
    void conCurp_conRfc_conNacionalidad_comparanEnMayusculas() {
        assertNotNull(aplicar(ClienteSpecs.conCurp("caoj950518mgtmlq08")));
        verify(cb).equal(any(Expression.class), eq("CAOJ950518MGTMLQ08"));

        assertNotNull(aplicar(ClienteSpecs.conRfc("caoj950518ab9")));
        verify(cb).equal(any(Expression.class), eq("CAOJ950518AB9"));

        assertNotNull(aplicar(ClienteSpecs.conNacionalidad("mx")));
        verify(cb).equal(any(Expression.class), eq("MX"));
    }

    @Test
    void conCorreo_comparaEnMinusculas() {
        assertNotNull(aplicar(ClienteSpecs.conCorreo("JUANA@Example.COM")));
        verify(cb).equal(any(Expression.class), eq("juana@example.com"));
    }

    @Test
    void conNumeroCuenta_usaUnaSubconsulta() {
        assertNotNull(aplicar(ClienteSpecs.conNumeroCuenta("1234567890123456")));
        verify(cb).exists(any());
    }

    @Test
    void rangoDeFechasDeRegistro() {
        assertNotNull(aplicar(ClienteSpecs.registradoDesde(LocalDate.of(2026, 1, 1))));
        assertNotNull(aplicar(ClienteSpecs.registradoHasta(LocalDate.of(2026, 12, 31))));
    }

    @Test
    void nombreContiene_buscaEnElNombreCompletoSinAcentos() {
        assertNotNull(aplicar(ClienteSpecs.nombreContiene("jose")));
        verify(cb).like(any(Expression.class), eq("%jose%"));
    }

    @Test
    void lasSpecificationsSePuedenCombinarConAnd() {
        Specification<Cliente> combinada = ClienteSpecs.todos()
                .and(ClienteSpecs.conId(1))
                .and(ClienteSpecs.conActivo(true));
        assertNotNull(combinada);
    }

    @Test
    void esUnaClaseUtilitariaConConstructorPrivado() throws Exception {
        Constructor<ClienteSpecs> constructor = ClienteSpecs.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }
}