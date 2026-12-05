package com.devsenior.sillon.publico;

import com.devsenior.sillon.compartido.excepciones.RecursoNoEncontradoException;
import com.devsenior.sillon.publico.dto.CatalogoPublicoResponse;
import com.devsenior.sillon.publico.dto.ServicioPublicoResponse;
import com.devsenior.sillon.publico.dto.EstilistaPublicoResponse;
import com.devsenior.sillon.publico.dto.DatosChatbot;
import com.devsenior.sillon.salon.Salon;
import com.devsenior.sillon.salon.SalonRepository;
import com.devsenior.sillon.salon.ConfiguracionSalon;
import com.devsenior.sillon.servicio.Servicio;
import com.devsenior.sillon.servicio.ServicioRepository;
import com.devsenior.sillon.usuario.Usuario;
import com.devsenior.sillon.usuario.UsuarioRepository;
import com.devsenior.sillon.usuario.Rol;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CatalogoService {

    private static final Locale LOCALE_COLOMBIA =
            Locale.forLanguageTag("es-CO");

    private final SalonRepository salonRepository;
    private final ServicioRepository servicioRepository;
    private final UsuarioRepository usuarioRepository;

    public CatalogoService(
            SalonRepository salonRepository,
            ServicioRepository servicioRepository,
            UsuarioRepository usuarioRepository) {

        this.salonRepository = salonRepository;
        this.servicioRepository = servicioRepository;
        this.usuarioRepository = usuarioRepository;
    }

    // Obtener catálogo público del salón
    public CatalogoPublicoResponse obtenerCatalogo(String slug) {

        Salon salon = salonRepository.findBySlug(slug)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Salón no encontrado"
                ));

        List<ServicioPublicoResponse> servicios =
                servicioRepository
                        .findBySalonIdAndActivoTrue(salon.getId())
                        .stream()
                        .map(this::mapearServicio)
                        .toList();

        List<EstilistaPublicoResponse> estilistas =
                usuarioRepository
                        .findBySalonIdAndRolAndActivoTrue(
                                salon.getId(),
                                Rol.ESTILISTA
                        )
                        .stream()
                        .map(this::mapearEstilista)
                        .toList();

        return new CatalogoPublicoResponse(
                salon.getNombre(),
                salon.getSlug(),
                salon.getCiudad(),
                salon.getDireccion(),
                salon.getTelefono(),
                construirHorario(salon.getConfiguracion()),
                servicios,
                estilistas
        );
    }

    // Obtener datos verificados para el chatbot
    public DatosChatbot obtenerDatosChatbot(String slug) {

        Salon salon = salonRepository.findBySlug(slug)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Salón no encontrado"
                ));

        List<Servicio> servicios = servicioRepository
                .findBySalonIdAndActivoTrue(salon.getId());

        String direccion = salon.getDireccion()
                + ", " + salon.getCiudad();

        return new DatosChatbot(
                salon.getId(),
                salon.getNombre(),
                direccion,
                construirHorario(salon.getConfiguracion()),
                construirCatalogo(servicios)
        );
    }

    // Construir catálogo de conocimiento para el chatbot
    private String construirCatalogo(List<Servicio> servicios) {

        if (servicios.isEmpty()) {
            return "No hay servicios activos disponibles.";
        }

        NumberFormat formatoPrecio =
                NumberFormat.getIntegerInstance(LOCALE_COLOMBIA);

        return servicios.stream()
                .map(servicio -> String.format(
                        "%s (%d minutos) - $%s",
                        servicio.getNombre(),
                        servicio.getDuracionMinutos(),
                        formatoPrecio.format(servicio.getPrecio())
                ))
                .collect(Collectors.joining("\n"));
    }

    // Convertir servicio a DTO público
    private ServicioPublicoResponse mapearServicio(
            Servicio servicio) {

        return new ServicioPublicoResponse(
                servicio.getId(),
                servicio.getNombre(),
                servicio.getDescripcion(),
                servicio.getDuracionMinutos(),
                servicio.getPrecio()
        );
    }

    // Convertir estilista a DTO público
    private EstilistaPublicoResponse mapearEstilista(
            Usuario estilista) {

        List<Long> servicioIds = estilista.getServicios()
                .stream()
                .filter(Servicio::isActivo)
                .filter(servicio -> servicio.getSalon().getId()
                        .equals(estilista.getSalon().getId()))
                .map(Servicio::getId)
                .sorted()
                .toList();

        return new EstilistaPublicoResponse(
                estilista.getId(),
                estilista.getNombre(),
                servicioIds
        );
    }

    // Construir horario público del salón
    private String construirHorario(
            ConfiguracionSalon configuracion) {

        String dias = configuracion.isAbreDomingos()
                ? "Lunes a domingo"
                : "Lunes a sábado";

        return dias + " de "
                + configuracion.getHoraApertura()
                + " a "
                + configuracion.getHoraCierre();
    }
}