package com.udla.estrategiapruebas.transacciones;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** Rango cerrado [desde, hasta]: "Between" de Spring Data incluye ambos extremos. */
    List<Transaction> findByCreatedAtBetweenOrderByCreatedAtAsc(LocalDateTime desde, LocalDateTime hasta);

    /** Igual que el anterior pero filtrando por cuenta. */
    List<Transaction> findByAccountIdAndCreatedAtBetweenOrderByCreatedAtAsc(
            String accountId, LocalDateTime desde, LocalDateTime hasta);

    /**
     * Rango semiabierto [desde, hasta): util para reportes por dia o por mes,
     * porque el limite superior es el inicio del periodo siguiente y no se
     * cuenta dos veces una transaccion que cae justo en medianoche.
     */
    @Query("""
            select t from Transaction t
            where t.createdAt >= :desde and t.createdAt < :hasta
            order by t.createdAt asc
            """)
    List<Transaction> buscarEnPeriodo(@Param("desde") LocalDateTime desde,
                                      @Param("hasta") LocalDateTime hasta);

    @Query("""
            select sum(t.amount) from Transaction t
            where t.accountId = :cuenta and t.createdAt >= :desde and t.createdAt < :hasta
            """)
    BigDecimal sumarMontos(@Param("cuenta") String accountId,
                           @Param("desde") LocalDateTime desde,
                           @Param("hasta") LocalDateTime hasta);

    /** Total de una cuenta en [desde, hasta); 0 si no hay movimientos. */
    default BigDecimal totalPorCuentaEnPeriodo(String accountId, LocalDateTime desde, LocalDateTime hasta) {
        BigDecimal total = sumarMontos(accountId, desde, hasta);
        return total == null ? BigDecimal.ZERO : total;
    }
}
