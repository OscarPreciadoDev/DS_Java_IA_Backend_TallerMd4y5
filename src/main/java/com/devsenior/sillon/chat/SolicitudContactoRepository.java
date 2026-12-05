package com.devsenior.sillon.chat;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

public interface SolicitudContactoRepository
        extends JpaRepository<SolicitudContacto, Long> {

    List<SolicitudContacto>
    findBySalonIdOrderByFechaCreacionDesc(Long salonId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SolicitudContacto>
    findSolicitudContactoByIdAndSalonId(
            Long id,
            Long salonId
    );
}