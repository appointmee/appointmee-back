# 🐝 AppointMee — Backend

![Java](https://img.shields.io/badge/Java-21-E76F00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.0.5-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?logo=docker&logoColor=white)

**API REST para la gestión de turnos, sucursales, servicios y equipos de trabajo.**

[Aplicación web](https://appointmee.duckdns.org) · [API](https://appointmee.duckdns.org/api) · [Repositorio frontend](https://github.com/appointmee/appointmee-front)

------------------------------------------------------------------------

## 📌 Sobre el proyecto

AppointMee conecta a clientes con establecimientos de distintos rubros.
Permite descubrir sucursales y servicios, consultar la disponibilidad de
profesionales y reservar turnos. A su vez, los establecimientos pueden
administrar sus sucursales, servicios, empleados y agendas desde una
única plataforma.

Este repositorio contiene la API, las reglas de negocio, la seguridad,
la persistencia y las integraciones del backend. Fue desarrollado como
Trabajo Final Integrador de la Tecnicatura Universitaria en Programación
de la UTN, Facultad Regional Mar del Plata.

------------------------------------------------------------------------

## 🚀 Funcionalidades principales

- **Usuarios y autenticación:** registro, verificación de cuenta, inicio
  de sesión, renovación de sesión, recuperación de contraseña y gestión
  de perfiles.
- **Sucursales:** alta, edición y baja lógica; categorías, ubicación,
  imágenes, reseñas y descubrimiento de establecimientos.
- **Servicios y empleados:** administración de servicios, precios y
  duración; invitaciones, asignaciones, días laborables y disponibilidad
  de profesionales.
- **Turnos:** consulta de disponibilidad, reservas, cancelaciones,
  agendas e historial de turnos.
- **Reseñas:** puntuaciones y comentarios asociados a turnos realizados.
- **Comunicación:** chat vinculado a turnos y notificaciones en tiempo
  real.
- **Estadísticas:** indicadores de actividad, demanda y cancelaciones
  para empleadores y administradores.
- **Administración:** gestión de usuarios, sucursales y solicitudes de
  empleador.

### Roles de usuario

| Rol             | Responsabilidad                                                                           |
|-----------------|-------------------------------------------------------------------------------------------|
| `CLIENTE`       | Explorar sucursales y servicios, reservar turnos, consultar su agenda y publicar reseñas. |
| `EMPLEADO`      | Consultar y gestionar los turnos que tiene asignados.                                     |
| `EMPLEADOR`     | Administrar sucursales, servicios, empleados, horarios y agendas.                         |
| `ADMINISTRADOR` | Gestionar usuarios, sucursales y solicitudes de empleador.                                |

------------------------------------------------------------------------

## 🛠️ Tecnologías

| Tecnología                          | Uso                                                        |
|-------------------------------------|------------------------------------------------------------|
| Java 21 y Spring Boot 4.0.5         | API REST y lógica de negocio.                              |
| Spring Security, JWT y BCrypt       | Autenticación, autorización y protección de credenciales.  |
| Spring Data JPA y Hibernate         | Persistencia y consultas.                                  |
| PostgreSQL / Supabase               | Base de datos relacional.                                  |
| WebSocket, STOMP y Spring Messaging | Chat y notificaciones en tiempo real.                      |
| Redis                               | Distribución de eventos en tiempo real cuando se habilita. |
| Web Push                            | Notificaciones push opcionales.                            |
| Cloudinary                          | Almacenamiento de imágenes.                                |
| Resend                              | Envío de correos electrónicos.                             |
| Mercado Pago SDK                    | Integración de cobros online.                              |
| Springdoc OpenAPI y Actuator        | Documentación de API y observabilidad.                     |
| Maven, Docker, JUnit y H2           | Construcción, despliegue y pruebas.                        |

------------------------------------------------------------------------

## 🏗️ Arquitectura

El backend utiliza una organización por funcionalidades (*package by
feature*). Cada módulo agrupa los controladores, servicios,
repositorios, entidades y DTOs relacionados con su responsabilidad.

```text
src/main/java/com/gg/turnlook/
├── auth/                 # Autenticación, JWT y sesiones
├── common/               # DTOs, utilidades y excepciones compartidas
├── config/               # Configuración y seguridad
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

Los controladores exponen los endpoints HTTP y delegan las reglas de
negocio a los servicios. La persistencia se realiza mediante
repositorios JPA sobre PostgreSQL. El frontend consume la API mediante
HTTP/JSON y utiliza WebSocket/STOMP para las funciones de tiempo real.

### Reglas de negocio destacadas

- La disponibilidad se calcula para los próximos **70 días**,
  considerando duración del servicio, horarios de apertura,
  asignaciones, días laborables y cierres excepcionales.
- Se controla que un empleado no tenga asignado el mismo día laborable
  en distintas sucursales.
- Los cierres excepcionales afectan la disponibilidad y provocan la
  cancelación de las reservas activas alcanzadas por el cierre.
- Se mantiene una separación mínima de **30 minutos** entre turnos
  pendientes o confirmados de un mismo cliente.
- Los turnos confirmados pueden cancelarse con al menos **seis horas de
  anticipación**.
- Se permite una reseña por turno realizado. Las reseñas conservan su
  historial aunque el servicio deje de estar activo o el empleado ya no
  pertenezca a la sucursal.
- El chat está asociado al turno y restringido a sus participantes.
  Permanece disponible hasta tres días después de su finalización y se
  cierra cuando el turno se cancela.

------------------------------------------------------------------------

## ⚙️ Instalación local

### 1. Requisitos

- Git.
- JDK 21.
- PostgreSQL local o una base de desarrollo en Supabase.
- Credenciales de los servicios externos utilizados por el entorno.
- Docker opcional. El repositorio incluye Maven Wrapper.

### 2. Clonar el repositorio

```bash
git clone https://github.com/appointmee/appointmee-back.git
cd appointmee-back
```

### 3. Preparar la base de datos

La configuración utiliza `spring.jpa.hibernate.ddl-auto=validate`. Por
lo tanto, **una base de datos vacía no alcanza para iniciar la
aplicación**: debe existir previamente un esquema compatible con las
entidades actuales.

Los scripts ubicados en `src/main/resources/db/` son actualizaciones
incrementales, no un instalador completo desde cero. Aplicá únicamente
los scripts que falten y respetá las dependencias entre ellos. Antes de
ejecutar cambios sobre una base existente, realizá un respaldo.

### 4. Configurar las variables de entorno

Las credenciales se configuran mediante variables de entorno y no deben
guardarse en el repositorio. Las principales variables utilizadas por
`application.properties` son:

| Variable                     | Descripción                                      |
|------------------------------|--------------------------------------------------|
| `SPRING_DATASOURCE_URL`      | URL JDBC de PostgreSQL.                          |
| `SPRING_DATASOURCE_USERNAME` | Usuario de la base de datos.                     |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de la base de datos.                  |
| `JWT_SECRET`                 | Secreto de firma JWT, de al menos 32 bytes.      |
| `MP_ACCESS_TOKEN`            | Credencial de la integración de Mercado Pago.    |
| `CLOUDINARY_CLOUD_NAME`      | Nombre del cloud de Cloudinary.                  |
| `CLOUDINARY_API_KEY`         | API key de Cloudinary.                           |
| `CLOUDINARY_API_SECRET`      | API secret de Cloudinary.                        |
| `RESEND_API_KEY`             | API key de Resend.                               |
| `RESEND_FROM`                | Remitente autorizado para el envío de correos.   |
| `AUTH_PASSWORD_RESET_URL`    | URL del frontend para restablecer la contraseña. |

Ejemplo de configuración para Linux/macOS:

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://localhost:5432/appointmee'
export SPRING_DATASOURCE_USERNAME='postgres'
export SPRING_DATASOURCE_PASSWORD='TU_CONTRASENA'
export JWT_SECRET='REEMPLAZAR_POR_UN_SECRETO_SEGURO_DE_AL_MENOS_32_BYTES'
export AUTH_PASSWORD_RESET_URL='http://localhost:4200/reset-password'
```

En Windows PowerShell, utilizá `$env:NOMBRE_VARIABLE = 'valor'` para
definir cada variable.

Redis y Web Push son configuraciones opcionales y permanecen
deshabilitadas por defecto. Para habilitarlas, consultá
`docs/tiempo-real-productivo.md` y configurá las propiedades
correspondientes (`REALTIME_REDIS_ENABLED`, `REDIS_URL`,
`WEBPUSH_ENABLED` y las claves VAPID).

### 5. Iniciar el servidor

**Linux / macOS:**

```bash
./mvnw spring-boot:run
```

**Windows (PowerShell):**

```powershell
.\mvnw.cmd spring-boot:run
```

La API local queda disponible en <http://localhost:8080>. Para utilizar
la aplicación completa, iniciá también el
[frontend](https://github.com/appointmee/appointmee-front).

------------------------------------------------------------------------

## 📡 API y documentación

Con el backend en ejecución:

- Swagger UI: <http://localhost:8080/swagger-ui/index.html>
- OpenAPI: <http://localhost:8080/v3/api-docs>

### Endpoints representativos

| Método | Ruta                                                                 |
|--------|----------------------------------------------------------------------|
| `POST` | `/auth/register`                                                     |
| `POST` | `/auth/login`                                                        |
| `POST` | `/auth/refresh`                                                      |
| `GET`  | `/usuarios/me`                                                       |
| `GET`  | `/sucursales/recomendaciones`                                        |
| `GET`  | `/turnos/disponibilidad/empleado/{empleadoId}/servicio/{servicioId}` |
| `POST` | `/turnos/registrar`                                                  |
| `GET`  | `/conversaciones`                                                    |
| `GET`  | `/notificaciones`                                                    |

Los recursos protegidos requieren `Authorization: Bearer <access_token>`
y los permisos correspondientes. El canal de tiempo real utiliza
WebSocket/STOMP en `/ws`, con autenticación JWT durante la conexión.

------------------------------------------------------------------------

## 🧪 Pruebas

Ejecutar la suite:

```bash
./mvnw test
```

Generar el artefacto:

```bash
./mvnw clean package
```

En Windows PowerShell, reemplazá `./mvnw` por `.\mvnw.cmd`.

El proyecto incluye pruebas de autenticación, autorización, turnos,
agendas, sucursales, reseñas, notificaciones y chat. Se utilizan H2 y
servicios simulados en los escenarios que lo requieren.

------------------------------------------------------------------------

## 📦 Docker

El repositorio incluye un `Dockerfile` multi-stage basado en Maven y
Eclipse Temurin 21.

```bash
docker build -t appointmee-back .
docker run --rm -p 8080:8080 --env-file /ruta/privada/appointmee.env appointmee-back
```

El archivo de variables debe mantenerse fuera del repositorio. La base
de datos configurada debe ser accesible desde el contenedor.

------------------------------------------------------------------------

## 👨‍💻 Equipo de desarrollo

- [Giovanni Morro Bai](https://github.com/giovannimb1)
- [Gonzalo Leonel López](https://github.com/gonnnza)

**Universidad Tecnológica Nacional — Facultad Regional Mar del Plata**

Tecnicatura Universitaria en Programación · Trabajo Final Integrador ·
2026
