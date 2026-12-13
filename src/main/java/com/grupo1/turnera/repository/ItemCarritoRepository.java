package com.grupo1.turnera.repository;

import com.grupo1.turnera.model.ItemCarrito;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

@Repository
public interface ItemCarritoRepository extends JpaRepository<ItemCarrito, Long> {
  @Query("""
    SELECT i.carrito.paciente.id
    FROM ItemCarrito i
    WHERE i.id = :itemId
    """)
Optional<Long> findPacienteIdByItemId(
        @Param("itemId") Long itemId
);
}
