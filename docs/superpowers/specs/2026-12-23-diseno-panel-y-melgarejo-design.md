# Diseño de las demos en la app: panel y Estudio Melgarejo

Aprobado por Hugo el 23/dic/2026 sobre las maquetas: https://claude.ai/artifact/TkojXnztaUWeZiSSXjfbUy

## Qué se busca
Que la app se vea como las demos, sin cambiar lo que ya hace. Las demos futuras serán la base de los negocios nuevos.

## Alcance
1. **Panel (todos los negocios):** tarjetas, tablas, botones e indicadores con el estilo de la demo del consultorio. El acento es el color de cada negocio.
2. **Menú único:** en computadora, las secciones del negocio van dentro del menú lateral. En celular siguen la barra de abajo y la tira de secciones.
3. **Agenda:** indicadores (citas, por confirmar, realizadas, espacios libres), columnas con avatar y detalle como panel lateral.
4. **Página de Melgarejo:** portada nueva y apartado en una sola pantalla (servicio, persona, día y hora).
5. **Demo del consultorio:** se oculta lo que no existe (lista `OCULTAS`).

## Lo que no cambia
API, permisos, anticipos, WhatsApp, carrito guardado y la página `/estudio-melgarejo/pedido`. No hay migraciones.

## No entra
«Nueva cita» desde el panel, expediente, referidos, lista de espera y reseñas en el panel (plan del negocio). Escolar y taxis reciben el estilo común; sus pantallas propias van en otro PR.

## Enfoques
- **A. Un diseño común (elegido):** un solo juego de estilos y componentes.
- **B. Un diseño por giro:** varios juegos que mantener.
- **C. Conectar el HTML de las demos:** duplicaría sesión, permisos y pruebas.

## Decisiones de construcción
- El apartado en una pantalla se enciende por negocio (`PAGINAS_CON_APARTADO`). Hoy solo Melgarejo; Lash Studio no, porque aún no atiende citas en línea.
- El envío del pedido sale de `PedidoPage` a un servicio (`EnviarPedido`) que usan las dos pantallas.
- Melgarejo usa verde salvia en el panel, porque su color (casi negro) no se distingue en modo oscuro.
