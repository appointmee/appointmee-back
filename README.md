# 🐝 AppointMee — Backend

![Java](https://img.shields.io/badge/Java-21-E76F00?logo=openjdk&logoColor=white) ![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.0.5-6DB33F?logo=springboot&logoColor=white) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?logo=postgresql&logoColor=white) ![Docker](https://img.shields.io/badge/Docker-2496ED?logo=docker&logoColor=white)

**API REST para la gestión de turnos, sucursales, servicios y equipos de trabajo.**

[Aplicación web](https://appointmee-front-production.up.railway.app) · [Repositorio frontend](https://github.com/appointmee/appointmee-front)

---

## 📌 Sobre el proyecto

AppointMee conecta a clientes con establecimientos de distintos rubros. Permite descubrir servicios, consultar disponibilidad y reservar turnos, mientras que los establecimientos pueden administrar sus sucursales, empleados y agendas desde una única plataforma.

Este repositorio contiene la lógica de negocio, la seguridad, la persistencia y las integraciones externas del sistema. Fue desarrollado como Trabajo Final Integrador de la Tecnicatura Universitaria en Programación de la UTN, Facultad Regional Mar del Plata.

---

## 🚀 Funcionalidades principales

- **Usuarios:** registro, verificación de correo, autenticación, recuperación de contraseña y gestión de perfiles.
- **Sucursales:** altas, modificaciones, bajas lógicas, categorías, ubicación, imágenes y recomendaciones personalizadas.
- **Servicios y empleados:** precios, duración, invitaciones laborales, asignación a servicios y días de trabajo.
- **Turnos:** disponibilidad dinámica, reservas, cancelaciones y agendas diarias, incluido el historial de empleados desvinculados.
- **Pagos:** checkout con Mercado Pago, actualización de estados por webhook y opción de pago presencial.
- **Reseñas:** puntuaciones y comentarios de clientes sobre turnos realizados.
- **Comunicación:** chat asociado a turnos y notificaciones en tiempo real.
- **Estadísticas:** indicadores de actividad, demanda y cancelaciones para empleadores y administradores.

### Roles de usuario

| Rol | Responsabilidad |
| --- | --- |
| `CLIENTE` | Buscar servicios, reservar turnos, pagar y reseñar. |
| `EMPLEADO` | Consultar y gestionar turnos asignados. |
| `EMPLEADOR` | Administrar sucursales, servicios, personal y agendas. |
| `ADMINISTRADOR` | Gestionar usuarios, sucursales y solicitudes de empleador. |

---

## 🛠️ Tecnologías

| Tecnología | Uso |
| --- | --- |
| Java 21 y Spring Boot 4.0.5 | API REST y lógica de negocio. |
| Spring Security, JWT y BCrypt | Autenticación, permisos y contraseñas. |
| Spring Data JPA y Hibernate | Persistencia y consultas. |
| PostgreSQL / Supabase | Base de datos relacional. |
| WebSocket y STOMP | Chat y notificaciones. |
| Redis y Web Push | Tiempo real distribuido y push configurables. |
| Mercado Pago SDK | Procesamiento de pagos online. |
| Cloudinary | Almacenamiento de imágenes. |
| Resend y gateway de WhatsApp | Correos y códigos de verificación. |
| Springdoc y Actuator | Documentación de API y observabilidad. |
| Maven, Docker, JUnit y H2 | Construcción, despliegue y pruebas. |

---

## 🏗️ Arquitectura

El backend se organiza por funcionalidades (*package by feature*). Cada módulo reúne sus controladores, servicios, repositorios, entidades y DTOs según corresponda.

```text
src/main/java/com/gg/turnlook/
├── auth/                 # JWT, sesiones y recuperación
├── common/               # DTOs, utilidades y excepciones
├── config/               # Seguridad y configuración
├── features/
│   ├── chat/
│   ├── estadisticas/
│   ├── imagen/
│   ├── notificacion/
│   ├── observabilidad/
│   ├── pago/
│   ├── resenia/
│   ├── servicio/
│   ├── solicitud/
│   ├── sucursal/
│   ├── turno/
│   ├── usuario/
│   └── verificacion/
└── web/
```

El frontend se comunica mediante HTTP/JSON y WebSocket. Los controladores delegan las reglas de negocio a los servicios, que acceden a PostgreSQL mediante repositorios JPA.

### Reglas de negocio destacadas

- Disponibilidad para los próximos **70 días**, considerando duración del servicio, horarios, asignaciones, días laborables y cierres excepcionales.
- Prevención de solapamientos de profesionales y separación mínima de **30 minutos** entre turnos pendientes o confirmados de un cliente.
- Un empleado no puede tener el mismo día laborable asignado en distintas sucursales. Los nuevos cierres excepcionales cancelan las reservas activas afectadas.
- Los turnos pendientes vencen a los **10 minutos** si son para el mismo día, o a los **20 minutos** en caso contrario.
- El cliente puede cancelar turnos pendientes o confirmados (estos últimos con al menos seis horas de anticipación). No se generan reembolsos automáticos.
- Una reseña por turno realizado; el historial se conserva ante bajas de servicios y empleados.
- Chat limitado al cliente y profesional del turno, disponible hasta tres días después de su finalización; se cierra si el turno se cancela o su pago es rechazado.

Los estados de turno son `PENDIENTE`, `CONFIRMADO`, `REALIZADO`, `CANCELADO` y `PAGO_RECHAZADO`. Un pago online aprobado tardíamente puede confirmar un turno previamente rechazado, según la transición implementada.

---

## ⚙️ Instalación local

### 1. Requisitos

- Git y JDK 21.
- PostgreSQL con el esquema de AppointMee (local o Supabase de desarrollo).
- Credenciales de Mercado Pago, Cloudinary, Resend y gateway de WhatsApp.
- Docker opcional. Maven Wrapper está incluido en el repositorio.

### 2. Clonar el repositorio

```bash
git clone https://github.com/appointmee/appointmee-back.git
cd appointmee-back
```

### 3. Preparar la base de datos

Hibernate utiliza `spring.jpa.hibernate.ddl-auto=validate`: **una base vacía no es suficiente para iniciar la aplicación**.

Restaurá un esquema de desarrollo compatible, incluidos los catálogos de roles y categorías. Los scripts de [src/main/resources/db](src/main/resources/db/) son actualizaciones incrementales, no un instalador completo desde cero. Aplicá solamente las que falten y respetá sus dependencias (por ejemplo, `auth_tokens.sql` antes de `email_verificacion.sql`).

> **Importante:** `SCRUM-389-revertir-pagos-nuevos.sql` elimina tablas e historial del modelo anterior de pagos centralizados. No lo ejecutes sin revisar su propósito y contar con un respaldo. `scrum391_pago_en_sucursal.sql` agrega la opción de pago presencial.

### 4. Configurar las variables de entorno

Definí las siguientes variables en tu terminal, IDE o configuración de ejecución, utilizando credenciales propias de desarrollo. Se leen desde [application.properties](src/main/resources/application.properties).

| Variable | Descripción |
| --- | --- |
| `SPRING_DATASOURCE_URL` | URL JDBC de PostgreSQL. |
| `SPRING_DATASOURCE_USERNAME` | Usuario de la base. |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de la base. |
| `JWT_SECRET` | Secreto aleatorio de firma, de al menos 32 bytes. |
| `MP_ACCESS_TOKEN` | Access token de Mercado Pago. |
| `CLOUDINARY_CLOUD_NAME` | Nombre del cloud. |
| `CLOUDINARY_API_KEY` | API key de Cloudinary. |
| `CLOUDINARY_API_SECRET` | API secret de Cloudinary. |
| `RESEND_API_KEY` | API key de Resend. |
| `RESEND_FROM` | Remitente autorizado. |
| `WHATSAPP_GATEWAY_URL` | URL del gateway. |
| `WHATSAPP_GATEWAY_API_KEY` | Credencial del gateway. |

Ejemplo de formato en Linux/macOS (reemplazá los valores de ejemplo y completá todas las variables de la tabla):

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://localhost:5432/appointmee'
export SPRING_DATASOURCE_USERNAME='postgres'
export SPRING_DATASOURCE_PASSWORD='TU_CONTRASENA'
export AUTH_PASSWORD_RESET_URL='http://localhost:4200/reset-password'
```

En Windows (PowerShell), usá `$env:NOMBRE_VARIABLE = 'valor'` para cada variable. Cloudinary se valida al iniciar. No guardes credenciales reales en Git.

Redis y Web Push están deshabilitados por defecto para la configuración de tiempo real. Si necesitás habilitarlos, consultá [la guía de tiempo real](docs/tiempo-real-productivo.md) y las propiedades `REALTIME_REDIS_ENABLED`, `REDIS_URL`, `WEBPUSH_ENABLED`, `WEBPUSH_SUBJECT`, `WEBPUSH_PUBLIC_KEY` y `WEBPUSH_PRIVATE_KEY`.

### 5. Iniciar el servidor

**Linux / macOS:**

```bash
./mvnw spring-boot:run
```

**Windows (PowerShell):**

```powershell
.\mvnw.cmd spring-boot:run
```

- API local: [http://localhost:8080](http://localhost:8080)
- Frontend local: [http://localhost:4200](http://localhost:4200) (iniciar el [repositorio frontend](https://github.com/appointmee/appointmee-front) por separado).

Para probar Mercado Pago de punta a punta, configurá una URL HTTPS pública de tu entorno de prueba en `MercadoPagoSdkGateway.java`: la URL de webhook actual apunta al backend desplegado. No envíes eventos de prueba a producción. El pago presencial confirma la reserva sin registrar un cobro online.

---

## 📡 API y documentación

- Swagger UI: [localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)
- OpenAPI: [localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs)

### Endpoints representativos

| Método | Ruta |
| --- | --- |
| `POST` | `/auth/login` |
| `POST` | `/auth/register` |
| `POST` | `/auth/refresh` |
| `GET` | `/usuarios/me` |
| `GET` | `/sucursales/recomendaciones` |
| `GET` | `/turnos/disponibilidad/empleado/{empleadoId}/servicio/{servicioId}` |
| `POST` | `/turnos/registrar` |
| `POST` | `/pagos/{turnoId}` |
| `POST` | `/pagos/webhook` |
| `POST` | `/turnos/{turnoId}/confirmar-pago-local` |
| `GET` | `/conversaciones` |
| `GET` | `/notificaciones` |

Los recursos protegidos requieren `Authorization: Bearer <access_token>` y los permisos correspondientes. WebSocket utiliza `/ws` con JWT en el frame STOMP `CONNECT`.

---

## 🧪 Pruebas y despliegue

```bash
./mvnw test
./mvnw clean package
```

La suite incluye pruebas de autenticación, permisos, turnos, pagos, agendas, reseñas y chat, con H2 y servicios simulados en distintos escenarios. En Windows, reemplazá `./mvnw` por `.\mvnw.cmd` en PowerShell.

### Docker

```bash
docker build -t appointmee-back .
docker run --rm -p 8080:8080 --env-file /ruta/privada/appointmee.env appointmee-back
```

El archivo de entorno debe estar fuera del repositorio. La base debe ser accesible desde el contenedor. Para desplegar en otro dominio, revisá CORS, orígenes WebSocket, webhook de Mercado Pago y URL de recuperación; usá HTTPS/WSS.

### Recursos adicionales

- [Autenticación](AUTH.md) y [verificación de correo](EMAIL-VERIFICACION.md).
- [Infraestructura de tiempo real](docs/tiempo-real-productivo.md).
- [Colección Postman](postman/Appointme-Auth.postman_collection.json) y [prueba de carga k6](load-tests/realtime.js).

Parte de la documentación corresponde a etapas anteriores; ante diferencias, prevalece el código vigente.

---

## 👨‍💻 Equipo de desarrollo

- [Giovanni Morro Bai](https://github.com/giovannimb1)
- [Gonzalo Leonel López](https://github.com/gonnnza)

**Universidad Tecnológica Nacional — Facultad Regional Mar del Plata**

Tecnicatura Universitaria en Programación · Trabajo Final Integrador · 2026
