# Rol de turnos de los sitios de taxis

Hugo pidió desarrollarlo el 23/dic/2026: la demo y la propuesta comercial lo ofrecen y la app no lo tenía.

## Reglas
1. Fila por sitio con los choferes en servicio, con unidad y sin viaje. El primero recibe el siguiente viaje.
2. Se entra al final al iniciar turno, regresar de comida o permiso, o terminar un viaje.
3. Se sale al tomar un viaje, ir a comer, pedir permiso o terminar turno.
4. Si rechaza o no contesta a tiempo, pasa al final y se le ofrece al que sigue.
5. Si el pasajero cancela antes de que llegue, regresa al frente.
6. La base mueve lugares (queda en el historial) y puede asignar a quien quiera; al que le tocaba conserva su lugar.
7. Cada viaje se ofrece una vez a cada chofer. Si nadie lo toma queda abierto para cualquiera.

## Decisiones propias, por confirmar con el sitio
- Se activa por sitio en «Turno»; nace **apagado**. Lo cambian el presidente y el administrador, no la base.
- 30 segundos para contestar (de 15 a 120). La propuesta dice 15: es poco si el aviso tarda en llegar al celular.
- Si el taxi ya había llegado cuando se cancela, va al final (la regla solo habla de «antes de que llegue»).
- Los viajes programados con chofer apartado no pasan por el rol.

## Cómo funciona
`RolDeTurnos.alDia` compara la fila guardada (`taxi_rol`) con quién está libre y la pone al día; se llama después de cada
cambio, al consultar y al vencer una oferta. La oferta vive en el viaje (`oferta_chofer_id`, `oferta_vence`) y lo que
cada quien dejó pasar en `taxi_oferta`. Bloqueos: primero el sitio, luego los viajes. Migración V68.

Con rol, `disponibles` de `/api/chofer/viajes` trae solo lo que ese chofer puede tomar, así que `tomar` no cambia.

## Formas consideradas
- **Fila calculada solo con horas** (sin tabla): no permite que la base mueva lugares.
- **Mover la fila en cada operación:** hay que acordarse en cada camino nuevo; un olvido deja a alguien fuera.
- **Comparar y poner al día (elegida):** se corrige sola si algo cambió por otro lado.
