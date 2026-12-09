package com.udla.estrategiapruebas.comisiones;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;

/** Implementacion simple para que la aplicacion arranque; en pruebas se usa un mock. */
@Component
public class InMemoryCommissionLedger implements CommissionLedger {

    public record Registro(String vendedorId, BigDecimal montoVenta, BigDecimal comision) { }

    private final List<Registro> registros = new CopyOnWriteArrayList<>();

    @Override
    public void registrar(String vendedorId, BigDecimal montoVenta, BigDecimal comision) {
        registros.add(new Registro(vendedorId, montoVenta, comision));
    }

    public List<Registro> registros() {
        return List.copyOf(registros);
    }
}
