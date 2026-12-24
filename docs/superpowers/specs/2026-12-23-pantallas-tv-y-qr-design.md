# Pantallas para TV y códigos QR

**Para qué.** El consultorio y el salón quieren la agenda del día en una TV; el sitio de taxis, el tablero de la base; y los
negocios, un código impreso que lleve a agendar o a dejar su reseña. El diseño sale del «Modo TV» y de los códigos de la demo del consultorio.

## Enfoque

- **TV por enlace de solo lectura** (elegido). `/tv/agenda/{token}` y `/tv/taxis/{token}`. Se crea y se cancela en el panel;
  se guarda solo el hash. La alternativa, dejar la sesión del panel abierta en la TV, expone datos y permite tocar todo.
- **QR por una ruta propia** (elegido). `/qr/{negocio}/agendar|resena` cuenta el escaneo y redirige, así el enlace de reseñas puede
  cambiar sin reimprimir. Un QR directo a Google no se podría contar ni corregir.

## Reglas

- La TV no muestra teléfonos, notas ni montos; del cliente solo nombre e inicial. En taxis, nada del pasajero.
- Máximo 5 pantallas activas por módulo. Cancelada: la TV lo dice y deja de consultar.
- Agenda: cada minuto en horario. Base: cada 15 s en turno o con viajes. Fuera de eso, cada 30 min, para no mantener despierta la base de datos.
- Sin internet se queda lo último con un aviso. La hora sale del servidor.
- `/tv/…` no se registra como visita (el token iría en la ruta). `/qr/…` suma al contador, pero no como página ni como visitante;
  la página a la que lleva sí, con origen «qr».
- El panel nuevo vive en el núcleo (`admin/pantallas-tv.ts`), porque lo usan dos módulos que no se conocen.

## Fuera

NFC, sonido al llegar un viaje y anuncios en la TV.
