# La Lola · Comandas digitales para restaurante

<p align="center"><img src="docs/portada.jpg" alt="Comandas digitales para restaurante" width="100%"></p>

<p align="center">
<img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" alt="Java 21">
<img src="https://img.shields.io/badge/Spring_Boot-4-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 4">
<img src="https://img.shields.io/badge/Spring_Security-roles-6DB33F?logo=springsecurity&logoColor=white" alt="Spring Security">
<img src="https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8">
<img src="https://img.shields.io/badge/Flyway-15_migraciones-CC0200?logo=flyway&logoColor=white" alt="Flyway">
<img src="https://img.shields.io/badge/Docker-listo-2496ED?logo=docker&logoColor=white" alt="Docker">
</p>

> Proyecto real en producción, desarrollado por **Carlos Mosquera** ([Al Toque Sistemas](https://www.instagram.com/altoquesistemas/)) para un restaurante de comida criolla en Lima.
> Este repositorio es una copia pública del código, sin datos reales del negocio.

Sistema de comandas para un restaurante con menú del día: los **mozos** toman los pedidos desde el celular, la **cocina** los recibe al instante en una pantalla, y la **caja** cobra, controla el efectivo y cierra el día. El administrador ve las ventas y maneja la carta.

## Pantallas

<p align="center"><img src="docs/pantallas.jpg" alt="Pantallas del sistema en el celular" width="100%"></p>

## Qué hace

| Pantalla | Quién la usa | Para qué |
|---|---|---|
| **Mesas** (`/mozo`) | Mozo | Ve las mesas libres y ocupadas por zona, abre una mesa o un pedido para llevar. |
| **Pedido** (`/mozo/pedido`) | Mozo | Arma el pedido por categorías (entradas, segundos, bebidas), con presa a elegir, acompañamientos y notas, y lo envía a cocina. |
| **Cocina** (`/cocina`) | Cocina | Comandas en tiempo real por **WebSocket**, con aviso sonoro y colores según la demora. |
| **Caja** (`/caja`) | Caja | Cobra en efectivo, Yape, Plin o tarjeta, con vuelto y número de operación. |
| **Cierre** (`/caja/cierre`) | Caja | Fondo inicial, gastos y conteo del efectivo con diferencia. |
| **Inicio y Ventas** (`/admin`) | Admin | Ventas del día, reporte por rango, horas pico y exportación a Excel. |
| **Carta**, **Usuarios**, **Respaldo** | Admin | Platos, precios y stock de carnes; cuentas y roles; copias de seguridad de la base de datos. |
| **Carta pública** (`/carta`) | Clientes | Carta web con pedidos por WhatsApp. |

## Tecnologías

- **Backend:** Java 21, Spring Boot 4 (Web MVC, Data JPA, Security, Validation, WebSocket/STOMP).
- **Base de datos:** MySQL 8 con migraciones **Flyway** (`src/main/resources/db/migration`, de V1 a V15).
- **Frontend:** Thymeleaf, HTML, CSS y JavaScript, pensado primero para el celular.
- **Despliegue:** Docker (el `Dockerfile` está listo para Railway, Render u otro servidor).
- **Arquitectura:** por paquetes de dominio (`pedido`, `mesa`, `caja`, `catalogo`, `pago`, `reporte`, `usuario`, `respaldo`).

## Cómo correrlo en tu computadora

Necesitas **Java 21** y **MySQL 8**. La base de datos se crea sola.

```powershell
# Windows (PowerShell)
$env:DB_PASSWORD="tu-clave-de-mysql"
$env:ADMIN_PASSWORD="una-clave-segura"
.\mvnw.cmd spring-boot:run
```

```bash
# Linux / Mac
export DB_PASSWORD="tu-clave-de-mysql" ADMIN_PASSWORD="una-clave-segura"
./mvnw spring-boot:run
```

Abre <http://localhost:8080> y entra con el usuario `admin`.

| Variable | Para qué | Por defecto |
|---|---|---|
| `DB_URL` | Conexión a MySQL | `jdbc:mysql://localhost:3306/bd_rest_lola?...` |
| `DB_USER` / `DB_PASSWORD` | Usuario y clave de MySQL | `root` / `mysql` |
| `ADMIN_USER` / `ADMIN_PASSWORD` | Administrador que se crea la primera vez | `admin` |

## Seguridad

- No hay contraseñas en el código: todo va por variables de entorno.
- Acceso por roles (admin, caja, mozo, cocina) con Spring Security.
- Los precios se calculan siempre en el servidor con la carta.

---

Desarrollado por **Carlos Mosquera** · Desarrollador Full Stack · [GitHub](https://github.com/CMMB-29)
