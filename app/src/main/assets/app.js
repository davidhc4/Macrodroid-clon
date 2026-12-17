const $ = (selector) => document.querySelector(selector);
const main = $('main'),
  nav = $('nav'),
  sheet = $('#sheet');
const pages = {
  home: ['Inicio', 'layout-grid'],
  macros: ['Macros', 'layers'],
  templates: ['Plantillas', 'library'],
  settings: ['Ajustes', 'settings-2'],
};
const groups = { triggers: 'Disparadores', actions: 'Acciones', conditions: 'Restricciones' };
const catalog = {
  triggers: {
    manual: ['Manual', 'hand'],
    posted: ['Notificación recibida', 'bell'],
    removed: ['Notificación eliminada', 'bell-off'],
    time: ['Hora del día', 'clock-3'],
    plug: ['Conectar cargador', 'battery-charging'],
    unplug: ['Desconectar cargador', 'unplug'],
    unlock: ['Desbloquear teléfono', 'lock-open'],
    on: ['Encender pantalla', 'sun'],
    off: ['Apagar pantalla', 'moon'],
    low: ['Batería baja', 'battery-low'],
  },
  actions: {
    notify: ['Mostrar notificación', 'bell'],
    vibrate: ['Vibrar', 'vibrate'],
    toast: ['Mensaje breve', 'message-square'],
    add: ['Incrementar variable', 'plus'],
    set: ['Asignar variable', 'variable'],
    wait: ['Esperar', 'timer'],
    record: ['Registrar evento', 'history'],
    say: ['Leer en voz alta', 'speech'],
    volume: ['Volumen multimedia', 'volume-2'],
    launch: ['Abrir aplicación', 'app-window'],
  },
  conditions: {
    charging: ['Cargando', 'battery-charging'],
    battery: ['Sin cargar', 'unplug'],
    above: ['Batería mínima', 'battery-charging'],
    below: ['Batería máxima', 'battery-low'],
    range: ['Franja horaria', 'clock-3'],
    awake: ['Pantalla encendida', 'sun'],
    asleep: ['Pantalla apagada', 'moon'],
    equals: ['Valor de variable', 'variable'],
  },
};
const Gmail = 'com.google.android.gm';
const presets = [
  [
    'A.R.I.S. Intelligence - Mail Monitor',
    'Correo',
    { type: 'posted', app: Gmail, appName: 'Gmail' },
    [{ type: 'add', key: 'intelligence_mail_count', value: '1' }],
  ],
  [
    'Buenos días',
    'Diario',
    { type: 'time', value: '08:00' },
    [{ type: 'say', value: 'Buenos días. Son las {hora}.' }],
  ],
  [
    'Carga iniciada',
    'Energía',
    { type: 'plug' },
    [{ type: 'notify', value: 'Cargador conectado a las {hora}' }],
  ],
  ['Cargador desconectado', 'Energía', { type: 'unplug' }, [{ type: 'vibrate' }]],
  [
    'Batería baja',
    'Energía',
    { type: 'low' },
    [{ type: 'vibrate' }, { type: 'notify', value: 'Es hora de cargar el teléfono' }],
  ],
  [
    'Contador de desbloqueos',
    'Diario',
    { type: 'unlock' },
    [{ type: 'add', key: 'desbloqueos', value: '1' }],
  ],
  ['Volumen nocturno', 'Sonido', { type: 'time', value: '22:00' }, [{ type: 'volume', value: '15' }]],
  [
    'Pausa de un minuto',
    'Diario',
    { type: 'manual' },
    [{ type: 'wait', value: '60' }, { type: 'vibrate' }, { type: 'toast', value: 'Pausa terminada' }],
  ],
];
let imported,
  state,
  page = 'home',
  draft,
  filter = 'Todas',
  query = '',
  timer;
const escapeText = (value) =>
  String(value == null ? '' : value).replace(
    /[&<>"']/g,
    (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char],
  );
const clone = (obj) => JSON.parse(JSON.stringify(obj));
const send = (name, value = '') => Android.send(name, String(value));
const icon = (key) =>
  `<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${icons[key]}</svg>`;
function button(command, content, style = '', label = '') {
  return `<button type="button" data-do="${command}" class="${style}" ${label ? `aria-label="${escapeText(label)}"` : ''}>${content}</button>`;
}
const square = (cmd, key, label, style = '') => button(cmd, icon(key), 'square ' + style, label);
const toggle = (cmd, on) => button(cmd, '', 'switch ' + (on ? 'on' : ''), on ? 'Desactivar' : 'Activar');
const heading = (text, more = '') => `<div class="heading"><h2>${text}</h2>${more}</div>`;
const input = (key, label, value = '', type = 'text', options = '') =>
  `<label>${label}<input id="${key}" type="${type}" value="${escapeText(value)}" ${options}></label>`;
const check = (key, label, on) =>
  `<label class="row"><input id="${key}" type="checkbox" ${on ? 'checked' : ''}>${label}</label>`;
const item = (cmd, key, label, sub = '', tone = 'actions') =>
  button(
    cmd,
    `<span class="icon ${tone}">${icon(key)}</span><span class="grow">${escapeText(label)}<small>${escapeText(sub)}</small></span>${icon('chevron-right')}`,
    'item',
  );
const more = (cmd, title) => button(cmd, title + icon('chevron-right'));
function toast(message) {
  clearTimeout(timer);
  $('#toast').textContent = message;
  $('#toast').hidden = false;
  timer = setTimeout(() => ($('#toast').hidden = true), 2700);
}
function modal(title, body) {
  sheet.innerHTML = `<header><h2 class="grow">${escapeText(title)}</h2>${square('close', 'x', 'Cerrar')}</header>${body}`;
  $('#shade').hidden = false;
  document.body.style.overflow = 'hidden';
  sheet.scrollTop = 0;
}
function closeSheet() {
  $('#shade').hidden = true;
  sheet.innerHTML = '';
  document.body.style.overflow = '';
}
function update(data) {
  state = data;
  document.body.classList.toggle('black', Boolean(state.amoled));
  if (!draft && !$('#query:focus')) render();
}
function go(destination) {
  closeSheet();
  page = destination;
  filter = 'Todas';
  query = '';
  draft = null;
  render();
  scrollTo(0, 0);
}
function back() {
  if (!$('#shade').hidden) closeSheet();
  else if (draft)
    modal(
      '¿Descartar los cambios?',
      button('discard', 'Descartar', 'danger') + ' ' + button('close', 'Seguir editando', 'secondary'),
    );
  else if (page === 'log' || page === 'vars') go('home');
  else if (page !== 'home') go('home');
  else return false;
  return true;
}
function arisPanel() {
  const status = !state.active
    ? 'Rutinas en pausa'
    : !state.morning
      ? 'Desactivado'
      : !state.access
        ? 'Falta acceso'
        : !state.connected
          ? 'Sin conexión al Reloj'
          : !state.monitor
            ? 'Servicio detenido'
            : 'En espera';
  const count = Number(state.vars.intelligence_mail_count || 0);
  const profile = state.salutation ? 'Señor ' + state.salutation : 'Personalizar saludo';
  const statusRow = (key, title, sub, ready) =>
    `<div class="module"><span class="glyph">${icon(key)}</span><span class="grow"><b>${title}</b><small>${escapeText(sub)}</small></span><span class="indicator ${ready ? 'lit' : ''}"></span></div>`;
  return `<section class="panel dawn">
    <div class="row"><span class="grow">AVALON  /  A.R.I.S.</span>${toggle('morning', state.morning)}</div>
    <h2>Morning Protocol</h2><small>${state.running ? 'En curso' : status}</small>
    <div class="row">${state.running ? button('stop', icon('circle-pause') + 'Detener', 'danger') : button('preview', icon('play') + 'Probar voz e informe', 'primary')}
    ${square('profile', 'sliders-horizontal', 'Perfil de voz y música', 'secondary')}</div></section>
    ${!state.active ? button('power', 'Reanudar Rutinas', 'secondary full') : ''}
    ${!state.access ? item('access', 'bell', 'Permitir lectura de notificaciones', 'Android necesita este acceso para Reloj y Gmail', 'triggers') : !state.connected ? item('access', 'bell-off', 'Reconectar notificaciones', 'Desactiva y vuelve a activar el acceso de Rutinas', 'triggers') : ''}
    ${!state.notify ? item('notify', 'message-square', 'Permitir avisos de Rutinas', 'Servicio activo y acceso a la música') : ''}
    ${heading('Módulos', more('go:log', 'Registro'))}
    <div class="panel modules">
      ${statusRow('alarm-clock', 'Awakening', state.connected ? 'Reloj conectado · espera de 2 s' : 'Esperando conexión', state.connected && state.morning && state.active)}
      ${statusRow('clock-3', 'Chronos', 'Hora y fecha del teléfono', true)}
      ${statusRow('battery-charging', 'Pulse', 'Carga, temperatura y estado', true)}
      ${statusRow('sun', 'Atmosphere', 'Fusagasugá · Open-Meteo', true)}
      ${statusRow('bell', 'Intelligence', state.mail ? count + ' avisos de Gmail acumulados' : 'Monitor de Gmail inactivo', state.mail && state.connected && state.active)}
      ${statusRow('audio-lines', 'Soundtrack', state.playlist ? 'YouTube Music · experimental' : 'Sin playlist', state.playlist)}
    </div>
    ${item('mail', 'variable', 'Intelligence · Mail Monitor', state.mail ? 'Editar filtros y acciones' : 'Configurar el contador de Gmail', 'purple')}
    ${item('profile', 'speech', profile, 'Español de España · Tono 40 · Velocidad 45', 'conditions')}
    ${item('go:log', 'activity', 'Registro de eventos', state.log[0] || 'Aún no hay eventos')}
    <small>La prueba conserva el contador y omite la música. Para detectar la alarma con la pantalla bloqueada, activa el inicio automático y la batería sin restricciones en HyperOS.</small>`;
}
function profileEditor() {
  const voices = { auto: 'Voz 7 si está disponible' };
  (state.voices || []).forEach((name, i) => (voices[name] = i + 1 + ' · ' + name));
  if (state.voice && !voices[state.voice]) voices[state.voice] = state.voice;
  modal(
    'Voz y música',
    input('salutation', 'Nombre después de «señor»', state.salutation, 'text', 'maxlength="40"') +
      select('voice', 'Español de España', voices, state.voice || 'auto') +
      '<small>Prueba el informe para cargar las voces locales. La numeración depende del motor de Android.</small>' +
      input('playlist', 'Enlace de YouTube Music o ID de playlist', state.playlist) +
      '<small>Opcional. Al terminar el informe real se solicitará la reproducción si la sesión lo permite y aparecerá un aviso con acceso a la lista.</small>' +
      button('saveprofile', 'Guardar perfil', 'primary'),
  );
}
function openMail() {
  const index = state.macros.findIndex(
    (m) =>
      m.triggers.some((t) => t.type === 'posted' && t.app === Gmail) &&
      m.actions.some((a) => a.type === 'add' && a.key === 'intelligence_mail_count'),
  );
  if (index < 0) return edit(-1, presets[0]);
  edit(index);
  if (!draft.enabled) toast('Esta macro está pausada. Actívala en Macros.');
}

function render() {
  if (draft) return editor();
  nav.hidden = false;
  nav.innerHTML = Object.entries(pages)
    .map(([id, [name, key]]) => button('go:' + id, icon(key) + name, page === id ? 'selected' : ''))
    .join('');
  const titles = {
    aris: 'A.R.I.S.',
    log: 'Registro de eventos',
    vars: 'Variables globales',
    home: 'Rutinas',
    macros: 'Macros',
    templates: 'Plantillas',
    settings: 'Ajustes',
  };
  let right = '';
  if (page === 'home')
    right = button(
      'power',
      icon('power') + (state.active ? 'Activo' : 'En pausa'),
      'pill' + (state.active ? '' : ' off'),
    );
  if (page === 'macros') right = button('new', icon('plus') + 'Crear', 'primary');
  if (page === 'log' && state.log.length) right = square('clear', 'trash-2', 'Vaciar registro');
  main.innerHTML = `<header>${pages[page] ? '' : square('back', 'arrow-left', 'Volver')}<h1 class="grow">${titles[page]}</h1>${right}</header>`;
  if (page === 'home') {
    const count = state.macros.filter((m) => m.enabled).length;
    main.innerHTML += `<div class="panel hero">${icon('zap')}<h2>${count} ${count === 1 ? 'macro' : 'macros'}</h2>
      <small>${state.active ? (state.macros.length ? 'Activas de un total de ' + state.macros.length : 'Crea tu primera automatización') : 'Automatización en pausa'}</small>
      ${button('new', icon('plus') + 'Crear macro', 'primary')}</div>
      <div class="panel entry">${item('go:aris', 'alarm-clock', 'A.R.I.S. Morning Protocol', state.running ? 'En curso' : state.morning ? 'Configurar y revisar el registro' : 'Configurar el despertar por voz', 'conditions')}</div>
      ${heading('Accesos rápidos')}<div class="grid">${[
        ['go:vars', 'variable', 'Variables', 'purple'],
        ['go:log', 'activity', 'Actividad', 'actions'],
        ['favorites', 'star', 'Favoritas', 'triggers'],
        ['go:templates', 'library', 'Plantillas', 'conditions'],
      ]
        .map(([cmd, key, name, tone]) => button(cmd, icon(key) + name, 'tile ' + tone))
        .join('')}</div>
      ${heading('Ejecución rápida', more('go:macros', 'Ver todas'))}
      <div class="panel">${state.macros.length ? state.macros.map((m, i) => item('run:' + i, 'play', m.name, m.enabled ? 'Probar acciones' : 'Prueba manual · desactivada', 'conditions')).join('') : item('preset:0', 'bell', 'Contador de Gmail', 'Configurar desde una plantilla')}</div>`;
  } else if (page === 'aris') {
    main.innerHTML += arisPanel();
  } else if (page === 'vars') {
    main.innerHTML +=
      Object.entries(state.vars)
        .map(
          ([key, value], i) =>
            `<div class="panel row"><span class="grow">${escapeText(key)}</span><b class="counter">${value}</b>${square('reset:' + i, 'history', 'Poner a cero')}</div>`,
        )
        .join('') || '<p class="empty">Una macro crea la variable al asignarle su primer valor.</p>';
  } else if (page === 'log') {
    main.innerHTML +=
      state.log.map((line) => `<div class="panel">${escapeText(line)}</div>`).join('') ||
      '<p class="empty">Aún no hay ejecuciones.</p>';
  } else if (page === 'settings') {
    main.innerHTML +=
      heading('Permisos') +
      `<div class="panel">${item('access', 'bell', 'Leer notificaciones', state.access ? 'Acceso concedido' : 'Permite filtrar avisos de las apps elegidas')}
      ${item('notify', 'message-square', 'Enviar notificaciones', state.notify ? 'Permitido' : 'Permitir en Android', 'purple')}</div>
      ${heading('Preferencias')}<div class="panel">
      <div class="row"><span class="grow">Negro AMOLED</span>${toggle('amoled', state.amoled)}</div>
      <label>Entradas en el registro<select id="limit">${[20, 50, 100].map((n) => `<option ${state.limit === n ? 'selected' : ''}>${n}</option>`).join('')}</select></label></div>
      ${heading('Copias de seguridad')}<div class="panel">
      ${item('export', 'download', 'Exportar macros', 'Guardar en formato JSON', 'conditions')}
      ${item('import', 'upload', 'Importar macros', 'Se añaden desactivadas', 'purple')}</div>
      <small>Rutinas 0.3.0 · Motor adaptado de Easer<br>GPL v3 o posterior · Iconos Lucide</small>`;
  } else {
    main.innerHTML += `<input id="query" type="search" placeholder="Buscar por nombre o categoría" value="${escapeText(query)}"><div class="chips"></div><div id="list"></div>`;
    list();
  }
}
function summary(block) {
  if (block.app)
    return [block.appName || block.app, block.title, block.value].filter(Boolean).join(' · ');
  if (block.type === 'launch') return block.appName || block.value;
  if (block.key) return block.key + (block.type === 'add' ? ' + ' : ' = ') + block.value;
  if (block.type === 'range') return block.value + ' – ' + block.end;
  if (['volume', 'below', 'above'].includes(block.type)) return block.value + ' %';
  if (block.type === 'wait') return block.value + ' s';
  return block.value || '';
}
function row(group, block) {
  const [title, key] = catalog[group][block.type];
  return `<div class="block ${group}">${icon(key)}<span class="grow">${title}<small>${escapeText(summary(block))}</small></span></div>`;
}
function list() {
  const templates = page === 'templates';
  const filters = templates
    ? ['Todas', ...new Set(presets.map((t) => t[1]))]
    : ['Todas', 'Favoritas', 'Activas', 'Pausadas', 'Errores'];
  $('.chips').innerHTML = filters
    .map((f) => button('filter:' + f, f, f === filter ? 'selected' : ''))
    .join('');
  const matches = (name, cat) => (name + ' ' + cat).toLowerCase().includes(query.toLowerCase());
  let html = '';
  if (templates) {
    presets.forEach(([name, cat, event, actions], i) => {
      if (!matches(name, cat) || (filter !== 'Todas' && filter !== cat)) return;
      html += `<div class="card"><small>${cat}</small><h2>${name}</h2><hr>${row('triggers', event)}${actions.map((b) => row('actions', b)).join('')}
        ${button('preset:' + i, icon('plus') + 'Usar plantilla', 'secondary full')}</div>`;
    });
  } else {
    const categories = new Set(state.macros.map((m) => m.category || 'Sin categoría'));
    categories.forEach((cat) => {
      let cards = '';
      state.macros.forEach((m, i) => {
        const result = state.results[m.id] || '';
        if ((m.category || 'Sin categoría') !== cat || !matches(m.name, cat)) return;
        if (
          !{
            Todas: true,
            Favoritas: m.favorite,
            Activas: m.enabled,
            Pausadas: !m.enabled,
            Errores: result.startsWith('Error'),
          }[filter]
        )
          return;
        const missing = !state.access && m.triggers.some((t) => t.app);
        cards += `<div class="card"><div class="row">${square('favorite:' + i, 'star', 'Favorita', m.favorite ? 'favorite' : '')}
          ${button('edit:' + i, `<b>${escapeText(m.name)}</b>`, 'grow full')}${toggle('toggle:' + i, m.enabled)}</div>
          <hr>${button(
            'edit:' + i,
            `<span class="grow">${Object.keys(groups)
              .map((g) => m[g].map((b) => row(g, b)).join(''))
              .join('')}</span>`,
            'full',
          )}
          ${missing ? button('access', 'Permitir lectura de notificaciones', 'bad full') : ''}
          <div class="row"><small class="grow">${escapeText(result)}</small>${button('run:' + i, icon('play') + 'Probar')}</div></div>`;
      });
      if (cards) html += heading(escapeText(cat)) + cards;
    });
  }
  $('#list').innerHTML =
    html ||
    `<div class="empty">${state.macros.length || templates ? 'Sin coincidencias' : 'Crea tu primera macro'}<br>${button('new', 'Crear macro', 'secondary')}</div>`;
}
function edit(index, preset) {
  draft =
    index >= 0
      ? clone(state.macros[index])
      : {
          id: Date.now().toString(36) + '-' + Math.random().toString(36).slice(2),
          name: '',
          category: '',
          enabled: true,
          triggers: [],
          actions: [],
          conditions: [],
        };
  if (preset) {
    const [name, category, event, actions] = clone(preset);
    Object.assign(draft, { name, category, triggers: [event], actions });
  }
  editor();
  scrollTo(0, 0);
}
function editor() {
  nav.hidden = true;
  const exists = state.macros.some((m) => m.id === draft.id);
  main.innerHTML = `<header>${square('back', 'arrow-left', 'Volver')}<h2 class="grow">${exists ? 'Editar macro' : 'Nueva macro'}</h2>
    ${exists ? square('delete', 'trash-2', 'Eliminar macro') : ''}</header>
    ${input('name', 'Nombre', draft.name, 'text', 'maxlength="100" placeholder="Mi rutina"')}
    <div class="row"><div class="grow">${input('category', 'Categoría', draft.category, 'text', 'placeholder="Sin categoría" maxlength="50"')}</div>
    <div style="width:116px">${input('cooldown', 'Pausa mín. (s)', draft.cooldown || 0, 'number', 'min="0" max="86400"')}</div></div>
    ${Object.entries(groups)
      .map(
        ([
          g,
          label,
        ]) => `<section class="${g}">${heading(`<span class="accent">${label}</span> <small style="display:inline">${draft[g].length}</small>`, square('pick:' + g, 'plus', 'Añadir ' + label))}
    <div class="panel">${
      draft[g]
        .map(
          (block, index) => `<div class="row">
      ${button(`block:${g}:${index}`, row(g, block), 'grow full')}
      ${square(`menu:${g}:${index}`, 'sliders-horizontal', 'Opciones')}</div>`,
        )
        .join('') ||
      button(
        'pick:' + g,
        icon('plus') +
          {
            triggers: 'Elegir cuándo',
            actions: 'Elegir acción',
            conditions: 'Añadir condición opcional',
          }[g],
        'full muted',
      )
    }</div></section>`,
      )
      .join('')}
    ${draft.triggers.some((t) => t.app) && !state.access ? item('access', 'bell', 'Permitir lectura de notificaciones', 'Se filtran localmente en el dispositivo', 'triggers') : ''}
    ${draft.actions.some((a) => ['notify', 'launch'].includes(a.type)) && !state.notify ? item('notify', 'bell', 'Permitir avisos de Rutinas') : ''}
    <footer>${button('back', 'Cancelar', 'secondary')}${button('save', icon('check') + 'Guardar macro', 'primary grow')}</footer>`;
}
function save() {
  draft.name = draft.name.trim();
  if (!draft.name) return toast('Dale un nombre a la macro');
  if (!draft.triggers.length || !draft.actions.length) return toast('Añade un disparador y una acción');
  if (!$('#cooldown').checkValidity()) return toast('La pausa debe estar entre 0 y 86400 segundos');
  draft.cooldown = Number($('#cooldown').value);
  draft.category = (draft.category || '').trim();
  const i = state.macros.findIndex((m) => m.id === draft.id);
  if (i < 0) state.macros.push(draft);
  else state.macros[i] = draft;
  persist();
  go('macros');
  toast('Macro guardada');
}
function persist() {
  send('macros', JSON.stringify(state.macros));
}
function pick(group) {
  modal(
    groups[group],
    Object.entries(catalog[group])
      .map(([type, [name, key]]) => item(`choose:${group}:${type}`, key, name, '', group))
      .join(''),
  );
}
function menu(group, index) {
  const block = draft[group][index];
  modal(
    catalog[group][block.type][0],
    [
      ['block', 'pencil', 'Configurar'],
      ['copy', 'copy', 'Duplicar'],
      ['up', 'arrow-up', 'Subir'],
      ['down', 'arrow-down', 'Bajar'],
      ['remove', 'trash-2', 'Eliminar'],
    ]
      .map(([op, key, label]) => item(`${op}:${group}:${index}`, key, label, '', group))
      .join(''),
  );
}
function select(key, label, options, current) {
  return `<label>${label}<select required id="${key}">${Object.entries(options)
    .map(
      ([value, name]) =>
        `<option value="${escapeText(value)}" ${value === current ? 'selected' : ''}>${escapeText(name)}</option>`,
    )
    .join('')}</select></label>`;
}
function configure(group, index, type) {
  const block = draft[group][index] || { type };
  type = block.type;
  let fields = '';
  if (['posted', 'removed', 'launch'].includes(type)) {
    const selected = type === 'launch' ? block.value : block.app;
    const apps = JSON.parse(Android.apps());
    if (selected && !apps[selected]) apps[selected] = block.appName || selected;
    const choices = {};
    for (const [pkg, name] of Object.entries(apps).sort((a, b) => a[1].localeCompare(b[1])))
      choices[pkg] = name;
    fields += select('app', 'Aplicación', { '': 'Selecciona una app', ...choices }, selected);
    if (type !== 'launch') {
      fields +=
        input('title', 'El título contiene', block.title) +
        select(
          'mode',
          'Filtro de texto',
          { contains: 'Contiene', exact: 'Coincide', exclude: 'Excluye' },
          block.mode,
        );
      fields += input('value', 'Texto (vacío para cualquiera)', block.value);
      fields +=
        check('fold', 'Ignorar mayúsculas', block.fold !== false) +
        check('skip', 'Omitir avisos persistentes', block.skip !== false);
      if (type === 'posted')
        fields += check('once', 'Ignorar actualizaciones del aviso', block.once !== false);
      if (!state.access) fields += button('access', 'Dar acceso a notificaciones', 'secondary');
    }
  }
  if (['add', 'set', 'equals'].includes(type)) {
    fields += input(
      'key',
      'Variable global',
      block.key,
      'text',
      'required maxlength="60" placeholder="contador"',
    );
    fields += input(
      'value',
      'Número entero',
      block.value || 1,
      'number',
      'required min="-2147483648" max="2147483647"',
    );
  }
  if (['say', 'toast', 'notify', 'record'].includes(type)) {
    fields += input('value', 'Texto', block.value, 'text', 'required maxlength="500"');
    fields +=
      '<small>Usa {hora} o el nombre de una variable entre llaves, por ejemplo {contador}.</small>';
  }
  if (['above', 'below', 'volume'].includes(type))
    fields += input('value', 'Porcentaje', block.value || 50, 'number', 'required min="0" max="100"');
  if (type === 'wait')
    fields += input('value', 'Segundos', block.value || 2, 'number', 'required min="1" max="3600"');
  if (type === 'time' || type === 'range')
    fields += input(
      'value',
      type === 'time' ? 'Cada día a las' : 'Desde',
      block.value || '08:00',
      'time',
      'required',
    );
  if (type === 'range') fields += input('end', 'Hasta', block.end || '20:00', 'time', 'required');
  modal(
    catalog[group][type][0],
    `<form>${fields}${button('apply', index < 0 ? 'Añadir' : 'Aplicar', 'primary')}</form>`,
  );
  sheet.querySelector('form').onsubmit = (e) => e.preventDefault();
  sheet.querySelector('[data-do="apply"]').onclick = () => {
    if (!sheet.querySelector('form').reportValidity()) return;
    const next = { type };
    for (const field of sheet.querySelectorAll('input,select')) {
      if (field.id === 'app') {
        next.appName = field.selectedOptions[0].text;
        next[type === 'launch' ? 'value' : 'app'] = field.value;
      } else next[field.id] = field.type === 'checkbox' ? field.checked : field.value.trim();
    }
    if (next.key !== undefined && (!next.key || /[{}]/.test(next.key) || next.key === 'hora'))
      return toast('Usa un nombre de variable válido');
    if (index < 0) draft[group].push(next);
    else draft[group][index] = next;
    closeSheet();
    editor();
  };
}
document.addEventListener('input', (e) => {
  const field = e.target;
  if (field.id === 'query') {
    query = field.value;
    list();
  }
  if (draft && ['name', 'category', 'cooldown'].includes(field.id)) draft[field.id] = field.value;
});
document.addEventListener('change', (e) => {
  if (e.target.id === 'limit') send('limit', e.target.value);
});
document.addEventListener('click', (e) => {
  if (e.target === $('#shade')) return closeSheet();
  const target = e.target.closest('[data-do]');
  if (!target) return;
  const [cmd, arg, param] = target.dataset.do.split(':');
  const index = Number(arg),
    pos = Number(param);
  switch (cmd) {
    case 'mail':
      openMail();
      break;
    case 'profile':
      profileEditor();
      break;
    case 'saveprofile': {
      let id = $('#playlist').value.trim();
      if (id.startsWith('https://')) {
        try {
          const url = new URL(id);
          if (!['music.youtube.com', 'www.youtube.com', 'youtube.com'].includes(url.hostname))
            throw Error();
          id = url.searchParams.get('list') || '!';
        } catch {
          return toast('Revisa el enlace de la playlist');
        }
      }
      if (!/^[a-zA-Z0-9_-]{0,150}$/.test(id)) return toast('Usa el enlace o ID de la playlist');
      const voice = $('#voice').value;
      send(
        'profile',
        JSON.stringify({
          salutation: $('#salutation').value.trim(),
          voice: voice === 'auto' ? '' : voice,
          playlist: id,
        }),
      );
      closeSheet();
      toast('Perfil guardado');
      break;
    }
    case 'morning':
      send('morning', !state.morning);
      break;
    case 'preview':
    case 'stop':
      send(cmd);
      break;

    case 'go':
      go(arg);
      break;
    case 'back':
      back();
      break;
    case 'discard':
      go(page);
      break;
    case 'close':
      closeSheet();
      break;
    case 'new':
      edit(-1);
      break;
    case 'edit':
      edit(index);
      break;
    case 'preset':
      edit(-1, presets[index]);
      break;
    case 'power':
      send('active', !state.active);
      break;
    case 'amoled':
      send('amoled', !state.amoled);
      break;
    case 'notify':
    case 'access':
    case 'export':
    case 'import':
      send(cmd);
      break;
    case 'restore':
      state.macros.push(...imported);
      imported = null;
      persist();
      go('macros');
      break;
    case 'clear':
      send('clear');
      break;
    case 'reset':
      send('reset', Object.keys(state.vars)[index]);
      break;
    case 'favorites':
      go('macros');
      filter = 'Favoritas';
      list();
      break;
    case 'filter':
      filter = arg;
      list();
      break;
    case 'favorite':
    case 'toggle': {
      const key = cmd === 'favorite' ? 'favorite' : 'enabled';
      state.macros[index][key] = !state.macros[index][key];
      persist();
      list();
      break;
    }
    case 'run':
      send('test', state.macros[index].id);
      toast('Prueba iniciada · consulta Actividad');
      break;
    case 'save':
      save();
      break;
    case 'delete':
      modal(
        '¿Eliminar esta macro?',
        button('confirm', 'Eliminar', 'danger') + ' ' + button('close', 'Cancelar', 'secondary'),
      );
      break;
    case 'confirm':
      state.macros = state.macros.filter((m) => m.id !== draft.id);
      persist();
      go('macros');
      break;
    case 'pick':
      pick(arg);
      break;
    case 'choose':
      configure(arg, -1, param);
      break;
    case 'block':
      configure(arg, pos);
      break;
    case 'menu':
      menu(arg, pos);
      break;
    case 'remove':
    case 'copy':
    case 'up':
    case 'down': {
      const blocks = draft[arg];
      if (cmd === 'remove') blocks.splice(pos, 1);
      else if (cmd === 'copy') blocks.splice(pos, 0, clone(blocks[pos]));
      else {
        const to = pos + (cmd === 'up' ? -1 : 1);
        if (to >= 0 && to < blocks.length) blocks.splice(to, 0, blocks.splice(pos, 1)[0]);
      }
      closeSheet();
      editor();
      break;
    }
  }
});

// Accept only the fields understood by this version. Imported routines require manual activation.
function restoreMacros(json) {
  const requireValid = (ok) => {
    if (!ok) throw Error('Formato de Rutinas no válido');
  };
  try {
    const macros = JSON.parse(json);
    requireValid(Array.isArray(macros) && macros.length > 0 && macros.length <= 500);
    imported = macros.map((source, index) => {
      requireValid(typeof source.name === 'string' && source.name.trim() && source.name.length <= 100);
      const macro = {
        id: 'import-' + Date.now() + '-' + index,
        name: source.name,
        enabled: false,
        category: String(source.category || 'Importadas'),
        cooldown: Number(source.cooldown || 0),
      };
      requireValid(Number.isInteger(macro.cooldown) && macro.cooldown >= 0 && macro.cooldown <= 86400);
      for (const group of Object.keys(groups)) {
        const blocks = source[group];
        requireValid(
          Array.isArray(blocks) && blocks.length <= 100 && (group === 'conditions' || blocks.length > 0),
        );
        macro[group] = blocks.map((b) => {
          requireValid(
            typeof b.type === 'string' && Object.prototype.hasOwnProperty.call(catalog[group], b.type),
          );
          const block = { type: b.type };
          for (const key of ['title', 'app', 'appName', 'mode', 'value', 'key', 'end']) {
            if (typeof b[key] === 'string') block[key] = b[key];
          }
          for (const key of ['skip', 'fold', 'once'])
            if (typeof b[key] === 'boolean') block[key] = b[key];
          if (['posted', 'removed'].includes(b.type)) requireValid(block.app);
          if (['add', 'set', 'equals'].includes(b.type))
            requireValid(block.key && Number.isInteger(Number(block.value)));
          if (['volume', 'above', 'below', 'wait'].includes(b.type)) {
            const number = Number(block.value);
            requireValid(
              Number.isInteger(number) &&
                (b.type === 'wait' ? number >= 1 && number <= 3600 : number >= 0 && number <= 100),
            );
          }
          if (['launch', 'toast', 'say', 'record', 'time', 'range'].includes(b.type))
            requireValid(block.value);
          if (b.type === 'range') requireValid(block.end);
          return block;
        });
      }
      return macro;
    });
    modal(
      '¿Importar ' + imported.length + ' macros?',
      '<p>Se añadirán desactivadas. Revisa sus acciones antes de activarlas.</p>' +
        button('restore', 'Importar', 'primary'),
    );
  } catch (error) {
    toast('El archivo no contiene macros válidas de Rutinas');
  }
}
