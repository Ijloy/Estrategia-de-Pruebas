package com.udla.estrategiapruebas.comisiones;

import java.math.BigDecimal;

/**
 * Puerto de salida donde se registran las comisiones calculadas
 * (base de datos, cola, otro servicio...). En las pruebas unitarias se
 * reemplaza con un mock de Mockito.
 */
public interface CommissionLedger {

    void registrar(String vendedorId, BigDecimal montoVenta, BigDecimal comision);
}
