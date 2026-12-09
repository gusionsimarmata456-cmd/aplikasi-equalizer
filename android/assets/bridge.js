(function () {
  'use strict';
  if (window.__eqSystemBridge) return;
  window.__eqSystemBridge = true;
  if (!window.AndroidEq) return;
  window.AndroidBridge = window.AndroidBridge || window.AndroidEq;
  // Hide Download menu in APK (download via web link).
  try {
    var dlBtn = document.querySelector('.main-menu [data-view="download"]') || document.querySelector('[data-view="download"]');
    if (dlBtn) dlBtn.classList.add('apk-hidden');
    var dlPanel = document.querySelector('[data-view-panel="download"]');
    if (dlPanel) dlPanel.classList.add('apk-hidden');
  } catch (e) {}

  var FREQS = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];

  function el(id) { return document.getElementById(id); }

  // ---------- panel UI ----------
  var panel = document.createElement('section');
  panel.id = 'sysEqPanel';
  panel.setAttribute('aria-label', 'Mode sistem semua aplikasi');
  panel.style.cssText = 'margin:14px 0;padding:14px 16px;border:1px solid var(--line,rgba(128,128,128,.35));' +
    'border-radius:14px;background:var(--panel-2,rgba(128,128,128,.08));display:flex;gap:14px;' +
    'align-items:flex-start;flex-wrap:wrap;';

  var text = document.createElement('div');
  text.style.cssText = 'flex:1 1 260px;min-width:0;';
  text.innerHTML =
    '<b style="font-size:15px;">Mode Sistem — Semua Aplikasi + Latar Belakang</b>' +
    '<p style="margin:6px 0 0;font-size:13px;line-height:1.55;color:var(--muted,#888);">' +
    'Nyalakan ini biar setelan EQ di halaman ini juga dipakai aplikasi lain ' +
    '(musik, video, dan lain-lain) dan tetap jalan walau kamu pindah aplikasi. ' +
    'Nanti ada notifikasi kecil yang nempel selama mode ini nyala — itu tandanya dia lagi kerja, ' +
    'bisa dimatikan dari notifikasi itu juga.</p>' +
    '<p style="margin:6px 0 0;font-size:12.5px;line-height:1.55;color:var(--muted,#888);">' +
    'Catatan jujur: hasilnya tergantung HP kamu ya. Android nggak ngizinin aplikasi biasa ' +
    'mengutak-atik suara semua aplikasi, jadi ada aplikasi yang mungkin nggak kena efeknya ' +
    '(misalnya sebagian game, telepon/video call, atau aplikasi berproteksi). ' +
    'Coba putar musik di aplikasi lain buat ngetes.</p>' +
    '<p id="sysEqStatus" style="margin:8px 0 0;font-size:13px;font-weight:700;">Mode sistem mati</p>';

  var toggleWrap = document.createElement('label');
  toggleWrap.style.cssText = 'display:flex;align-items:center;gap:10px;cursor:pointer;' +
    'font-weight:800;font-size:13px;padding-top:2px;';
  var toggle = document.createElement('input');
  toggle.type = 'checkbox';
  toggle.id = 'sysEqToggle';
  toggle.style.cssText = 'width:52px;height:30px;accent-color:var(--accent,#7c5cff);cursor:pointer;';
  toggle.setAttribute('aria-label', 'Aktifkan mode sistem untuk semua aplikasi dan jalan di latar belakang');
  var toggleLabel = document.createElement('span');
  toggleLabel.textContent = 'NYALAKAN';
  toggleWrap.appendChild(toggle);
  toggleWrap.appendChild(toggleLabel);

  panel.appendChild(text);
  panel.appendChild(toggleWrap);

  // v3.2 menu UI: put the toggle inside the Mode Sistem menu panel when present.
  var sistemPanel = document.querySelector('[data-view-panel="sistem"]');
  var header = document.querySelector('header.top');
  if (sistemPanel) {
    var head = sistemPanel.querySelector('.card-head');
    if (head && head.nextSibling) sistemPanel.insertBefore(panel, head.nextSibling);
    else sistemPanel.appendChild(panel);
  } else if (header && header.parentNode) {
    header.parentNode.insertBefore(panel, header.nextSibling);
  } else {
    document.body.insertBefore(panel, document.body.firstChild);
  }

  function refreshStatus() {
    try {
      var s = JSON.parse(window.AndroidEq.getStatus());
      toggle.checked = !!s.enabled;
      toggleLabel.textContent = s.enabled ? 'NYALA' : 'NYALAKAN';
      var st = el('sysEqStatus');
      if (st) st.textContent = s.message || (s.enabled ? 'Mode sistem aktif' : 'Mode sistem mati');
    } catch (e) { /* bridge unavailable */ }
  }
  window.__eqRefreshStatus = refreshStatus;

  toggle.addEventListener('change', function () {
    try { window.AndroidEq.setSystemMode(toggle.checked); } catch (e) {}
    setTimeout(refreshStatus, 500);
    setTimeout(refreshStatus, 1500);
  });

  // ---------- state sync: poll the existing UI ----------
  function readState() {
    var faders = document.querySelectorAll('#eqBands .fader');
    var gains = [];
    for (var i = 0; i < FREQS.length; i++) {
      var v = 0;
      if (faders[i]) v = parseFloat(faders[i].getAttribute('aria-valuenow')) || 0;
      gains.push(v);
    }
    var preamp = el('preamp') ? parseFloat(el('preamp').value) || 0 : 0;
    var bass = el('bassToggle') ? !!el('bassToggle').checked : false;
    // v3.3 knobs: Bass Dalam % drives native BassBoost strength; the knob
    // switch is synced with bassToggle by the page, but honour either.
    var bassKnob = document.querySelector('.knob[data-knob="bass"]');
    var bassPct = bassKnob ? parseFloat(bassKnob.getAttribute('aria-valuenow')) : NaN;
    if (isNaN(bassPct)) bassPct = (typeof window.__bassPct === 'number') ? window.__bassPct : 65;
    if (el('knobBassSw') && !el('knobBassSw').checked) bass = false;
    var clarity = el('clarity') ? parseFloat(el('clarity').value) || 0 : 0;
    // Detail Jernih knob writes the clarity slider; Ruang Virtual knob writes
    // reverbAmt (pct*0.6), so reading the sliders keeps both in sync.
    var reverb = el('reverbAmt') ? parseFloat(el('reverbAmt').value) || 0 : 0;
    if (el('knobVirtSw') && !el('knobVirtSw').checked) reverb = 0;
    var power = el('powerToggle') ? !!el('powerToggle').checked : true;
    var ab = el('abBtn');
    if (ab && (ab.classList.contains('holding') || ab.getAttribute('aria-pressed') === 'true')) power = false;
    return {
      gains: gains, preamp: preamp, bass: bass, bassPct: bassPct,
      clarity: clarity, reverb: reverb, power: power
    };
  }

  var lastJson = '';
  function sync() {
    try {
      var json = JSON.stringify(readState());
      if (json !== lastJson) {
        lastJson = json;
        window.AndroidEq.applyState(json);
      }
    } catch (e) { /* ignore */ }
  }

  refreshStatus();
  sync();
  setInterval(sync, 250);
  setInterval(refreshStatus, 4000);
})();
