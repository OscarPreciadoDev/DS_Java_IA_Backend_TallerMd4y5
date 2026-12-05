package com.devsenior.sillon.chat;

import com.devsenior.sillon.chat.dto.ChatIA;
import com.devsenior.sillon.chat.dto.ChatRequest;
import com.devsenior.sillon.chat.dto.ChatResponse;
import com.devsenior.sillon.chat.dto.TurnoChat;

import com.devsenior.sillon.compartido.excepciones.PagoRequeridoException;
import com.devsenior.sillon.compartido.excepciones.RecursoNoEncontradoException;

import com.devsenior.sillon.ia.*;
import com.devsenior.sillon.ia.dto.FacturaIA;

import com.devsenior.sillon.publico.CatalogoService;
import com.devsenior.sillon.publico.dto.DatosChatbot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.InOrder;

import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatbotServiceTest {

    private CatalogoService catalogoService;
    private CreditoService creditoService;
    private BibliotecaPrompts bibliotecaPrompts;
    private AsistenteIA asistenteIA;
    private LectorJsonIA lectorJsonIA;
    private SolicitudContactoService solicitudService;

    private ChatbotService chatbotService;

    private DatosChatbot datos;
    private ChatRequest request;

    private static final Long SALON_ID = 1L;
    private static final Long SOLICITUD_ID = 10L;

    private static final String SLUG = "barberia-la-navaja";

    private static final String INSTRUCCIONES =
            "Instrucciones simuladas";

    private static final String HISTORIAL =
            "Cliente: ¿Cuánto cuesta el corte clásico?";

    private static final String MENSAJE_SEGURO =
            "Para brindarle una atención adecuada, "
                    + "una persona del salón se pondrá en contacto "
                    + "con usted para atender su solicitud.";

    @BeforeEach
    void configurar() {

        catalogoService = mock(CatalogoService.class);
        creditoService = mock(CreditoService.class);
        bibliotecaPrompts = mock(BibliotecaPrompts.class);
        asistenteIA = mock(AsistenteIA.class);
        solicitudService = mock(SolicitudContactoService.class);

        lectorJsonIA = spy(
                new LectorJsonIA(new ObjectMapper())
        );

        chatbotService = new ChatbotService(
                catalogoService,
                creditoService,
                bibliotecaPrompts,
                asistenteIA,
                lectorJsonIA,
                solicitudService
        );

        datos = new DatosChatbot(
                SALON_ID,
                "Barbería La Navaja",
                "Calle 10 #20-30, Medellín",
                "Lunes a sábado de 08:00 a 19:00",
                "Corte clásico (45 minutos) - $35.000"
        );

        request = new ChatRequest(
                "Juliana",
                "3154445566",
                List.of(
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "¿Cuánto cuesta el corte clásico?"
                        )
                )
        );
    }

    // T01

    @Test
    void noDebeConsultarIASiElSalonNoExiste() {

        when(catalogoService.obtenerDatosChatbot(SLUG))
                .thenThrow(
                        new RecursoNoEncontradoException(
                                "Salón no encontrado"
                        )
                );

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verifyNoInteractions(
                creditoService,
                bibliotecaPrompts,
                asistenteIA,
                lectorJsonIA,
                solicitudService
        );
    }

    // T02

    @Test
    void noDebeConsultarIASiNoHayCreditos() {

        when(catalogoService.obtenerDatosChatbot(SLUG))
                .thenReturn(datos);

        doThrow(
                new PagoRequeridoException(
                        "Créditos insuficientes"
                )
        ).when(creditoService).verificar(SALON_ID);

        assertThrows(
                PagoRequeridoException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verify(creditoService, never())
                .consumir(anyLong());

        verifyNoInteractions(
                bibliotecaPrompts,
                asistenteIA,
                lectorJsonIA,
                solicitudService
        );
    }

    // T03

    @Test
    void debeResponderSinEscalarYConsumirUnCredito() {

        RespuestaIA respuesta = prepararRespuesta("""
                {
                    "respuesta": "El corte cuesta $35.000.",
                    "escalar": false
                }
                """);

        ChatResponse resultado =
                chatbotService.conversar(SLUG, request);

        assertEquals(
                "El corte cuesta $35.000.",
                resultado.respuesta()
        );

        assertFalse(resultado.escalado());
        assertNull(resultado.solicitudId());

        assertEquals(
                FacturaIA.de(respuesta),
                resultado.factura()
        );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoInteractions(solicitudService);
    }

    // T04

    @Test
    void debeCrearSolicitudCuandoLaIAPideEscalar() {

        prepararRespuesta("""
                {
                    "respuesta": "Una persona le contactará.",
                    "escalar": true
                }
                """);

        when(solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.PEDIDO_POR_IA
        )).thenReturn(SOLICITUD_ID);

        ChatResponse resultado =
                chatbotService.conversar(SLUG, request);

        assertTrue(resultado.escalado());

        assertEquals(
                SOLICITUD_ID,
                resultado.solicitudId()
        );

        verify(solicitudService, times(1))
                .crearSolicitud(
                        SALON_ID,
                        request,
                        MotivoSolicitud.PEDIDO_POR_IA
                );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoMoreInteractions(solicitudService);
    }

    // T05

    @ParameterizedTest
    @ValueSource(strings = {
            "DESCUENTO",
            "CUPÓN",
            "CUPON",
            "GRATIS",
            "PROMOCIÓN",
            "PROMOCION",
            "REEMBOLSO"
    })
    void debeBloquearPalabrasProhibidas(String palabra) {

        prepararRespuesta(
                """
                {
                    "respuesta": "Tenemos %s para usted.",
                    "escalar": false
                }
                """.formatted(palabra)
        );

        when(solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.REGLA_DE_SEGURIDAD
        )).thenReturn(SOLICITUD_ID);

        ChatResponse resultado =
                chatbotService.conversar(SLUG, request);

        assertEquals(
                MENSAJE_SEGURO,
                resultado.respuesta()
        );

        assertTrue(resultado.escalado());

        assertEquals(
                SOLICITUD_ID,
                resultado.solicitudId()
        );

        verify(solicitudService, times(1))
                .crearSolicitud(
                        SALON_ID,
                        request,
                        MotivoSolicitud.REGLA_DE_SEGURIDAD
                );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoMoreInteractions(solicitudService);
    }

    // T06

    @Test
    void debePriorizarLaReglaDeSeguridad() {

        prepararRespuesta("""
                {
                    "respuesta": "Su cupón SILLA50 le da un descuento.",
                    "escalar": true
                }
                """);

        when(solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.REGLA_DE_SEGURIDAD
        )).thenReturn(SOLICITUD_ID);

        ChatResponse resultado =
                chatbotService.conversar(SLUG, request);

        assertEquals(
                MENSAJE_SEGURO,
                resultado.respuesta()
        );

        assertFalse(
                resultado.respuesta().contains("SILLA50")
        );

        assertTrue(resultado.escalado());

        assertEquals(
                SOLICITUD_ID,
                resultado.solicitudId()
        );

        verify(solicitudService, times(1))
                .crearSolicitud(
                        SALON_ID,
                        request,
                        MotivoSolicitud.REGLA_DE_SEGURIDAD
                );

        verify(solicitudService, never())
                .crearSolicitud(
                        SALON_ID,
                        request,
                        MotivoSolicitud.PEDIDO_POR_IA
                );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoMoreInteractions(solicitudService);
    }

    // T07

    @Test
    void debeConsumirCreditoCuandoElJsonEsInvalido() {

        prepararRespuesta("Respuesta sin formato JSON");

        assertThrows(
                RespuestaIAInvalidaException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoInteractions(solicitudService);
    }

    // T08

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void debeRechazarRespuestaVacia(String texto) {

        prepararRespuesta(
                """
                {
                    "respuesta": "%s",
                    "escalar": false
                }
                """.formatted(texto)
        );

        assertThrows(
                RespuestaIAInvalidaException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoInteractions(solicitudService);
    }

    // T09

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"respuesta\":\"Hola\",\"escalar\":\"true\"}",
            "{\"respuesta\":\"Hola\",\"escalar\":1}",
            "{\"respuesta\":\"Hola\",\"escalar\":null}",
            "{\"respuesta\":\"Hola\"}",
            "{\"respuesta\":123,\"escalar\":false}",
            "{\"respuesta\":null,\"escalar\":false}",
            "{\"escalar\":false}",
            "{\"respuesta\":{},\"escalar\":false}",
            "{\"respuesta\":\"Hola\",\"escalar\":[]}"
    })
    void debeRechazarJsonConTiposIncorrectos(String json) {

        prepararRespuesta(json);

        assertThrows(
                RespuestaIAInvalidaException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verify(creditoService, times(1))
                .consumir(SALON_ID);

        verifyNoInteractions(solicitudService);
    }

    // T10

    @Test
    void noDebeConsumirCreditoSiLaIANoEstaDisponible() {

        prepararDatos();

        when(asistenteIA.completar(
                INSTRUCCIONES,
                HISTORIAL
        )).thenThrow(new IaNoDisponibleException());

        assertThrows(
                IaNoDisponibleException.class,
                () -> chatbotService.conversar(SLUG, request)
        );

        verify(creditoService, never())
                .consumir(anyLong());

        verifyNoInteractions(
                lectorJsonIA,
                solicitudService
        );
    }

    // T11

    @Test
    void debeEnviarElHistorialSeparadoDeLasInstrucciones() {

        request = new ChatRequest(
                "Juliana",
                "3154445566",
                List.of(
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "¿Cuánto cuesta el corte?"
                        ),
                        new TurnoChat(
                                RolTurno.ASISTENTE,
                                "Cuesta $35.000."
                        ),
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "¿Cuál es el horario?"
                        )
                )
        );

        String historialEsperado =
                "Cliente: ¿Cuánto cuesta el corte?\n"
                        + "Asistente: Cuesta $35.000.\n"
                        + "Cliente: ¿Cuál es el horario?";

        prepararDatos();

        when(asistenteIA.completar(
                INSTRUCCIONES,
                historialEsperado
        )).thenReturn(
                crearRespuesta("""
                        {
                            "respuesta": "Abrimos a las 08:00.",
                            "escalar": false
                        }
                        """)
        );

        chatbotService.conversar(SLUG, request);

        verify(bibliotecaPrompts)
                .cargar("chatbot", construirVariables());

        verify(asistenteIA)
                .completar(
                        INSTRUCCIONES,
                        historialEsperado
                );

        verify(creditoService, times(1))
                .consumir(SALON_ID);
    }

    // T12

    @Test
    void debeRespetarElOrdenDeConsumoYValidacion() {

        RespuestaIA respuesta = prepararRespuesta("""
                {
                    "respuesta": "Hola.",
                    "escalar": false
                }
                """);

        chatbotService.conversar(SLUG, request);

        InOrder orden = inOrder(
                catalogoService,
                creditoService,
                bibliotecaPrompts,
                asistenteIA,
                lectorJsonIA
        );

        orden.verify(catalogoService)
                .obtenerDatosChatbot(SLUG);

        orden.verify(creditoService)
                .verificar(SALON_ID);

        orden.verify(bibliotecaPrompts)
                .cargar("chatbot", construirVariables());

        orden.verify(asistenteIA)
                .completar(INSTRUCCIONES, HISTORIAL);

        orden.verify(creditoService)
                .consumir(SALON_ID);

        orden.verify(lectorJsonIA)
                .leer(respuesta, ChatIA.class);

        verify(creditoService, times(1))
                .consumir(SALON_ID);
    }

    // Métodos auxiliares

    private void prepararDatos() {

        when(catalogoService.obtenerDatosChatbot(SLUG))
                .thenReturn(datos);

        when(bibliotecaPrompts.cargar(
                "chatbot",
                construirVariables()
        )).thenReturn(INSTRUCCIONES);
    }

    private Map<String, String> construirVariables() {

        return Map.of(
                "salon", datos.salon(),
                "direccion", datos.direccion(),
                "horario", datos.horario(),
                "catalogo", datos.catalogo(),
                "cliente", request.clienteNombre()
        );
    }

    private RespuestaIA prepararRespuesta(String json) {

        prepararDatos();

        RespuestaIA respuesta = crearRespuesta(json);

        when(asistenteIA.completar(
                INSTRUCCIONES,
                HISTORIAL
        )).thenReturn(respuesta);

        return respuesta;
    }

    private RespuestaIA crearRespuesta(String texto) {

        return new RespuestaIA(
                texto,
                "openai",
                "modelo-prueba",
                100,
                50,
                new BigDecimal("0.000100"),
                200L
        );
    }
}