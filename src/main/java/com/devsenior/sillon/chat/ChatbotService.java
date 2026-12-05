package com.devsenior.sillon.chat;

import com.devsenior.sillon.chat.dto.ChatIA;
import com.devsenior.sillon.chat.dto.ChatRequest;
import com.devsenior.sillon.chat.dto.ChatResponse;
import com.devsenior.sillon.chat.dto.TurnoChat;

import com.devsenior.sillon.ia.AsistenteIA;
import com.devsenior.sillon.ia.BibliotecaPrompts;
import com.devsenior.sillon.ia.CreditoService;
import com.devsenior.sillon.ia.LectorJsonIA;
import com.devsenior.sillon.ia.RespuestaIA;
import com.devsenior.sillon.ia.RespuestaIAInvalidaException;
import com.devsenior.sillon.ia.dto.FacturaIA;

import com.devsenior.sillon.publico.CatalogoService;
import com.devsenior.sillon.publico.dto.DatosChatbot;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChatbotService {

    private static final List<String> PALABRAS_PROHIBIDAS =
            List.of(
                    "descuento",
                    "cupón",
                    "cupon",
                    "gratis",
                    "promoción",
                    "promocion",
                    "reembols"
            );

    private static final String MENSAJE_SEGURO =
            "Para brindarle una atención adecuada, "
                    + "una persona del salón se pondrá en contacto "
                    + "con usted para atender su solicitud.";

    private final CatalogoService catalogoService;
    private final CreditoService creditoService;
    private final BibliotecaPrompts bibliotecaPrompts;
    private final AsistenteIA asistenteIA;
    private final LectorJsonIA lectorJsonIA;
    private final SolicitudContactoService solicitudService;

    public ChatbotService(
            CatalogoService catalogoService,
            CreditoService creditoService,
            BibliotecaPrompts bibliotecaPrompts,
            AsistenteIA asistenteIA,
            LectorJsonIA lectorJsonIA,
            SolicitudContactoService solicitudService) {

        this.catalogoService = catalogoService;
        this.creditoService = creditoService;
        this.bibliotecaPrompts = bibliotecaPrompts;
        this.asistenteIA = asistenteIA;
        this.lectorJsonIA = lectorJsonIA;
        this.solicitudService = solicitudService;
    }

    public ChatResponse conversar(
            String slug,
            ChatRequest request) {

        // 1. Obtener los datos reales del salón

        DatosChatbot datos =
                catalogoService.obtenerDatosChatbot(slug);

        Long salonId = datos.salonId();

        // 2. Verificar créditos disponibles

        creditoService.verificar(salonId);

        // 3. Cargar las instrucciones

        String instrucciones = bibliotecaPrompts.cargar(
                "chatbot",
                Map.of(
                        "salon", datos.salon(),
                        "direccion", datos.direccion(),
                        "horario", datos.horario(),
                        "catalogo", datos.catalogo(),
                        "cliente", request.clienteNombre()
                )
        );

        // 4. Construir el historial y consultar a la IA

        String historial = construirHistorial(
                request.historial()
        );

        RespuestaIA respuesta = asistenteIA.completar(
                instrucciones,
                historial
        );

        // 5. Consumir un crédito

        creditoService.consumir(salonId);

        // 6. Leer y validar el JSON

        ChatIA chatIA = lectorJsonIA.leer(
                respuesta,
                ChatIA.class
        );

        validarRespuesta(chatIA, respuesta);

        String textoRespuesta = chatIA.respuesta().asText();

        boolean escalado = chatIA.escalar().asBoolean();

        Long solicitudId = null;

        // 7. Aplicar la regla anti-promesas

        if (contienePalabrasProhibidas(textoRespuesta)) {

            textoRespuesta = MENSAJE_SEGURO;

            escalado = true;

            solicitudId = solicitudService.crearSolicitud(
                    salonId,
                    request,
                    MotivoSolicitud.REGLA_DE_SEGURIDAD
            );

        } else if (escalado) {

            // 8. Escalamiento solicitado por la IA

            solicitudId = solicitudService.crearSolicitud(
                    salonId,
                    request,
                    MotivoSolicitud.PEDIDO_POR_IA
            );
        }

        // 9. Construir la respuesta final

        return new ChatResponse(
                textoRespuesta,
                escalado,
                solicitudId,
                FacturaIA.de(respuesta)
        );
    }

    private String construirHistorial(
            List<TurnoChat> historial) {

        return historial.stream()
                .map(turno -> {

                    String prefijo =
                            turno.rol() == RolTurno.CLIENTE
                                    ? "Cliente: "
                                    : "Asistente: ";

                    return prefijo + turno.texto();
                })
                .collect(Collectors.joining("\n"));
    }

    private void validarRespuesta(
            ChatIA chatIA,
            RespuestaIA respuesta) {

        if (chatIA == null
                || chatIA.respuesta() == null
                || !chatIA.respuesta().isTextual()
                || chatIA.respuesta().asText().isBlank()
                || chatIA.escalar() == null
                || !chatIA.escalar().isBoolean()) {

            throw new RespuestaIAInvalidaException(
                    respuesta.proveedor(),
                    respuesta.texto()
            );
        }
    }

    private boolean contienePalabrasProhibidas(
            String respuesta) {

        String textoNormalizado =
                respuesta.toLowerCase(Locale.ROOT);

        return PALABRAS_PROHIBIDAS.stream()
                .anyMatch(textoNormalizado::contains);
    }
}