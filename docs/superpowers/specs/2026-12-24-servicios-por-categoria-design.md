# Servicios por categoría en la página de citas

**Para qué.** Estudio Melgarejo tiene 36 servicios: en el celular había que recorrer 36 tarjetas para llegar al horario.

## Enfoque

- **Categorías que se abren, una a la vez** (elegido por Hugo el 24/dic/2026, con maqueta). Con más de 8 servicios; con menos, la lista de siempre.
- Descartado: solo hacer las tarjetas más bajas (siguen siendo 36) o paginar (esconde los servicios sin decir cuáles hay).

## Reglas

- Orden de categorías del negocio; las vacías no salen. Se ven 6 y «Ver más»; con uno de sobra salen todos.
- `?categoria=…` abre esa categoría. El buscador ignora acentos y busca en nombre, descripción y categoría.
- La foto sale si es propia: una imagen repetida entre servicios es la de relleno. «Ver detalles» sale si su página agrega algo (foto, galería o características, sin contar la duración).
- La barra de abajo sale con algo elegido y mientras el horario queda más abajo.
- Desde 56rem de ancho el horario se queda fijo; si no cabe, se desplaza por dentro.
- Solo en los negocios de `PAGINAS_CON_APARTADO`. Sin cambios en la base de datos ni en la API.
