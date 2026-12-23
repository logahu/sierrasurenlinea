/** Estilos que comparten las pantallas de control escolar (cada una los agrega a los suyos). Vienen de su demo. */
export const ESTILOS_ESCOLAR = `
  .escolar-cabeza { margin-bottom: 1.1rem; }
  .escolar-cabeza .subtitulo { margin: 0; font-size: clamp(1.5rem, 3vw, 1.95rem); line-height: 1.1; }
  .escolar-cabeza .ayuda { margin: .6rem 0 0; }
  .guia { margin: .7rem 0 0; padding: .7rem .95rem; border-radius: .8rem; font-size: .95rem;
          background: color-mix(in srgb, var(--panel-acento) 12%, var(--superficie)); }
  .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(10.5rem, 1fr)); gap: .75rem; margin: 0 0 1.1rem; }
  .kpis div { container-type: inline-size; padding: .85rem 1rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: .95rem;
              box-shadow: 0 1px 2px rgb(42 31 26 / .06); display: flex; flex-direction: column-reverse; justify-content: flex-end; }
  .kpis dt { color: var(--tinta-suave); font-size: .9rem; }
  .kpis dd { margin: 0; font-family: var(--font-display); font-weight: 700; font-size: clamp(1.1rem, 13cqi, 1.8rem); line-height: 1.25; white-space: nowrap; font-variant-numeric: tabular-nums; }
  .kpis .mal dd, .rojo { color: #c0392b; }
  .kpis .bien dd { color: var(--acento-texto); }
  .dos { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 19rem), 1fr)); gap: 1rem; align-items: start; margin-bottom: 1rem; }
  .ficha { min-width: 0; margin-bottom: 1rem; padding: 1.1rem 1.15rem; gap: .85rem; background: var(--superficie); border: 1px solid var(--linea);
           border-radius: 1rem; box-shadow: 0 1px 2px rgb(42 31 26 / .06); }
  .dos > .ficha { margin-bottom: 0; }
  .ficha > * { min-width: 0; }
  .ficha h3 { margin: 0; font-family: var(--font-display); font-size: 1.2rem; display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; }
  .ficha h4 { margin: .3rem 0 0; font-size: .95rem; }
  .ficha > p { margin: 0; }
  .filtros { display: flex; flex-wrap: wrap; gap: .6rem; align-items: end; margin: 0 0 1rem; }
  .filtros > label { flex: 0 1 14rem; }
  .filtros > .busca { flex: 1 1 16rem; max-width: 26rem; }
  .formulario { display: grid; grid-template-columns: repeat(auto-fit, minmax(10rem, 1fr)); gap: .7rem; align-items: end; }
  .formulario > * { margin-block: 0; }
  .formulario .ancho { grid-column: 1 / -1; }
  .formulario .acciones { grid-column: 1 / -1; justify-content: flex-end; }
  .lista { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
  .lista li { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .6rem;
              padding: .7rem .9rem; border: 1px solid var(--linea); border-radius: .85rem; }
  .lista li.apagado { opacity: .6; }
  .lista a:not(.btn) { color: var(--acento-texto); }
  .lista small { display: block; color: var(--tinta-suave); }
  .tabla-escolar { width: 100%; border-collapse: collapse; font-size: .95rem; }
  .tabla-escolar th, .tabla-escolar td { text-align: left; padding: .6rem .5rem; border-bottom: 1px solid var(--linea); vertical-align: middle; }
  .tabla-escolar tbody tr:last-child > * { border-bottom: 0; }
  .tabla-escolar th { font-weight: 700; color: var(--tinta-suave); font-size: .84rem; }
  .tabla-escolar a:not(.btn) { color: var(--acento-texto); font-weight: 700; }
  .tabla-escolar small { display: block; color: var(--tinta-suave); }
  .tabla-escolar small.rojo { color: light-dark(#c0392b, #ff8a7c); font-weight: 700; }
  .tabla-escolar .fecha { white-space: nowrap; }
  .tabla-escolar .num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
  .tabla-escolar .botones { display: inline-flex; flex-wrap: wrap; justify-content: flex-end; gap: .4rem; }
  .tabla-escolar tr.cerrado td { color: var(--tinta-suave); }
  .desplazable { overflow-x: auto; }
  .chip-escolar { display: inline-block; font-size: .8rem; font-weight: 700; padding: .12rem .65rem; border-radius: 999px; white-space: nowrap;
                  background: var(--fondo-alt); color: var(--tinta); }
  :is(a, strong, .chip-escolar) + .chip-escolar { margin-left: .4rem; }
  .chip-escolar.alerta { background: #fbe4e1; color: #a52a1d; }
  .chip-escolar.bien { background: color-mix(in srgb, var(--panel-acento) 15%, var(--superficie)); color: var(--acento-texto); }
  .chip-escolar.oro { background: #f7ead0; color: #6b4e00; }
  .panel .btn.wa, .btn.wa { background: color-mix(in srgb, #25a35a 12%, var(--superficie)); border-color: #25a35a; color: light-dark(#14663a, #7ddba5); }
  a.btn { text-decoration: none; }
  a.btn:not(.primario, .wa) { color: inherit; }
  a.btn.primario { color: #fff; }
  .barra-avance { display: block; height: .6rem; border-radius: 99px; background: var(--fondo-alt); overflow: hidden; }
  .barra-avance span { display: block; height: 100%; background: var(--panel-acento); }
  .cifras { display: flex; flex-wrap: wrap; gap: 1.4rem; margin: 0; }
  .cifras div { display: grid; }
  .cifras strong { font-family: var(--font-display); font-size: 1.5rem; line-height: 1.2; font-variant-numeric: tabular-nums; }
  .cifras small { color: var(--tinta-suave); }
  .ficha details { border-top: 1px solid var(--linea); padding-top: .75rem; }
  .ficha details summary { cursor: pointer; font-weight: 700; color: var(--acento-texto); }
  .ficha details[open] summary { margin-bottom: .8rem; }
  @media (max-width: 37.5rem) {
    .filtros > label:not(.busca) { flex: 1 1 8.5rem; }
    .apila td.sobra { display: none; }
    .apila thead { display: none; }
    .apila tr { display: grid; padding: .7rem 0; border-bottom: 1px solid var(--linea); }
    .apila tbody tr:last-child { border-bottom: 0; }
    .apila td, .apila .num { display: flow-root; border: 0; padding: .2rem 0; text-align: left; white-space: normal; }
    .apila td[data-l] { padding-left: 7.5rem; }
    .apila td[data-l]::before { content: attr(data-l); float: left; width: 7rem; margin-left: -7.5rem; color: var(--tinta-suave); }
    .apila .botones { justify-content: flex-start; margin-top: .3rem; }
  }
  @media (prefers-color-scheme: dark) {
    .kpis .mal dd, .rojo { color: #ff8a7c; }
    .chip-escolar.alerta { background: #3b1f1b; color: #ff9c90; }
    .chip-escolar.oro { background: #3d3116; color: #f0c95a; }
  }
`;
