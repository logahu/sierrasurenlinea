# Control escolar con el diseño de su demo

Hugo lo pidió el 23/dic/2026. Mismo enfoque que Melgarejo y Taxis: el diseño de la demo con la funcionalidad que ya existe.

## Qué cambia
- **Resumen** de la escuela: alumnos, vencido, cobrado en el mes, familias en el portal, adeudos más altos y último aviso.
- **Menú**: Alumnos, Académico, Cobranza, Comunicación y Personal, antes de lo que ofrece el sitio.
- **Alumnos**: tutor, acceso al portal y saldo en la lista. **Expediente**: datos y tutores arriba, estado de cuenta abajo.
- **Cobranza**: indicadores, «Recordar» y «Cobrar» en cada renglón.
- **Calificaciones**: cuadro con todas las materias y el promedio; por materia para las observaciones (preescolar, solo así).
- **Asistencia**: letras A, F, R y J como en la demo. Abre en el primer grupo de quien entra.
- **Circulares, personal, caja, maestro y portal de familias**: mismas tarjetas, etiquetas y tablas que se apilan en el celular.

## API
Solo lectura y sin migraciones: `GET …/escolar/resumen` (administrador y encargado) y cuatro datos más en la lista de alumnos (`tutor`, `portal`, `saldo`, `saldoVencido`).

## Qué no cambia
Permisos, reglas de cobro, boleta impresa ni base de datos.

## Demo
Se quitó lo que la app no hace: recibo para imprimir o mandar por WhatsApp, importar solo los renglones buenos y «Pagos en línea» para Caja (lo ve la dirección en «Cobrar y pagos»). Queda para después.
