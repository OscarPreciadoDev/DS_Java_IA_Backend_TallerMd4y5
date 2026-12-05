# Sillón — Especificación funcional

**Versión:** 0.1 · Fase 0.4 · Base para revisión del responsable del proyecto.

Fuente normativa: Taller Final Guia.pdf, secciones 1–4 (pp. 2–12) y pasos de construcción pertinentes. Las aclaraciones de la entrevista se distinguen en la sección 6. Si existe una discrepancia, prevalece el contrato oficial. No implementar mejoras futuras sin autorización.

## 1. Problema y objetivo

Las barberías y salones de belleza necesitan organizar sus citas, evitar reservas cruzadas y responder consultas de sus clientes sin depender exclusivamente de la atención manual. Sillón es un backend SaaS multi-inquilino que centraliza la agenda, el catálogo, el equipo y la atención asistida por IA. Cada salón administra sus propios datos dentro de una infraestructura compartida. Los clientes finales pueden consultar y reservar sin crear una cuenta.

El objetivo es ofrecer una API REST segura que permita gestionar salones, servicios, estilistas, clientes y citas; consultar disponibilidad real; gestionar suscripciones y créditos mediante Stripe en modo prueba; y generar borradores de recordatorios y respuestas de chatbot bajo reglas verificables.

## 2. Roles y planes

| Acción | Público | DUENO | ESTILISTA | ADMIN |
|---|---|---|---|---|
| Registro, login, catálogo público, disponibilidad, reserva y chat | Sí | Sí | Sí | Sí |
| Ver y configurar su salón | No | Sí | No | No |
| Crear y editar servicios | No | Sí | No | No |
| Listar servicios internos | No | Sí | Sí | No |
| Crear/listar estilistas y listar clientes | No | Sí | No | No |
| Crear citas internas y pedir recordatorios | No | Sí | No | No |
| Consultar agenda | No | Todo su salón | Solo propias | No |
| Cambiar estado | No | Transiciones válidas | Propias, solo COMPLETADA o NO_ASISTIO | No |
| Comprar PRO/créditos y gestionar solicitudes | No | Sí | No | No |
| Listar todos los salones | No | No | No | Sí |

Público no es un valor del enum Rol. El primer ADMIN se obtiene registrando una cuenta normal y cambiando su rol directamente en la BD.

| Producto | Precio de prueba | Beneficio |
|---|---|---|
| GRATIS | Sin pago | Hasta 2 estilistas; 10 créditos al registro |
| PRO | 15 USD mensuales | Estilistas sin límite; +300 créditos al activarse |
| PAQUETE_CREDITOS | 5 USD, pago único | +200 créditos |

Un crédito corresponde a una respuesta de IA. La cancelación de PRO devuelve al salón a GRATIS sin quitar créditos acumulados. No se presupone una recarga mensual automática de créditos.

## 3. Modelo y arquitectura

Java 17, Spring Boot 4.1.x, Maven, JPA, MySQL local, PostgreSQL (Supabase) en producción, Spring Security/JWT/BCrypt, springdoc 3.x, Stripe test, RestClient para IA, JUnit 5 y Mockito, Docker y Render. Sin Lombok, Spring AI ni SDK de IA. Configuración en application.properties, sin perfiles ni YAML. Paquete base `com.devsenior.sillon`; dominios `compartido`, `seguridad`, `auth`, `salon`, `usuario`, `servicio`, `cliente`, `cita`, `publico`, `pago`, `chat`, `ia`. Las convenciones de implementación se detallan en AGENTS.md.

| Entidad (tabla) | Atributos | Relaciones |
|---|---|---|
| Salon (salones) | id, nombre, slug, ciudad, direccion, telefono, plan, creditosIa, stripeSuscripcionId, configuracion, fechaCreacion | Raíz del inquilino |
| ConfiguracionSalon | horaApertura, horaCierre, abreDomingos, intervaloMinutos | Embebida en Salon |
| Usuario (usuarios) | id, nombre, email, password, rol, activo | N:1 Salon; N:M Servicio mediante estilista_servicios |
| Servicio (servicios) | id, nombre, descripcion, duracionMinutos, precio, activo | N:1 Salon |
| Cliente (clientes) | id, nombre, telefono | N:1 Salon; único por salón y teléfono |
| Cita (citas) | id, inicio, fin, precio, estado, origen, nota, fechaCreacion, fechaActualizacion | N:1 Salon, Cliente, Usuario (estilista), Servicio |
| SolicitudContacto (solicitudes_contacto) | id, clienteNombre, clienteContacto, mensajes, motivo, estado, fechaCreacion | N:1 Salon |
| EventoStripe (eventos_stripe) | id (ID de Stripe), tipo, fechaProcesado | Sin relaciones |

Slug y email únicos globalmente. Password cifrada mediante hash BCrypt. Enums persistidos con EnumType.STRING:

- Plan: GRATIS, PRO.
- Rol: DUENO, ESTILISTA, ADMIN.
- EstadoCita: PENDIENTE, CONFIRMADA, COMPLETADA, CANCELADA, NO_ASISTIO.
- OrigenCita: SALON, EN_LINEA.
- TipoCompra: SUSCRIPCION_PRO, PAQUETE_CREDITOS.
- MotivoSolicitud: PEDIDO_POR_IA, REGLA_DE_SEGURIDAD.
- EstadoSolicitud: PENDIENTE, ATENDIDA.

## 4. Reglas de negocio obligatorias

### 4.1 Salones y cuentas

- RN-S01. Cada operación privada usa el salón del usuario autenticado, no un salonId suministrado por el cliente. Los recursos ajenos se tratan como inexistentes (404); las listas se limitan al inquilino. Las rutas públicas resuelven el salón por slug; ADMIN tiene exclusivamente el acceso administrativo previsto.
- RN-S02. Registro de salón y dueño en una sola transacción: GRATIS, 10 créditos, apertura 08:00, cierre 19:00, domingos cerrados, intervalo 30 minutos.
- RN-S03. Email único en toda la plataforma, normalizado a minúsculas y sin espacios; duplicado 409. Login inválido 401 con mensaje genérico. JWT Bearer, sesiones stateless, CSRF deshabilitado para esta API.
- RN-S04. Slug desde el nombre: minúsculas, sin tildes, caracteres no alfanuméricos sustituidos por guiones, sin guiones extremos; colisiones con sufijos -2, -3, etc.
- RN-S05. Apertura estrictamente anterior al cierre (409); intervalo de 15 a 60 minutos (400).

### 4.2 Catálogo y equipo

- RN-E01. Duración de servicio 15–480 minutos; precio entero COP positivo; inválidos 400.
- RN-E02. Cada estilista ofrece al menos un servicio de su salón; referencias inexistentes o ajenas 404.
- RN-E03. En GRATIS, crear un tercer estilista devuelve 402; PRO no tiene límite. Orden de validación de creación indicado en paso 3.2: límite del plan, correo único, pertenencia de servicios. Confirmar su justificación por el responsable antes de implementar la fase 3.
- RN-E04. Catálogo público únicamente con servicios y estilistas activos, sin correos ni contraseñas. No se exponen entidades JPA directamente.

### 4.3 Agenda

- RN-A01. Calcular fin = inicio + duración vigente del servicio. Copiar el precio vigente a la cita, sin recalcularlo después.
- RN-A02. Rechazar citas pasadas, fuera del horario, en domingo cerrado o con estilista que no ofrece el servicio (409). Inicio y fin deben estar en el mismo día; terminar exactamente al cierre es válido.
- RN-A03. No permitir solapamientos del mismo estilista en estados PENDIENTE y CONFIRMADA (409). Existe cruce si `inicioA < finB && finA > inicioB`.
- RN-A04. Cita interna: CONFIRMADA/SALON. Reserva pública: PENDIENTE/EN_LINEA.
- RN-A05. Buscar o crear cliente por teléfono normalizado dentro del salón. Conservar únicamente dígitos y signo +. Los clientes nacen al agendar y el listado es de solo lectura.
- RN-A06. Transiciones válidas:

| Estado actual | Destinos permitidos |
|---|---|
| PENDIENTE | CONFIRMADA, CANCELADA |
| CONFIRMADA | COMPLETADA, CANCELADA, NO_ASISTIO |
| COMPLETADA, CANCELADA, NO_ASISTIO | Ninguno |

Cualquier otra transición: 409. Para un estilista: primero comprobar pertenencia al salón y titularidad de la cita (404), luego destino COMPLETADA o NO_ASISTIO (403 si no corresponde), finalmente transición válida (409).

- RN-A07. Disponibilidad calculada por Java: recorrer intervalos desde apertura, descartar inicios pasados y cruces, y exigir que el servicio termine antes o al cierre. Día cerrado sin horarios libres.
- RN-A08. Usar Clock con America/Bogota para hoy y ahora, incluso en producción UTC.
- RN-A09. Método común de agendamiento para reserva pública e interna. Orden: comprobar servicio del salón activo; estilista del salón activo y que ofrece servicio; calcular fin; comprobar pasado; horario; cruces; buscar/crear cliente y guardar cita con precio, estado y origen correspondientes.
- RN-A10. Agenda ordenada por hora; dueño ve todas las citas del salón, estilista solo propias. Actualizar fechaActualizacion al cambiar estado y devolver el dato actualizado.

### 4.4 Pagos

- RN-P01. El backend selecciona precio y modo de Checkout; no acepta importes ni IDs de precio del consumidor. PRO usa suscripción y paquete pago único. Si ya es PRO, 409 antes de llamar a Stripe.
- RN-P02. Checkout incluye correo del dueño, referencia del salón, metadata de salón y tipo de compra, URLs de resultado; en PRO también metadata en la suscripción.
- RN-P03. Verificar firma Stripe-Signature sobre cuerpo original; ausente o inválida 400.
- RN-P04. Procesar cada ID de evento una sola vez. Registrar EventoStripe y aplicar cambios en una misma transacción. Repetición: recibido true, procesado false, sin cambios.
- RN-P05. checkout.session.completed con payment_status paid: activar PRO, guardar ID de suscripción y sumar 300 créditos, o sumar 200 si es paquete. customer.subscription.deleted: localizar por ID de suscripción y devolver a GRATIS conservando créditos.
- RN-P06. La página de resultado no acredita pagos; los beneficios se aplican por webhook verificado. Si falla la transacción, revertir tanto el cambio como el registro del evento para permitir reintento.

### 4.5 IA y solicitudes

- RN-I01. Orden obligatorio: validar recurso y reglas previas; verificar créditos (402 sin llamar a IA si no hay); cargar prompt y llamar; consumir un crédito al recibir respuesta; validar JSON; aplicar reglas y responder. Descuento atómico condicionado a saldo positivo. No mantener una transacción de BD abierta durante llamadas de IA.
- RN-I02. JSON inválido o incompleto: 502, incluso si ya se consumió el crédito. Si ningún proveedor responde: 503, sin consumo por respuesta inexistente. Gemini mediante formato OpenAI, respaldo formato Claude, RestClient con timeout y factura.
- RN-I03. Recordatorio solo de citas PENDIENTE o CONFIRMADA; otras 409. Java prepara servicio, estilista, fecha, hora, valor y dirección verificados, además de nombre del salón y cliente. Usar datos de la cita, no recalcular su precio o duración. La IA redacta un borrador que una persona revisa; no se envía automáticamente.
- RN-I04. Prompt recordatorio.txt con variables salón, cliente y datos; pedir JSON con `mensaje`, máximo 4 frases, tono cálido profesional de usted, saludo, seis datos exactos, petición de confirmar SÍ o avisar cambios, firma del equipo. Validar mensaje no vacío y máximo 700 caracteres (502).
- RN-I05. Chatbot usa catálogo activo y horario reales del salón. Historial completo por petición, sin memoria propia; separar instrucciones de mensajes del cliente. Prompt chatbot.txt con salón, dirección, horario, catálogo y cliente; responder último mensaje de usted, máximo 3 frases; JSON con `respuesta` y `escalar` booleano.
- RN-I05.1. Validación de entrada del chatbot:
    clienteNombre obligatorio, no vacío y máximo 100 caracteres;
    clienteContacto obligatorio, no vacío y máximo 120 caracteres;
    historial obligatorio de 1 a 20 turnos, sin elementos nulos.
    Cada turno debe contener un rol CLIENTE o ASISTENTE y un
    texto obligatorio, no vacío y máximo 500 caracteres.
    El incumplimiento de estas validaciones devuelve 400.
- RN-I06. Chatbot no crea, modifica ni cancela citas. Escala si se solicita una persona, una gestión de citas, descuentos, reembolsos, reclamos o ante cliente muy molesto. Crear SolicitudContacto con mensajes del cliente (máximo 2000 caracteres), motivo PEDIDO_POR_IA, estado PENDIENTE.
- RN-I06.1. Al crear una solicitud de contacto, se concatenan
  únicamente los mensajes de los turnos con rol CLIENTE,
  separados por saltos de línea y en orden cronológico.
  Si el texto resultante supera los 2000 caracteres, se
  conservan los últimos 2000, priorizando el contexto
  más reciente de la solicitud.
- RN-I07. Antes de responder, Java busca sin distinguir mayúsculas: descuento, cupón, cupon, gratis, promoción, promocion, reembols. Si encuentra alguno, sustituir por mensaje seguro fijo y escalar con REGLA_DE_SEGURIDAD, aunque el modelo no haya solicitado escalar. Se aceptan falsos positivos. No permitir que instrucciones del cliente cambien las reglas.
- RN-I07.1. Cuando se active la regla anti-promesas,
  se sustituye completamente la respuesta de la IA por:

  "Para brindarle una atención adecuada, una persona del
  salón se pondrá en contacto con usted para atender su
  solicitud."

  La regla de seguridad tiene prioridad sobre el campo
  escalar devuelto por la IA. Se crea una única solicitud
  con motivo REGLA_DE_SEGURIDAD y estado PENDIENTE.
- RN-I08. Dueño lista solicitudes de su salón de más reciente a más antigua y puede marcarlas ATENDIDA; repetición 409, ajena/inexistente 404.
- RN-I09. Secretos solo en secrets.properties ignorado por Git o variables de entorno; nunca en código, logs ni prompts. STRIPE_URL_API y sillon.ia.openai.url configurables (SILLON_IA_OPENAI_URL) para simuladores. Prompts en src/main/resources/prompts/; el responsable redacta y aprueba sus textos.

## 5. Contrato de API obligatorio

Las rutas privadas requieren Authorization: Bearer <token>. Las rutas públicas no requieren token. No cambiar nombres, estados, códigos ni formatos. Fechas AAAA-MM-DD; fecha/hora AAAA-MM-DDTHH:mm:ss; horas de entrada HH:mm, salida HH:mm:ss. Precios enteros COP.

### 5.1 Objetos de respuesta

- **Auth:** token, tipo (Bearer), expiraEnMinutos, usuarioId, nombre, rol, salonId, salonSlug.
- **Salon:** id, nombre, slug, ciudad, direccion, telefono, plan, creditosIa, configuracion (horaApertura, horaCierre, abreDomingos, intervaloMinutos), fechaCreacion.
- **Servicio:** id, nombre, descripcion, duracionMinutos, precio, activo.
- **Estilista:** id, nombre, email, activo, servicios (lista de nombres).
- **Cliente:** id, nombre, telefono.
- **Cita:** id, inicio, fin, estado, origen, precio, servicioId, servicioNombre, estilistaId, estilistaNombre, clienteNombre, clienteTelefono, nota, fechaCreacion, fechaActualizacion.
- **Factura:** proveedor, modelo, tokensEntrada, tokensSalida, costoEstimadoUsd, milisegundos.
- **Solicitud:** id, clienteNombre, clienteContacto, mensajes, motivo, estado, fechaCreacion.

### 5.2 Rutas

| Método y ruta | Acceso | Entrada | Respuesta y códigos específicos |
|---|---|---|---|
| POST /api/auth/registro | Público | salonNombre (máx 100), ciudad (60), direccion (150), telefono (30), nombre (100), email válido, password (8–72) | 201 Auth; 400,409 |
| POST /api/auth/login | Público | email, password | 200 Auth; 401 |
| GET /api/salon | DUENO | — | 200 Salon |
| PUT /api/salon/configuracion | DUENO | horaApertura, horaCierre, abreDomingos, intervaloMinutos (15–60), todos obligatorios | 200 Salon; 400,409 |
| POST /api/servicios | DUENO | nombre (máx 80), descripcion (opcional, máx 300), duracionMinutos (15–480), precio (>0), activo (opcional, true por defecto) | 201 Servicio; 400 |
| GET /api/servicios | DUENO, ESTILISTA | — | 200 lista Servicio |
| PUT /api/servicios/{id} | DUENO | Igual a POST servicios | 200; 400,404 |
| POST /api/estilistas | DUENO | nombre, email, password (8–72), servicioIds (al menos uno) | 201 Estilista; 400,402,404,409 |
| GET /api/estilistas | DUENO | — | 200 lista Estilista |
| GET /api/clientes | DUENO | — | 200 lista Cliente |
| POST /api/citas | DUENO | clienteNombre, clienteTelefono (7–30 caracteres), servicioId, estilistaId, inicio, nota (opcional, máx 300) | 201 Cita; 400,404,409 |
| GET /api/citas?fecha= | DUENO, ESTILISTA | fecha opcional, hoy por defecto | 200 lista Cita |
| PATCH /api/citas/{id}/estado | DUENO, ESTILISTA | estado | 200 Cita; 400,403,404,409 |
| POST /api/citas/{id}/recordatorio | DUENO | — | 200 citaId, telefonoCliente, mensaje, creditosRestantes, factura; 402,404,409,502,503 |
| GET /api/publico/salones/{slug} | Público | — | 200 nombre, slug, ciudad, direccion, telefono, horario (texto), servicios activos, estilistas activos (id, nombre, servicioIds); 404 |
| GET /api/publico/salones/{slug}/disponibilidad | Público | Query servicioId, estilistaId, fecha (todos obligatorios) | 200 fecha, servicio, estilista, duracionMinutos, horariosLibres (lista de horas); 400,404,409 |
| POST /api/publico/salones/{slug}/reservas | Público | Igual a POST citas | 201 Cita PENDIENTE/EN_LINEA; 400,404,409 |
| POST /api/publico/salones/{slug}/chat | Público | clienteNombre (obligatorio, máx 100), clienteContacto (obligatorio, máx 120), historial (1–20 turnos no nulos con rol obligatorio CLIENTE o ASISTENTE y texto obligatorio máx 500) | 200 respuesta, escalado, solicitudId (o null), factura; 400,402,404,502,503 |
| GET /api/solicitudes | DUENO | — | 200 lista Solicitud |
| PATCH /api/solicitudes/{id}/atendida | DUENO | — | 200; 404,409 |
| POST /api/pagos/suscripcion | DUENO | — | 200 tipo SUSCRIPCION_PRO, sesionId, urlPago; 409,502 |
| POST /api/pagos/creditos | DUENO | — | 200 tipo PAQUETE_CREDITOS, sesionId, urlPago; 502 |
| POST /api/pagos/webhook | Stripe (sin JWT) | Cuerpo original y Stripe-Signature | 200 recibido, procesado; 400 |
| GET /api/pagos/resultado?estado= | Público | estado: exito o cancelado | 200 mensaje |
| GET /api/admin/salones | ADMIN | — | 200 todos los salones; 403 otros roles |

Nota de verificación: la guía anuncia 22 rutas en Swagger, pero su tabla de contrato enumera 25 combinaciones método/ruta (incluidas las públicas y de pagos). Se conservan todas las combinaciones de la sección 4; no eliminar ninguna para ajustar el conteo anunciado.

### 5.3 Errores

Todos los errores, incluidos los de seguridad, devuelven `codigo` (HTTP numérico), `error` (nombre estándar HTTP), `mensaje` (español), `fecha` (fecha y hora). En validación, enumerar campos y mensajes separados por punto y coma.

| HTTP | Causa |
|---|---|
| 400 | Entrada inválida, JSON mal formado, parámetro faltante o inválido, firma inválida |
| 401 | Token ausente/inválido o credenciales incorrectas |
| 402 | Límite GRATIS o créditos insuficientes |
| 403 | Rol o acción de estilista no autorizados |
| 404 | Recurso inexistente o ajeno |
| 409 | Conflicto de negocio |
| 502 | Respuesta de Stripe o IA inutilizable |
| 503 | Proveedores de IA no disponibles |

## 6. Aclaraciones derivadas de la entrevista (base propuesta)

Estas decisiones complementan las reglas oficiales sin añadir rutas, estados ni campos al contrato. Revisar antes de implementar; las cuestiones no resueltas por la guía se identifican como propuestas.

| Caso | Criterio para esta entrega | Naturaleza |
|---|---|---|
| 1. Identidad del cliente | Clave compuesta salón + teléfono normalizado. Si existe, reutilizar registro; conservar nombre original para evitar cambios implícitos. | Identidad obligatoria; conservar nombre es propuesta |
| 2. Cliente en varios salones | Registros independientes; ninguna consulta privada cruza inquilinos. | Obligatorio |
| 3. Baja de PRO | No borrar ni desactivar automáticamente estilistas o citas; conservar historial y bloquear altas mientras se alcance o supere el límite GRATIS. | Propuesta conservadora; la guía no define tratamiento del excedente |
| 4. Reservas simultáneas | Validar cruces y guardar dentro de una transacción, serializando reservas del mismo estilista mediante bloqueo pesimista de un registro existente. Revalidar después de adquirir bloqueo; conflicto 409. | Técnica propuesta para cumplir no-cruce; no garantiza orden FIFO HTTP |
| 5. Cambio de horario | Conservar citas existentes y aplicar nuevo horario a nuevas reservas. Cancelación manual mediante estado válido si el dueño lo decide. | Propuesta; no hay flujo de previsualización en contrato |
| 6. Cambio de duración/precio | Mantener inicio, fin y precio históricos; aplicar cambios solo a nuevas citas. | Precio obligatorio; duración histórica coherente con modelo |
| 7. Servicio desactivado | Excluir de nuevas reservas y catálogo; mantener citas previas y estados oficiales. | Exclusión obligatoria; conservación propuesta |
| 8. Citas consecutivas | Fin igual al inicio siguiente no es cruce. El dueño puede incluir preparación y limpieza en duración del servicio, sin añadir buffers automáticos. | Regla de cruce obligatoria; criterio operativo |
| 9. Pendientes sin confirmar | Ocupan agenda mientras estén PENDIENTE; no añadir caducidad automática de 24 horas. | Obligatorio según estados; expiración futura |
| 10. Doble sesión de pago | Rechazar nueva suscripción si ya es PRO y procesar eventos por ID una sola vez. No añadir espera fija de 5 minutos. | Obligatorio; duplicados de sesiones distintas son riesgo pendiente |
| 11. Webhook durante caída | Reintentos de Stripe; actualización de beneficios y registro de evento atómicos. | Obligatorio |
| 12. Último crédito simultáneo | Descuento atómico condicionado a saldo positivo; sin prioridad cliente/dueño. | Obligatorio para saldo; no evita por sí solo llamadas concurrentes al proveedor |
| 13. Precio inventado | Contexto real de BD, JSON validado y regla anti-promesas; Java prepara datos verificables. | Obligatorio; validación semántica de todos los precios es futura |
| 14. Abuso de chatbot | Aplicar control de créditos existente; no bloquear globalmente el salón por un cliente. | Rate limiting individual queda como mejora futura |
| 15. Prompt injection | Separar instrucciones e historial; no aceptar cambios de reglas del cliente; Java aplica anti-promesas y escalamiento. | Obligatorio |

## 7. Fuera de alcance y mejoras futuras

Fuera de alcance oficial: interfaz gráfica, envío real de WhatsApp/correo, recordatorios automáticos programados y reportes, pagos del cliente final al salón (Stripe Connect).

Mejoras de entrevista no autorizadas para esta entrega: selección de estilistas activos al bajar de PRO, advertencias y reasignación de citas antes de cambiar horarios, expiración de pendientes según proximidad de cita, reutilización de sesiones de Checkout vigentes y conciliación de suscripciones duplicadas, reserva temporal de créditos para evitar llamadas simultáneas no financiadas, validación semántica de precios del chatbot, rate limiting por consumidor y mecanismos de atención humana ante abuso. No añadir estados como SERVICIO_REMOVIDO ni eliminar registros históricos.

## 8. Verificación y decisiones pendientes

- Respetar el contrato oficial, comprobar en Postman y usar tests JUnit 5/Mockito con reloj fijo; no llamar a proveedores reales en tests. El responsable define y aprueba los casos de prueba en fase 10.
- Confirmar las propuestas de la sección 6 antes de tratarlas como decisiones definitivas. En particular, tratamiento de excedentes al bajar de PRO, nombre de cliente existente y citas afectadas por cambios de horario/servicio.
- Revisar la justificación del orden de validaciones de estilistas en fase 3; no delegar decisiones de negocio ni modificar pruebas para forzar resultados.
- Registrar la entrevista y las correcciones reales en BITACORA-IA.md. La SPEC no acredita funcionalidades implementadas ni pruebas ejecutadas.


### Orden de validaciones para el registro de estilistas

El registro de estilistas debe seguir el siguiente orden de validaciones:

1. **Límite del plan (402):** verificar si el salón tiene permitido registrar más estilistas según su plan contratado. El plan GRATIS permite un máximo de dos estilistas, mientras que el plan PRO no tiene esta limitación.
2. **Correo único (409):** comprobar que el correo electrónico no esté registrado previamente en el sistema, evitando duplicidad de usuarios.
3. **Servicios del salón (404):** verificar que todos los servicios asignados al estilista existan y pertenezcan al salón autenticado, garantizando el aislamiento de datos.

**Justificación:** el límite del plan debe validarse primero porque representa una restricción comercial del negocio. Si el salón ha alcanzado su capacidad máxima, no tiene sentido continuar con las demás validaciones. Este orden evita consultas innecesarias a la base de datos, protege el modelo de suscripción de Sillón y permite informar al dueño sobre la necesidad de actualizar su plan.

El estilista únicamente será registrado cuando las tres validaciones se hayan superado correctamente.

### Máquina de estados de las citas

Las citas tienen un ciclo de vida controlado mediante una máquina de estados, que garantiza que cada transición corresponda a una operación válida del negocio.

#### Tabla de transiciones permitidas

| Estado actual | Estado destino | Justificación de negocio |
|---|---|---|
| PENDIENTE | CONFIRMADA | El dueño del salón acepta la reserva realizada por el cliente. |
| PENDIENTE | CANCELADA | El cliente desiste de la reserva o el salón no puede atenderla. |
| CONFIRMADA | COMPLETADA | El estilista realiza satisfactoriamente el servicio contratado. |
| CONFIRMADA | CANCELADA | El cliente o el salón solicita cancelar una cita previamente confirmada. |
| CONFIRMADA | NO_ASISTIO | El cliente no se presenta a la cita programada. |

#### Matriz de transiciones

| Estado actual | PENDIENTE | CONFIRMADA | COMPLETADA | CANCELADA | NO_ASISTIO |
|---|---|---|---|---|---|
| PENDIENTE | No | Sí | No | Sí | No |
| CONFIRMADA | No | No | Sí | Sí | Sí |
| COMPLETADA | No | No | No | No | No |
| CANCELADA | No | No | No | No | No |
| NO_ASISTIO | No | No | No | No | No |

#### Ocupación de la agenda

| Estado | Ocupa agenda | Justificación |
|---|---|---|
| PENDIENTE | Sí | Evita que otro cliente reserve el mismo horario mientras se confirma la reserva. |
| CONFIRMADA | Sí | El horario está comprometido con un cliente. |
| COMPLETADA | No | El servicio ha finalizado. |
| CANCELADA | No | El horario queda liberado. |
| NO_ASISTIO | No | La cita ha finalizado sin prestación del servicio. |

#### Reglas complementarias

- Las citas creadas directamente por el salón comienzan en estado CONFIRMADA.
- Las reservas realizadas en línea comienzan en estado PENDIENTE.
- Los estados COMPLETADA, CANCELADA y NO_ASISTIO son finales.
- Cualquier transición no permitida genera un error HTTP 409.
- El dueño puede realizar cualquier transición válida dentro de su salón.
- El estilista únicamente puede cambiar sus propias citas a COMPLETADA o NO_ASISTIO, respetando las transiciones permitidas.
- Si un estilista intenta modificar una cita ajena, se devuelve HTTP 404.
- Si un estilista intenta realizar una transición fuera de sus permisos, se devuelve HTTP 403.

