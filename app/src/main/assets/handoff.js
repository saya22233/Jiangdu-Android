/* Adapted from _direct_engine.js, @softbad123 (MIT) and @Clarrycy (Apache 2.0).
 * Modified for Android WebKit. Only accepts one response for the Steam main
 * document. No account database, probing of private game state or telemetry.
 * Source links and license texts in assets/NOTICE.txt. */
(() => {
  'use strict';
  const page = window;
  if (page !== page.top || location.origin !== 'https://web.sanguosha.com' ||
      location.pathname !== '/10/pc/index.php' || location.hash ||
      !/^\?channel_id=(120061|320061)$/.test(location.search)) return;
  const channel = location.search.split('=')[1];
  const bridge = page.Jiangdu;
  if (!bridge) return;
  const report = value => { try { bridge.postMessage(value); } catch (_) {} };
  // Only observe open/close events in this game's main document. Do not read
  // URLs, frames, close reasons or credentials, or send any game traffic.
  // A socket interruption by itself is never permission to close a match.
  const monitorConnections = () => {
    const Native = page.WebSocket;
    if (typeof Native !== 'function' || typeof Proxy !== 'function') return;
    let openCount = 0, lost = false, alive = true;
    const Wrapped = new Proxy(Native, {
      construct(target, args, ctor) {
        const socket = Reflect.construct(target, args, ctor);
        let opened;
        socket.addEventListener('open', () => {
          if (!alive) return;
          opened = Date.now();
          openCount++;
          if (lost) { lost = false; report('socket-up'); }
        }, {once:true});
        socket.addEventListener('close', event => {
          if (!alive || opened === undefined) return;
          openCount--;
          if (!openCount && !lost && Date.now() - opened >= 3000 &&
              (!event.wasClean || event.code === 1006 || page.navigator?.onLine === false)) {
            lost = true;
            report('socket-down');
          }
        }, {once:true});
        return socket;
      }
    });
    page.WebSocket = Wrapped;
    page.addEventListener('pagehide', () => {
      alive = false;
      if (page.WebSocket === Wrapped) page.WebSocket = Native;
    }, {once:true});
  };
  try { monitorConnections(); } catch (_) { /* OS connectivity remains available. */ }
  // Reserve the channel before the site's first inline script. Secrets are
  // received asynchronously and never inserted in a navigation URL.
  const request = {};
  let grant, candidate, entry, wrapper, readyAt, fontGate, used = false, done = false;
  let phase, ticking = false, calling = false, platformReturned = false, sentAt = 0;
  let entryStarted = false, entryReturned = false, delivered = false;
  const deadline = Date.now() + 240000;
  const previous = Object.getOwnPropertyDescriptor(page, 'Sgs');
  let exported = page.Sgs;
  const getExport = () => exported;
  const setExport = value => { exported = value; bind(value); };
  const timer = setInterval(tick, 120);

  function progress(next) {
    if (done || phase === next) return;
    phase = next;
    report(next);
  }
  function releaseEntry() {
    if (candidate && candidate.EnterLoginScene === wrapper) candidate.EnterLoginScene = entry;
    candidate = entry = wrapper = null;
  }
  function stop(status) {
    if (done) return;
    done = true;
    delivered = status === 'delivered';
    clearInterval(timer);
    bridge.onmessage = null;
    releaseEntry();
    if (Object.getOwnPropertyDescriptor(page, 'Sgs')?.get === getExport) {
      if (exported !== undefined) Object.defineProperty(page, 'Sgs',
        {value: exported, writable: true, configurable: true, enumerable: true});
      else if (previous) Object.defineProperty(page, 'Sgs', previous);
      else delete page.Sgs;
    }
    if (status) report(status);
  }
  function entryRequiresFont(game) {
    try {
      const source = Function.prototype.toString.call(game?.EnterLoginScene || '');
      if (source && !source.includes('[native code]')) return source.includes('fontLoaded');
    } catch (_) {}
    return true;
  }
  function loginReadiness(game, fontGate = true) {
    const state = {parseConfiged: false, preloaded: false, fontLoaded: false,
      checkLoaded: null, fontGate: !!fontGate, loadingView: false, ready: false, reason: ''};
    if (!game) { state.reason = 'GAME_EXPORT_PENDING'; return state; }
    try { state.parseConfiged = !!game.parseConfiged; } catch (_) {}
    try { state.preloaded = !!game.preloaded; } catch (_) {}
    try { state.loadingView = !!game.loadingView; } catch (_) {}
    let font;
    try { font = page.Laya?.Browser?.window?.fontLoaded; } catch (_) {}
    state.fontLoaded = font === true;
    if (!state.parseConfiged) state.reason = 'CONFIG_PENDING';
    else if (!state.preloaded) state.reason = 'PRELOAD_PENDING';
    else if (typeof game.CheckLoaded === 'function') {
      try { state.checkLoaded = !!game.CheckLoaded(); }
      catch (_) { state.checkLoaded = false; }
      if (!state.checkLoaded) state.reason = 'CHECKLOADED_PENDING';
    }
    if (!state.reason && state.fontGate && !state.fontLoaded) state.reason = 'FONT_PENDING';
    state.ready = !state.reason;
    return state;
  }
  // A late injection can happen after the game has already removed its loading
  // view. Official EnterLoginScene touches loadingView.ResetProgress() whenever
  // preloaded is true, so provide a no-op view for that one call instead of
  // letting a TypeError abort the handoff.
  function callPlatformLoginBack(game, payload) {
    let stub = null;
    try {
      if (game?.preloaded && !game.loadingView) {
        stub = {ResetProgress() {}, ShowParseConfig() {}, ShowProgress() {}, ShowError() {},
          parent: {removeChild() {}}, destroy() {}};
        game.loadingView = stub;
      }
      return game.platformLoginBack(payload);
    } finally {
      if (stub && game.loadingView === stub) game.loadingView = null;
    }
  }
  function gameReadiness(game, fontGate, boundAt) {
    const state = loginReadiness(game, fontGate);
    if (!state.ready && game && Date.now() - boundAt >= 1500) {
      const configKnown = typeof game.parseConfiged === 'boolean';
      const preloadKnown = typeof game.preloaded === 'boolean';
      // A future build may replace these flags with a different ready signal.
      // Once the real game export has settled and neither old flag exists, let
      // the official callback decide instead of waiting forever on a dead flag.
      if (!configKnown && !preloadKnown && state.checkLoaded === null) {
        state.unknownContract = true;
        state.ready = true;
        state.reason = '';
      }
    }
    return state;
  }

  // After submission, never replay the grant or call an entry on a stale game.
  function current() {
    if (done) return false;
    if (Date.now() > deadline) { stop('timeout'); return false; }
    if (candidate && page.Sgs === candidate && candidate.EnterLoginScene === wrapper) return true;
    if (used) stop('replaced');
    return false;
  }
  function settle() {
    if (current() && platformReturned && entryReturned) stop('delivered');
  }
  function afterReturn(result, success) {
    if (result && typeof result.then === 'function') {
      Promise.resolve(result).then(success).catch(() => stop('failed'));
    } else success();
  }
  function bind(game) {
    if (done) return;
    if (candidate && candidate === game && game.EnterLoginScene === wrapper) return;
    if (used) return stop('replaced');
    releaseEntry();
    if (!game || typeof game.EnterLoginScene !== 'function' ||
        typeof game.platformLoginBack !== 'function') return;
    candidate = game;
    readyAt = Date.now();
    fontGate = entryRequiresFont(game);
    const original = entry = game.EnterLoginScene;
    wrapper = function guardedEntry(...args) {
      if (done) {
        if (delivered && page.Sgs === game && game.EnterLoginScene === original)
          return original.apply(this, args);
        return;
      }
      if (wrapper !== guardedEntry || !current() || entryStarted) return;
      if (!used) { tick(); return; }
      // Ignore the game's unauthenticated scene startup while waiting for
      // the official callback. A fallback is scheduled only after it returns.
      if (!calling && args[0] !== true) return;
      if (!gameReadiness(game, fontGate, readyAt).ready) return;
      const self = page.AccountInfo?.Self || page.AccountInfo?.self;
      if (page.AccountInfo && !(self?.Token || self?.Ticket || self?.WeGameTicket)) return;
      try {
        if (!current()) return;
        entryStarted = true;
        const result = original.call(this, true);
        afterReturn(result, () => { entryReturned = true; settle(); });
        return result;
      } catch (_) { stop('failed'); }
    };
    game.EnterLoginScene = wrapper;
  }

  function tick() {
    if (done || ticking) return;
    ticking = true;
    try {
      if (Date.now() > deadline) return stop('timeout');
      bind(page.Sgs);
      if (done || !grant) return;
      if (!candidate) return progress('engine');
      const state = gameReadiness(candidate, fontGate, readyAt);
      if (!state.ready) {
        if (!used) progress(state.reason === 'FONT_PENDING' ? 'font' : 'resources');
        return;
      }
      if (!current()) return;
      if (page.ReqObj !== request || request.channel_id !== channel || page.channel_id !== channel)
        return stop('failed');
      if (!used) {
        used = true;
        progress('entering');
        calling = true;
        let result;
        try { result = callPlatformLoginBack(candidate, {code: 0, data: request}); }
        finally { calling = false; }
        afterReturn(result, () => {
          platformReturned = true;
          sentAt = Date.now();
          settle();
        });
      } else if (!entryStarted && platformReturned && Date.now() - sentAt >= 350) {
        wrapper.call(candidate, true);
      }
    } catch (_) { stop('failed'); }
    finally { ticking = false; }
  }

  try {
    Object.defineProperty(page, 'channel_id', {get: () => channel, set() {}});
    Object.defineProperty(page, 'ReqObj', {get: () => request, set(incoming) {
      if (incoming && typeof incoming === 'object' && !Array.isArray(incoming))
        Object.assign(request, incoming, grant, {channel_id: channel});
    }});
    request.channel_id = channel;
    if (!previous || previous.configurable)
      Object.defineProperty(page, 'Sgs', {configurable:true, enumerable:true, get:getExport, set:setExport});
    bind(exported);
    page.addEventListener('pagehide', () => stop(null), {once:true});
    bridge.onmessage = event => {
      if (done || grant) return;
      try {
        const data = JSON.parse(event.data);
        if (data.channel_id !== channel || !data.account || !data.token || !data.sign || !data.timestamp)
          return stop('failed');
        grant = data;
        Object.assign(request, grant);
        tick();
      } catch (_) { stop('failed'); }
    };
    report('ready:' + channel);
  } catch (_) { stop('failed'); }
})();
