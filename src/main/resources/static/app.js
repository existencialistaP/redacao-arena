'use strict';

const LS = {
  token: 'ra_token',
  jogador: 'ra_jogador',
  nickname: 'ra_nickname',
};

const state = {
  token: localStorage.getItem(LS.token) || null,
  jogadorId: localStorage.getItem(LS.jogador) || null,
  nickname: localStorage.getItem(LS.nickname) || null,
  config: null,
  modalidade: 'ENEM',
  partidaId: null,
  snapshot: null,
  pendingDuel: null,
  currentView: 'login',
  duelPollTimer: null,
  duelPollBusy: false,
  countdownTimer: null,
  queueStatusTimer: null,
  queueHeartbeatTimer: null,
  queuePollBusy: false,
  inQueue: false,
  editorInitialized: false,
  editorDisabled: false,
  submitted: false,
  submitInFlight: false,
  lastSavedText: null,
  autosaveTimer: null,
  autosaveBusy: false,
  lobbyRequestSeq: 0,
};

const dom = {};
let booted = false;

function $(id) {
  return document.getElementById(id);
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function cacheDom() {
  [
    'view-login', 'view-lobby', 'view-duel',
    'who', 'who-nick', 'btn-logout',
    'login-form', 'nickname', 'login-error', 'boot-error',
    'modalidade', 'btn-refresh', 'queue-status', 'btn-queue', 'btn-leave-queue',
    'btn-create', 'join-form', 'join-code', 'lobby-msg',
    'rating-box', 'leaderboard-box',
    'duel-msg', 'duel-loading', 'duel-waiting', 'duel-writing', 'duel-correcting',
    'duel-cancelled', 'duel-error', 'duel-finished',
    'duel-waiting', 'room-code-big', 'btn-leave-waiting',
    'tema-titulo', 'tema-enunciado', 'tema-textos-wrap', 'tema-textos',
    'countdown', 'line-count', 'participants-status', 'editor',
    'btn-submit', 'btn-leave', 'save-status',
    'correcting-participants',
    'cancelled-title', 'cancelled-reason', 'btn-back-cancelled',
    'error-reason', 'btn-back-error',
    'finished-banner', 'finished-results', 'btn-back-finished',
  ].forEach((id) => {
    dom[camel(id)] = $(id);
  });
}

function camel(id) {
  return id.replace(/-([a-z])/g, (_, c) => c.toUpperCase());
}

function uuid() {
  if (globalThis.crypto && typeof globalThis.crypto.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = Math.random() * 16 | 0;
    const v = c === 'x' ? r : (r & 0x3 | 0x8);
    return v.toString(16);
  });
}

async function api(path, options = {}) {
  const method = options.method || 'GET';
  const auth = options.auth !== false;
  const headers = {};
  if (auth && state.token) headers['X-Player-Token'] = state.token;
  if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey;
  let body;
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }
  const res = await fetch(path, { method, headers, body, cache: 'no-store' });
  const text = await res.text();
  let data = null;
  if (text) {
    try { data = JSON.parse(text); } catch (e) { data = null; }
  }
  if (!res.ok) {
    const err = new Error((data && data.mensagem) || ('Erro ' + res.status));
    err.status = res.status;
    err.codigo = data && data.codigo;
    err.mensagem = (data && data.mensagem) || err.message;
    if (res.status === 401 && auth) handleUnauthorized();
    throw err;
  }
  return { status: res.status, data };
}

function clearAuth() {
  state.token = null;
  state.jogadorId = null;
  state.nickname = null;
  localStorage.removeItem(LS.token);
  localStorage.removeItem(LS.jogador);
  localStorage.removeItem(LS.nickname);
}

function handleUnauthorized() {
  if (state.currentView === 'login') return;
  stopQueueTimers();
  state.inQueue = false;
  stopAllDuelActivity();
  state.partidaId = null;
  state.pendingDuel = null;
  clearAuth();
  removeDuelParamFromUrl();
  showLogin('Sessão inválida. Informe um apelido para entrar novamente.');
}

function removeDuelParamFromUrl() {
  const url = new URL(location.href);
  if (!url.searchParams.has('duelo')) return;
  url.searchParams.delete('duelo');
  history.replaceState({}, '', url.pathname + (url.search || ''));
}

function setDuelParamInUrl(partidaId) {
  const url = new URL(location.href);
  url.searchParams.set('duelo', partidaId);
  history.replaceState({}, '', url.pathname + '?' + url.searchParams.toString());
}

function showView(name) {
  state.currentView = name;
  dom.viewLogin.hidden = name !== 'login';
  dom.viewLobby.hidden = name !== 'lobby';
  dom.viewDuel.hidden = name !== 'duel';
  dom.who.hidden = name === 'login';
  if (name !== 'login') updateWho();
}

function showLogin(message) {
  showView('login');
  if (message) {
    dom.loginError.textContent = message;
    dom.loginError.hidden = false;
  } else {
    dom.loginError.hidden = true;
    dom.loginError.textContent = '';
  }
}

function updateWho() {
  dom.whoNick.textContent = state.nickname || 'Jogador';
}

function showBootError(message) {
  dom.bootError.textContent = message;
  dom.bootError.hidden = false;
}

function showLobbyMsg(message) {
  if (!message) {
    dom.lobbyMsg.hidden = true;
    dom.lobbyMsg.textContent = '';
    return;
  }
  dom.lobbyMsg.textContent = message;
  dom.lobbyMsg.hidden = false;
}

function clearLobbyMsg() {
  showLobbyMsg('');
}

function showDuelMsg(message) {
  if (!message) {
    dom.duelMsg.hidden = true;
    dom.duelMsg.textContent = '';
    return;
  }
  dom.duelMsg.textContent = message;
  dom.duelMsg.hidden = false;
}

function clearDuelMsg() {
  showDuelMsg('');
}

function modalidadeConfig(id) {
  if (!state.config || !Array.isArray(state.config.modalidades)) return null;
  return state.config.modalidades.find((m) => m.id === id) || null;
}

function modalidadeNome(id) {
  const m = modalidadeConfig(id);
  return m ? m.nome : id;
}

function criterioNome(modalidadeId, criterioId) {
  const m = modalidadeConfig(modalidadeId);
  if (!m || !Array.isArray(m.criterios)) return criterioId;
  const c = m.criterios.find((x) => x.id === criterioId);
  return c ? c.nome : criterioId;
}

function fmtNum(value) {
  const n = Number(value);
  if (!Number.isFinite(n)) return '—';
  if (Math.abs(n - Math.round(n)) < 0.005) return String(Math.round(n));
  return n.toFixed(1);
}

function pad2(n) {
  return String(n).padStart(2, '0');
}

function contarLinhas(texto) {
  if (!texto || texto.trim() === '') return 0;
  const limpo = String(texto).replace(/\r\n/g, '\n').replace(/\r/g, '\n');
  let fim = limpo.length;
  while (fim > 0 && limpo.charAt(fim - 1) === '\n') fim--;
  if (fim === 0) return 0;
  return limpo.slice(0, fim).split('\n').length;
}

function escapeHtml(value) {
  return String(value === null || value === undefined ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function highlightEvidence(texto, evidencias) {
  const START = '\u0001';
  const END = '\u0002';
  let safe = escapeHtml(texto).replace(/[\u0001\u0002]/g, '');
  const unicas = Array.from(new Set(
    (Array.isArray(evidencias) ? evidencias : [])
      .filter((ev) => typeof ev === 'string' && ev.trim() !== '')
      .map((ev) => escapeHtml(ev).replace(/[\u0001\u0002]/g, ''))
  )).sort((a, b) => b.length - a.length);

  for (const ev of unicas) {
    if (!safe.includes(ev)) continue;
    safe = safe.split(ev).join(START + ev + END);
  }
  return safe.split(START).join('<mark>').split(END).join('</mark>');
}

function todasEvidencias(criterios) {
  if (!Array.isArray(criterios)) return [];
  const result = [];
  criterios.forEach((c) => {
    if (c && Array.isArray(c.evidencias)) {
      c.evidencias.forEach((ev) => {
        if (typeof ev === 'string' && ev.trim() !== '') result.push(ev);
      });
    }
  });
  return result;
}

function participantStatusLabel(status) {
  switch (status) {
    case 'ESCREVENDO': return 'escrevendo';
    case 'RASCUNHO_SALVO': return 'rascunho salvo';
    case 'SUBMETIDO': return 'enviou a redação';
    case 'CORRIGIDO': return 'corrigido';
    case 'FALHA_DE_CORRECAO': return 'falha na correção';
    default: return status || 'aguardando';
  }
}

function isTerminal(status) {
  return status === 'FINISHED' || status === 'CANCELLED' || status === 'ERROR';
}

/* ---------- Boot e login ---------- */

async function boot() {
  cacheDom();
  bindEvents();
  try {
    const { data } = await api('/api/config', { auth: false });
    state.config = data;
    populateModalidades();
  } catch (e) {
    showBootError('Não foi possível carregar a configuração: ' + (e.mensagem || e.message));
  }

  const params = new URLSearchParams(location.search);
  const dueloParam = params.get('duelo');
  if (!state.token) {
    state.pendingDuel = dueloParam;
    showLogin();
    booted = true;
    return;
  }

  if (dueloParam) {
    enterDuel(dueloParam);
  } else {
    showView('lobby');
    refreshLobbyData();
  }
  booted = true;
}

function populateModalidades() {
  dom.modalidade.replaceChildren();
  const modalidades = (state.config && Array.isArray(state.config.modalidades))
    ? state.config.modalidades : [];
  modalidades.forEach((m) => {
    const opt = el('option', null, m.nome || m.id);
    opt.value = m.id;
    dom.modalidade.appendChild(opt);
  });
  if (!modalidades.length) {
    const opt = el('option', null, 'ENEM');
    opt.value = 'ENEM';
    dom.modalidade.appendChild(opt);
  }
  const hasEnem = modalidades.some((m) => m.id === 'ENEM');
  state.modalidade = hasEnem ? 'ENEM' : (modalidades.length ? modalidades[0].id : 'ENEM');
  dom.modalidade.value = state.modalidade;
}

function bindEvents() {
  dom.loginForm.addEventListener('submit', onLoginSubmit);
  dom.btnLogout.addEventListener('click', onLogout);
  dom.modalidade.addEventListener('change', onModalidadeChange);
  dom.btnRefresh.addEventListener('click', () => refreshLobbyData());
  dom.btnCreate.addEventListener('click', criarSalaPrivada);
  dom.joinForm.addEventListener('submit', entrarSalaPrivada);
  dom.btnQueue.addEventListener('click', entrarNaFila);
  dom.btnLeaveQueue.addEventListener('click', sairDaFila);
  dom.editor.addEventListener('input', onEditorInput);
  dom.btnSubmit.addEventListener('click', submitEssay);
  dom.btnLeave.addEventListener('click', leaveDuel);
  dom.btnLeaveWaiting.addEventListener('click', leaveDuel);
  dom.btnBackCancelled.addEventListener('click', exitToLobby);
  dom.btnBackError.addEventListener('click', exitToLobby);
  dom.btnBackFinished.addEventListener('click', exitToLobby);
}

async function onLoginSubmit(event) {
  event.preventDefault();
  const nickname = dom.nickname.value.trim();
  if (nickname.length < 2) {
    dom.loginError.textContent = 'O apelido deve ter pelo menos 2 caracteres.';
    dom.loginError.hidden = false;
    return;
  }
  const btn = dom.loginForm.querySelector('button[type="submit"]');
  btn.disabled = true;
  dom.loginError.hidden = true;
  try {
    const { data } = await api('/api/players', {
      method: 'POST',
      auth: false,
      body: { nickname },
    });
    state.token = data.token;
    state.jogadorId = data.id;
    state.nickname = data.nickname;
    localStorage.setItem(LS.token, data.token);
    localStorage.setItem(LS.jogador, data.id);
    localStorage.setItem(LS.nickname, data.nickname);
    dom.bootError.hidden = true;
    updateWho();

    const pending = state.pendingDuel;
    state.pendingDuel = null;
    if (pending) {
      enterDuel(pending);
    } else {
      showView('lobby');
      refreshLobbyData();
    }
  } catch (e) {
    dom.loginError.textContent = e.mensagem || 'Não foi possível entrar.';
    dom.loginError.hidden = false;
  } finally {
    btn.disabled = false;
  }
}

function onLogout() {
  stopQueueTimers();
  state.inQueue = false;
  stopAllDuelActivity();
  state.partidaId = null;
  state.pendingDuel = null;
  clearAuth();
  removeDuelParamFromUrl();
  showLogin();
}

function onModalidadeChange() {
  if (state.inQueue) {
    dom.modalidade.value = state.modalidade;
    return;
  }
  state.modalidade = dom.modalidade.value || 'ENEM';
  clearLobbyMsg();
  refreshLobbyData();
}

/* ---------- Lobby ---------- */

function renderRating(view, modalidadeId) {
  dom.ratingBox.replaceChildren();
  if (!view) {
    dom.ratingBox.appendChild(el('p', 'muted', 'Sem dados de rating.'));
    return;
  }
  const main = el('div', 'rating-main');
  main.appendChild(el('span', 'rating-value', fmtNum(view.global)));
  main.appendChild(el('span', 'status-text', view.partidasGlobal + ' partida(s)'));
  if (view.provisorio) main.appendChild(el('span', 'badge badge-warn', 'provisório'));
  dom.ratingBox.appendChild(main);

  const porCriterio = Array.isArray(view.porCriterio) ? view.porCriterio : [];
  if (porCriterio.length) {
    const ul = el('ul', 'criteria-ratings');
    porCriterio.forEach((c) => {
      const li = el('li');
      li.appendChild(el('span', null, criterioNome(modalidadeId, c.criterioId)));
      const info = fmtNum(c.rating) + ' (' + c.partidas + ' part.' + (c.provisorio ? ', provisório' : '') + ')';
      li.appendChild(el('span', 'muted', info));
      ul.appendChild(li);
    });
    dom.ratingBox.appendChild(ul);
  }
}

function renderLeaderboard(list) {
  dom.leaderboardBox.replaceChildren();
  if (!Array.isArray(list) || list.length === 0) {
    dom.leaderboardBox.appendChild(el('p', 'muted', 'Nenhuma partida ranqueada ainda.'));
    return;
  }
  const ul = el('ul', 'leaderboard');
  list.slice(0, 10).forEach((entry, index) => {
    const li = el('li', entry.jogadorId === state.jogadorId ? 'me' : '');
    li.appendChild(el('span', null, '#' + (index + 1) + ' ' + (entry.nickname || 'Jogador')));
    const extra = fmtNum(entry.rating) + ' · ' + entry.partidas + ' part.' + (entry.provisorio ? ' (provisório)' : '');
    li.appendChild(el('span', 'muted', extra));
    ul.appendChild(li);
    if (entry.jogadorId === state.jogadorId && entry.nickname && state.nickname !== entry.nickname) {
      state.nickname = entry.nickname;
      localStorage.setItem(LS.nickname, entry.nickname);
      updateWho();
    }
  });
  dom.leaderboardBox.appendChild(ul);
}

async function refreshLobbyData() {
  if (!state.token) return;
  const seq = ++state.lobbyRequestSeq;
  const mod = state.modalidade;
  clearLobbyMsg();
  try {
    const [ratingRes, leaderboardRes] = await Promise.all([
      api('/api/players/me/rating?modalidade=' + encodeURIComponent(mod)),
      api('/api/leaderboard?modalidade=' + encodeURIComponent(mod)),
    ]);
    if (seq !== state.lobbyRequestSeq || state.currentView !== 'lobby') return;
    renderRating(ratingRes.data, mod);
    renderLeaderboard(leaderboardRes.data);
  } catch (e) {
    if (seq !== state.lobbyRequestSeq || e.status === 401) return;
    showLobbyMsg(e.mensagem || 'Falha ao carregar rating e leaderboard.');
  }
}

async function criarSalaPrivada() {
  dom.btnCreate.disabled = true;
  clearLobbyMsg();
  try {
    const { data } = await api('/api/duels/private', {
      method: 'POST',
      body: { modalidade: state.modalidade },
    });
    enterDuel(data.id);
  } catch (e) {
    if (e.status !== 401) showLobbyMsg(e.mensagem || 'Não foi possível criar a sala.');
  } finally {
    dom.btnCreate.disabled = false;
  }
}

async function entrarSalaPrivada(event) {
  event.preventDefault();
  const codigo = dom.joinCode.value.trim().toUpperCase();
  if (!codigo) {
    showLobbyMsg('Informe o código da sala.');
    return;
  }
  const btn = dom.joinForm.querySelector('button[type="submit"]');
  btn.disabled = true;
  clearLobbyMsg();
  try {
    const { data } = await api('/api/duels/private/' + encodeURIComponent(codigo) + '/join', {
      method: 'POST',
    });
    dom.joinCode.value = '';
    enterDuel(data.id, data);
  } catch (e) {
    if (e.status !== 401) showLobbyMsg(e.mensagem || 'Não foi possível entrar na sala.');
  } finally {
    btn.disabled = false;
  }
}

function updateQueueUi() {
  dom.btnQueue.hidden = state.inQueue;
  dom.btnLeaveQueue.hidden = !state.inQueue;
  dom.modalidade.disabled = state.inQueue;
  if (!state.inQueue) {
    dom.queueStatus.textContent = '';
  } else {
    dom.queueStatus.textContent = 'Na fila para ' + modalidadeNome(state.modalidade) + '...';
  }
}

function stopQueueTimers() {
  if (state.queueStatusTimer) {
    clearInterval(state.queueStatusTimer);
    state.queueStatusTimer = null;
  }
  if (state.queueHeartbeatTimer) {
    clearInterval(state.queueHeartbeatTimer);
    state.queueHeartbeatTimer = null;
  }
  state.queuePollBusy = false;
}

function startQueuePolling() {
  stopQueueTimers();
  state.inQueue = true;
  updateQueueUi();
  state.queueStatusTimer = setInterval(pollQueueStatus, 2000);
  state.queueHeartbeatTimer = setInterval(sendQueueHeartbeat, 20000);
  pollQueueStatus();
}

async function entrarNaFila() {
  if (state.inQueue) return;
  dom.btnQueue.disabled = true;
  clearLobbyMsg();
  try {
    const { data } = await api('/api/matchmaking/queue', {
      method: 'POST',
      body: { modalidade: state.modalidade },
    });
    if (data && data.partidaId) {
      enterDuel(data.partidaId);
      return;
    }
    startQueuePolling();
  } catch (e) {
    if (e.status !== 401) showLobbyMsg(e.mensagem || 'Não foi possível entrar na fila.');
  } finally {
    dom.btnQueue.disabled = false;
  }
}

async function pollQueueStatus() {
  if (!state.inQueue || state.queuePollBusy) return;
  state.queuePollBusy = true;
  try {
    const { data } = await api('/api/matchmaking/status');
    if (!state.inQueue || state.currentView !== 'lobby') return;
    if (data && data.partidaId) {
      stopQueueTimers();
      state.inQueue = false;
      updateQueueUi();
      clearLobbyMsg();
      enterDuel(data.partidaId);
      return;
    }
    if (!data || !data.naFila) {
      stopQueueTimers();
      state.inQueue = false;
      updateQueueUi();
      dom.queueStatus.textContent = 'Você não está mais na fila.';
    }
  } catch (e) {
    if (e.status === 401) return;
  } finally {
    state.queuePollBusy = false;
  }
}

async function sendQueueHeartbeat() {
  if (!state.inQueue) return;
  try {
    await api('/api/matchmaking/queue/heartbeat', {
      method: 'POST',
      body: { modalidade: state.modalidade },
    });
  } catch (e) {
    if (e.status === 401) return;
  }
}

async function sairDaFila() {
  dom.btnLeaveQueue.disabled = true;
  clearLobbyMsg();
  try {
    await api('/api/matchmaking/queue?modalidade=' + encodeURIComponent(state.modalidade), {
      method: 'DELETE',
    });
    stopQueueTimers();
    state.inQueue = false;
    updateQueueUi();
    dom.queueStatus.textContent = 'Você saiu da fila.';
  } catch (e) {
    if (e.status !== 401) showLobbyMsg(e.mensagem || 'Não foi possível sair da fila.');
  } finally {
    dom.btnLeaveQueue.disabled = false;
  }
}

/* ---------- Duelo ---------- */

const PANEL_IDS = [
  'duel-loading',
  'duel-waiting',
  'duel-writing',
  'duel-correcting',
  'duel-cancelled',
  'duel-error',
  'duel-finished',
];

function hideAllDuelPanels() {
  PANEL_IDS.forEach((id) => { dom[camel(id)].hidden = true; });
}

function stopAllDuelActivity() {
  stopDuelPolling();
  stopCountdownTimer();
  clearAutosaveTimer();
  state.editorDisabled = false;
  state.submitted = false;
  state.submitInFlight = false;
  state.editorInitialized = false;
  state.autosaveBusy = false;
  state.duelPollBusy = false;
}

function enterDuel(partidaId, initialSnapshot) {
  if (!partidaId) return;
  stopQueueTimers();
  state.inQueue = false;
  updateQueueUi();
  stopAllDuelActivity();
  state.partidaId = partidaId;
  state.snapshot = null;
  resetDuelUiForNewPartida();
  setDuelParamInUrl(partidaId);
  showView('duel');
  hideAllDuelPanels();
  dom.duelLoading.hidden = false;
  startCountdownTimer();
  startDuelPolling(initialSnapshot);
}

function resetDuelUiForNewPartida() {
  dom.editor.value = '';
  dom.editor.disabled = false;
  dom.btnSubmit.disabled = false;
  dom.btnSubmit.textContent = 'Enviar redação';
  dom.btnLeave.disabled = false;
  dom.btnLeaveWaiting.disabled = false;
  dom.saveStatus.textContent = '';
  dom.temaTitulo.textContent = '';
  dom.temaEnunciado.textContent = '';
  dom.temaTextos.textContent = '';
  dom.temaTextosWrap.hidden = true;
  dom.roomCodeBig.textContent = '';
  dom.countdown.textContent = '';
  dom.countdown.classList.remove('low');
  dom.lineCount.textContent = '';
  dom.participantsStatus.replaceChildren();
  dom.correctingParticipants.replaceChildren();
  dom.finishedBanner.textContent = '';
  dom.finishedBanner.className = 'banner';
  dom.finishedResults.replaceChildren();
  dom.cancelledTitle.textContent = 'Partida cancelada';
  dom.cancelledReason.textContent = '';
  dom.errorReason.textContent = 'A correção desta partida não pôde ser concluída.';
  clearDuelMsg();
}

function startDuelPolling(initialSnapshot) {
  stopDuelPolling();
  state.duelPollTimer = setInterval(fetchSnapshot, 2000);
  if (initialSnapshot) {
    applySnapshot(initialSnapshot);
  } else {
    fetchSnapshot();
  }
  if (state.snapshot && isTerminal(state.snapshot.status)) {
    stopDuelPolling();
  }
}

function stopDuelPolling() {
  if (state.duelPollTimer) {
    clearInterval(state.duelPollTimer);
    state.duelPollTimer = null;
  }
  state.duelPollBusy = false;
}

async function fetchSnapshot() {
  const pid = state.partidaId;
  if (!pid || state.duelPollBusy) return;
  state.duelPollBusy = true;
  try {
    const { data } = await api('/api/duels/' + encodeURIComponent(pid));
    if (state.partidaId !== pid) return;
    applySnapshot(data);
  } catch (e) {
    if (state.partidaId !== pid || e.status === 401) return;
    if (e.codigo === 'DUEL_NAO_ENCONTRADO' || e.codigo === 'NAO_PARTICIPANTE'
        || e.status === 404 || e.status === 403) {
      stopDuelPolling();
      stopCountdownTimer();
      clearAutosaveTimer();
      hideAllDuelPanels();
      dom.cancelledTitle.textContent = 'Partida indisponível';
      dom.cancelledReason.textContent = e.mensagem || 'Não foi possível acessar esta partida.';
      dom.duelCancelled.hidden = false;
    } else {
      showDuelMsg(e.mensagem || 'Falha ao atualizar a partida.');
    }
  } finally {
    state.duelPollBusy = false;
  }
}

function applySnapshot(snap) {
  if (!snap || !snap.id) return;
  if (state.partidaId !== snap.id) return;
  state.snapshot = snap;
  hideAllDuelPanels();
  const status = snap.status;

  if (status === 'WAITING_OPPONENT') {
    dom.duelWaiting.hidden = false;
    dom.roomCodeBig.textContent = snap.codigoSala || '—';
    return;
  }
  if (status === 'WRITING') {
    dom.duelWriting.hidden = false;
    renderWriting(snap);
    return;
  }
  if (status === 'CORRECTING') {
    dom.duelCorrecting.hidden = false;
    renderParticipantChips(dom.correctingParticipants, snap);
    disableEditorForGood();
    return;
  }
  if (status === 'FINISHED') {
    dom.duelFinished.hidden = false;
    renderFinished(snap);
    stopDuelPolling();
    stopCountdownTimer();
    clearAutosaveTimer();
    return;
  }
  if (status === 'CANCELLED') {
    dom.cancelledTitle.textContent = 'Partida cancelada';
    dom.cancelledReason.textContent = 'A partida foi cancelada.';
    dom.duelCancelled.hidden = false;
    stopDuelPolling();
    stopCountdownTimer();
    clearAutosaveTimer();
    return;
  }
  if (status === 'ERROR') {
    dom.errorReason.textContent = 'A correção desta partida não pôde ser concluída. A redação ficou indisponível para avaliação.';
    dom.duelError.hidden = false;
    stopDuelPolling();
    stopCountdownTimer();
    clearAutosaveTimer();
    return;
  }
  showDuelMsg('Estado da partida não reconhecido: ' + status);
}

function renderParticipantChips(container, snap) {
  container.replaceChildren();
  const participantes = Array.isArray(snap.participantes) ? snap.participantes : [];
  participantes.forEach((p) => {
    const chip = el('span', 'participant-chip' + (p.souEu ? ' me' : ''));
    chip.textContent = (p.nickname || 'Jogador') + (p.souEu ? ' (você)' : '')
      + ' — ' + participantStatusLabel(p.status);
    container.appendChild(chip);
  });
}

function renderWriting(snap) {
  const tema = snap.tema;
  dom.temaTitulo.textContent = tema && tema.titulo ? tema.titulo : 'Tema';
  dom.temaEnunciado.textContent = tema && tema.enunciado ? tema.enunciado : '';
  if (tema && tema.textosApoio) {
    dom.temaTextos.textContent = tema.textosApoio;
    dom.temaTextosWrap.hidden = false;
  } else {
    dom.temaTextos.textContent = '';
    dom.temaTextosWrap.hidden = true;
  }

  renderParticipantChips(dom.participantsStatus, snap);
  const participantes = Array.isArray(snap.participantes) ? snap.participantes : [];
  const me = participantes.find((p) => p.souEu) || null;

  if (!state.editorInitialized) {
    state.editorInitialized = true;
    const initial = me && typeof me.meuRascunho === 'string' ? me.meuRascunho : '';
    dom.editor.value = initial;
    state.lastSavedText = initial;
    updateLineCount();
  }

  const serverSubmitted = me && me.status === 'SUBMETIDO';
  if (serverSubmitted || state.submitted || state.editorDisabled) {
    state.submitted = true;
    disableEditorForGood();
    dom.saveStatus.textContent = 'Redação enviada. Aguardando o oponente...';
  } else if (!state.submitInFlight) {
    dom.btnSubmit.disabled = false;
    dom.btnSubmit.textContent = 'Enviar redação';
  }
  updateCountdown();
}

function disableEditorForGood() {
  state.editorDisabled = true;
  dom.editor.disabled = true;
  dom.btnSubmit.disabled = true;
  dom.btnSubmit.textContent = state.submitted ? 'Redação enviada' : 'Aguardando envio';
  dom.btnLeave.disabled = true;
  clearAutosaveTimer();
}

function updateLineCount() {
  const linhas = contarLinhas(dom.editor.value);
  dom.lineCount.textContent = linhas + (linhas === 1 ? ' linha' : ' linhas');
}

function onEditorInput() {
  if (state.editorDisabled || state.submitted) return;
  updateLineCount();
  dom.saveStatus.textContent = 'Digitando...';
  clearAutosaveTimer();
  state.autosaveTimer = setTimeout(autosaveDraft, 1000);
}

function clearAutosaveTimer() {
  if (state.autosaveTimer) {
    clearTimeout(state.autosaveTimer);
    state.autosaveTimer = null;
  }
}

async function autosaveDraft() {
  state.autosaveTimer = null;
  if (state.editorDisabled || state.submitted || state.submitInFlight) return;
  if (!state.snapshot || state.snapshot.status !== 'WRITING') return;
  const pid = state.partidaId;
  if (!pid) return;
  const texto = dom.editor.value;
  if (texto === state.lastSavedText) {
    dom.saveStatus.textContent = 'Rascunho salvo';
    return;
  }
  if (state.autosaveBusy) {
    clearAutosaveTimer();
    state.autosaveTimer = setTimeout(autosaveDraft, 400);
    return;
  }
  state.autosaveBusy = true;
  try {
    await api('/api/duels/' + encodeURIComponent(pid) + '/draft', {
      method: 'PATCH',
      body: { texto },
    });
    if (state.partidaId !== pid) return;
    state.lastSavedText = texto;
    if (dom.editor.value === texto) {
      dom.saveStatus.textContent = 'Rascunho salvo';
      clearDuelMsg();
    } else if (!state.editorDisabled && !state.submitted) {
      clearAutosaveTimer();
      state.autosaveTimer = setTimeout(autosaveDraft, 1000);
    }
  } catch (e) {
    if (state.partidaId !== pid || e.status === 401) return;
    if (e.codigo === 'JA_SUBMETIDO') {
      state.submitted = true;
      disableEditorForGood();
      dom.saveStatus.textContent = 'Redação já enviada.';
      return;
    }
    if (e.codigo === 'ESTADO_INVALIDO' || e.codigo === 'PRAZO_ENCERRADO') {
      dom.saveStatus.textContent = 'Não foi possível salvar: ' + (e.mensagem || e.message);
      return;
    }
    dom.saveStatus.textContent = 'Falha ao salvar rascunho.';
    showDuelMsg(e.mensagem || 'Falha ao salvar rascunho.');
  } finally {
    state.autosaveBusy = false;
  }
}

function idempotencyKey(partidaId) {
  const key = 'ra_idem_' + partidaId + '_' + (state.jogadorId || 'anon');
  let value = localStorage.getItem(key);
  if (!value) {
    value = uuid();
    localStorage.setItem(key, value);
  }
  return value;
}

async function submitEssay() {
  if (state.submitted || state.editorDisabled || state.submitInFlight) return;
  const pid = state.partidaId;
  if (!pid) return;
  const texto = dom.editor.value;
  if (!texto.trim()) {
    if (!window.confirm('Sua redação está vazia. Deseja enviar mesmo assim?')) return;
  } else if (!window.confirm('Enviar sua redação? Após o envio não será possível editá-la.')) {
    return;
  }

  clearAutosaveTimer();
  const key = idempotencyKey(pid);
  state.submitInFlight = true;
  dom.btnSubmit.disabled = true;
  dom.btnSubmit.textContent = 'Enviando...';
  clearDuelMsg();
  try {
    await api('/api/duels/' + encodeURIComponent(pid) + '/submit', {
      method: 'POST',
      idempotencyKey: key,
      body: { texto },
    });
    if (state.partidaId !== pid) return;
    state.submitted = true;
    state.lastSavedText = texto;
    disableEditorForGood();
    dom.btnSubmit.disabled = true;
    dom.btnSubmit.textContent = 'Redação enviada';
    dom.saveStatus.textContent = 'Redação enviada.';
    fetchSnapshot();
  } catch (e) {
    if (state.partidaId !== pid || e.status === 401) return;
    if (e.codigo === 'JA_SUBMETIDO') {
      state.submitted = true;
      disableEditorForGood();
      dom.btnSubmit.disabled = true;
      dom.btnSubmit.textContent = 'Redação enviada';
      dom.saveStatus.textContent = 'Redação já enviada.';
      fetchSnapshot();
      return;
    }
    showDuelMsg(e.mensagem || 'Falha ao enviar a redação. Tente novamente.');
    dom.btnSubmit.disabled = false;
    dom.btnSubmit.textContent = 'Enviar redação';
  } finally {
    state.submitInFlight = false;
  }
}

async function leaveDuel() {
  const pid = state.partidaId;
  if (!pid) return;
  if (!window.confirm('Desistir da partida?')) return;
  dom.btnLeave.disabled = true;
  dom.btnLeaveWaiting.disabled = true;
  try {
    await api('/api/duels/' + encodeURIComponent(pid) + '/leave', { method: 'DELETE' });
    exitToLobby();
  } catch (e) {
    if (e.status === 401) return;
    dom.btnLeave.disabled = false;
    dom.btnLeaveWaiting.disabled = false;
    showDuelMsg(e.mensagem || 'Não foi possível desistir da partida.');
  }
}

function exitToLobby() {
  stopAllDuelActivity();
  state.partidaId = null;
  state.snapshot = null;
  state.lastSavedText = null;
  removeDuelParamFromUrl();
  resetDuelUiForNewPartida();
  hideAllDuelPanels();
  showView('lobby');
  refreshLobbyData();
}

/* ---------- Countdown ---------- */

function startCountdownTimer() {
  stopCountdownTimer();
  updateCountdown();
  state.countdownTimer = setInterval(updateCountdown, 1000);
}

function stopCountdownTimer() {
  if (state.countdownTimer) {
    clearInterval(state.countdownTimer);
    state.countdownTimer = null;
  }
}

function updateCountdown() {
  const snap = state.snapshot;
  if (!snap || snap.status !== 'WRITING' || !snap.deadlineEscrita) {
    dom.countdown.textContent = '';
    dom.countdown.classList.remove('low');
    return;
  }
  const end = Date.parse(snap.deadlineEscrita);
  if (Number.isNaN(end)) {
    dom.countdown.textContent = '';
    return;
  }
  const ms = end - Date.now();
  if (ms <= 0) {
    dom.countdown.textContent = 'Tempo encerrado';
    dom.countdown.classList.add('low');
    return;
  }
  dom.countdown.classList.toggle('low', ms <= 60000);
  const total = Math.floor(ms / 1000);
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const tempo = h > 0 ? pad2(h) + ':' + pad2(m) + ':' + pad2(s) : pad2(m) + ':' + pad2(s);
  dom.countdown.textContent = 'Tempo restante: ' + tempo;
}

/* ---------- Resultados finais ---------- */

function renderFinished(snap) {
  const vencedorId = snap.vencedorId;
  const participantes = Array.isArray(snap.participantes) ? snap.participantes : [];
  let bannerText = 'Empate';
  let bannerClass = 'banner';
  if (vencedorId) {
    const vencedor = participantes.find((p) => p.jogadorId === vencedorId);
    const nome = vencedor ? vencedor.nickname : 'Jogador';
    if (vencedorId === state.jogadorId) {
      bannerText = 'Você venceu!';
      bannerClass = 'banner win';
    } else {
      bannerText = nome + ' venceu';
      bannerClass = 'banner lose';
    }
  }
  dom.finishedBanner.className = bannerClass;
  dom.finishedBanner.textContent = bannerText;

  dom.finishedResults.replaceChildren();
  const resultados = Array.isArray(snap.resultados) ? snap.resultados : [];
  resultados.forEach((r) => {
    dom.finishedResults.appendChild(buildResultCard(r, snap));
  });
  const comResultado = new Set(resultados.map((r) => r.jogadorId));
  participantes.forEach((p) => {
    if (comResultado.has(p.jogadorId)) return;
    const card = el('article', 'result-card');
    card.appendChild(el('div', 'result-title',
      (p.nickname || 'Jogador') + (p.souEu ? ' (você)' : '')));
    card.appendChild(el('p', 'muted', 'Resultado da correção indisponível para este jogador.'));
    dom.finishedResults.appendChild(card);
  });
  if (!resultados.length && !participantes.length) {
    dom.finishedResults.appendChild(el('p', 'muted', 'Resultados da correção indisponíveis.'));
  }
}

function buildResultCard(r, snap) {
  const card = el('article', 'result-card');
  const participantes = Array.isArray(snap.participantes) ? snap.participantes : [];
  const participante = participantes.find((p) => p.jogadorId === r.jogadorId) || null;
  const nickname = participante && participante.nickname ? participante.nickname : 'Jogador';
  const isMe = participante ? bool(participante.souEu) : r.jogadorId === state.jogadorId;

  const head = el('div', 'result-head');
  head.appendChild(el('div', 'result-title', nickname + (isMe ? ' (você)' : '')));
  head.appendChild(el('div', 'result-score',
    fmtNum(r.total) + ' / ' + fmtNum(r.totalMaximo) + ' pontos · ' + fmtNum(r.percentual * 100) + '%'));
  card.appendChild(head);

  const meta = [];
  if (typeof r.linhas === 'number') meta.push(r.linhas + ' linha(s)');
  if (r.provedor) meta.push('provedor: ' + r.provedor);
  if (r.modelo) meta.push('modelo: ' + r.modelo);
  if (meta.length) card.appendChild(el('p', 'result-note', meta.join(' · ')));

  if (r.anulada) {
    const motivos = Array.isArray(r.motivosAnulacao) && r.motivosAnulacao.length
      ? ': ' + r.motivosAnulacao.join('; ')
      : '.';
    card.appendChild(el('p', 'error', 'Redação anulada' + motivos));
  }

  if (r.texto) {
    const evidencias = todasEvidencias(r.criterios);
    const textoBox = el('div', 'texto-box');
    textoBox.innerHTML = highlightEvidence(r.texto, evidencias);
    card.appendChild(el('h3', 'result-section-title', 'Redação'));
    card.appendChild(textoBox);
  } else {
    card.appendChild(el('p', 'muted', 'Sem texto disponível.'));
  }

  if (r.diagnostico) {
    card.appendChild(el('h3', 'result-section-title', 'Diagnóstico'));
    card.appendChild(el('p', 'result-note', r.diagnostico));
  }

  appendList(card, 'Pontos fortes', r.pontosFortes);
  appendList(card, 'Pontos fracos', r.pontosFracos);
  appendList(card, 'Plano de melhoria', r.planoMelhoria);

  card.appendChild(el('h3', 'result-section-title', 'Critérios'));
  card.appendChild(buildCriteriaTable(r.criterios || [], snap.modalidade));
  return card;
}

function bool(value) {
  return value === true || value === 'true';
}

function appendList(parent, title, items) {
  if (!Array.isArray(items) || !items.length) return;
  parent.appendChild(el('h3', 'result-section-title', title));
  const ul = el('ul', 'diag-list');
  items.forEach((item) => ul.appendChild(el('li', null, item)));
  parent.appendChild(ul);
}

function buildCriteriaTable(criterios, modalidadeId) {
  const wrap = el('div', 'table-wrap');
  const table = el('table', 'criteria-table');
  const thead = el('thead');
  const headRow = el('tr');
  ['Critério', 'Nota', 'Pontos', 'Justificativa e como melhorar', 'Evidências'].forEach((label) => {
    headRow.appendChild(el('th', null, label));
  });
  thead.appendChild(headRow);
  table.appendChild(thead);

  const tbody = el('tbody');
  criterios.forEach((c) => {
    const tr = el('tr');

    tr.appendChild(el('td', null, criterioNome(modalidadeId, c.criterioId)));
    tr.appendChild(el('td', null, fmtNum(c.valor)));

    const pontosTd = el('td');
    pontosTd.appendChild(el('div', null, fmtNum(c.pontos) + ' / ' + fmtNum(c.maximo)));
    const bar = el('div', 'bar');
    const maximo = Number(c.maximo);
    const pontos = Number(c.pontos);
    const pct = maximo > 0 && Number.isFinite(pontos)
      ? Math.max(0, Math.min(100, (pontos / maximo) * 100))
      : 0;
    const fill = el('span');
    fill.style.width = pct.toFixed(1) + '%';
    bar.appendChild(fill);
    pontosTd.appendChild(bar);
    tr.appendChild(pontosTd);

    const justTd = el('td');
    justTd.appendChild(el('p', null, c.justificativa || '—'));
    if (c.comoMelhorar) {
      justTd.appendChild(el('p', 'result-note', 'Como melhorar: ' + c.comoMelhorar));
    }
    tr.appendChild(justTd);

    const evidTd = el('td');
    const evidencias = Array.isArray(c.evidencias)
      ? c.evidencias.filter((ev) => typeof ev === 'string' && ev.trim() !== '')
      : [];
    if (evidencias.length) {
      const ul = el('ul', 'evidence-list');
      evidencias.forEach((ev) => ul.appendChild(el('li', null, ev)));
      evidTd.appendChild(ul);
    } else {
      evidTd.appendChild(el('span', 'muted', '—'));
    }
    tr.appendChild(evidTd);

    tbody.appendChild(tr);
  });
  table.appendChild(tbody);
  wrap.appendChild(table);
  return wrap;
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', boot);
} else {
  boot();
}
