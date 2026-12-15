/** Estilos que comparten las pantallas de control escolar (cada una los agrega a los suyos). */
export const ESTILOS_ESCOLAR = `
  .escolar-cabeza .subtitulo { margin: 0 0 .25rem; }
  .ficha { margin-bottom: 1rem; }
  .ficha h3 { margin: 0 0 .6rem; font-size: 1.05rem; display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; }
  .formulario { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .6rem; align-items: end; }
  .formulario .ancho { grid-column: 1 / -1; }
  .formulario .acciones { grid-column: 1 / -1; justify-content: flex-end; }
  .lista { list-style: none; margin: 0; padding: 0; display: grid; gap: .45rem; }
  .lista li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .5rem;
              padding: .55rem .8rem; border: 1px solid var(--linea); border-radius: var(--panel-radio); }
  .lista li.apagado { opacity: .6; }
  .lista a:not(.btn) { color: var(--acento-texto); }
  .lista a.btn { text-decoration: none; color: inherit; }
  .lista small { display: block; color: var(--tinta-suave); }
  .tabla-escolar { width: 100%; border-collapse: collapse; font-size: .92rem; }
  .tabla-escolar th, .tabla-escolar td { text-align: left; padding: .45rem .5rem; border-bottom: 1px solid var(--linea); vertical-align: top; }
  .tabla-escolar th { font-weight: 600; color: var(--tinta-suave); font-size: .82rem; }
  .tabla-escolar a { color: var(--acento-texto); }
  .tabla-escolar .fecha { white-space: nowrap; }
  .tabla-escolar .num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
  .tabla-escolar tr.vencido td { background: color-mix(in srgb, #d6336c 7%, transparent); }
  .tabla-escolar tr.cerrado td { color: var(--tinta-suave); }
  .desplazable { overflow-x: auto; }
  .chip-escolar { display: inline-block; font-size: .75rem; padding: .1rem .5rem; border-radius: 999px; border: 1px solid var(--linea); }
  .chip-escolar.alerta { background: color-mix(in srgb, #d6336c 14%, var(--superficie)); border-color: #e6a6ad; }
  .chip-escolar.bien { background: color-mix(in srgb, var(--follaje) 14%, var(--superficie)); border-color: var(--follaje); }
  .cifras { display: flex; flex-wrap: wrap; gap: 1.2rem; margin: 0 0 .6rem; }
  .cifras div { display: grid; }
  .cifras strong { font-size: 1.25rem; font-variant-numeric: tabular-nums; }
  .cifras small { color: var(--tinta-suave); }
`;
