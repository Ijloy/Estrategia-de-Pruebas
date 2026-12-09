package com.udla.estrategiapruebas.comisiones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import org.springframework.stereotype.Service;

/**
 * Calcula la comision de una venta por tramos.
 *
 * <ul>
 *   <li>monto &lt;= 1.000,00                 → 1 %</li>
 *   <li>1.000,00 &lt; monto &lt;= 5.000,00    → 1,5 %</li>
 *   <li>monto &gt; 5.000,00                  → 2 %</li>
 * </ul>
 * El porcentaje del tramo se aplica al monto completo y el resultado se
 * redondea a 2 decimales con HALF_UP. Un monto negativo o nulo lanza
 * {@link IllegalArgumentException}.
 */
@Service
public class CommissionService {

    static final BigDecimal LIMITE_TRAMO_1 = new BigDecimal("1000.00");
    static final BigDecimal LIMITE_TRAMO_2 = new BigDecimal("5000.00");

    static final BigDecimal TASA_TRAMO_1 = new BigDecimal("0.01");
    static final BigDecimal TASA_TRAMO_2 = new BigDecimal("0.015");
    static final BigDecimal TASA_TRAMO_3 = new BigDecimal("0.02");

    private final CommissionLedger ledger;

    public CommissionService(CommissionLedger ledger) {
        this.ledger = Objects.requireNonNull(ledger, "ledger");
    }

    /** Calcula la comision sin efectos secundarios. */
    public BigDecimal calcular(BigDecimal monto) {
        if (monto == null) {
            throw new IllegalArgumentException("El monto es obligatorio");
        }
        if (monto.signum() < 0) {
            throw new IllegalArgumentException("El monto no puede ser negativo: " + monto);
        }
        return monto.multiply(tasaPara(monto)).setScale(2, RoundingMode.HALF_UP);
    }

    /** Calcula la comision y la registra en el libro de comisiones del vendedor. */
    public BigDecimal calcularYRegistrar(String vendedorId, BigDecimal monto) {
        if (vendedorId == null || vendedorId.isBlank()) {
            throw new IllegalArgumentException("El vendedor es obligatorio");
        }
        BigDecimal comision = calcular(monto);
        ledger.registrar(vendedorId, monto, comision);
        return comision;
    }

    BigDecimal tasaPara(BigDecimal monto) {
        if (monto.compareTo(LIMITE_TRAMO_1) <= 0) {
            return TASA_TRAMO_1;
        }
        if (monto.compareTo(LIMITE_TRAMO_2) <= 0) {
            return TASA_TRAMO_2;
        }
        return TASA_TRAMO_3;
    }
}
