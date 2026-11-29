/* Kasir UMKM */
(function () {
  'use strict';

  // ---------- KONFIG gambar: ganti logo/foto cukup di sini (atau timpa berkas di img/) ----------
  var KONFIG = {
    logo: 'img/logo.png',                // logo toko: sidebar, layar masuk, struk. '' = pakai ikon bawaan
    versi: '1.2.0',                      // versi template
    paket: 'com.smart.toko'
  };

  // ---------- Penyimpanan (localStorage, offline) ----------
  var KUNCI = 'smart-toko-v1';
  var NAMA_TEMA = (window.TEMA && TEMA.nama) || 'Smart Toko';

  function dataKosong() {
    return {
      toko: { namaDariTema: true, nama: NAMA_TEMA, alamat: '', telp: '', footer: 'Terima kasih sudah belanja!', rekening: '', qris: '' },
      kategori: ['Sembako', 'Minuman', 'Makanan Ringan', 'Kebutuhan Rumah', 'Lainnya'], produk: [], transaksi: [],
      kasir: [{ id: 'k1', nama: 'Admin', peran: 'admin' }],
      nomor: 0
    };
  }


  var D;
  // Hanya ada satu akun admin. Login memakai nomor WhatsApp + password buatan pemilik (disimpan sebagai hash, bukan teks asli).
  // Data lama/backup lama yang masih memakai PIN bawaan dianggap belum diatur: layar masuk meminta pemilik membuat akun.
  function kunciAdmin() {
    var a = D.kasir, k = a && a[0];
    if (!k || k.id !== 'k1') k = { id: 'k1', nama: 'Admin', peran: 'admin' };
    delete k.pin;
    if (!k.wa || !k.sandi || !k.garam) { delete k.wa; delete k.sandi; delete k.garam; delete k.pulih; delete k.garamP; }
    k.nama = 'Admin'; k.peran = 'admin';
    D.kasir = [k]; simpan();
  }
  function muat() {
    try { D = JSON.parse(localStorage.getItem(KUNCI)); } catch (e) { D = null; }
    if (!D || !D.produk) { D = dataKosong(); simpan(); }
    kunciAdmin();
    // Migrasi data lama: nama bawaan lama dianggap belum diubah pengguna.
    if (D.toko.namaDariTema === undefined) D.toko.namaDariTema = D.toko.nama === NAMA_TEMA;
    if (D.toko.namaDariTema) D.toko.nama = NAMA_TEMA;
    // v1.1.0: produk punya ciri foto untuk scan. Data lama tetap utuh, cukup diberi daftar kosong.
    D.produk.forEach(function (p) { if (!Array.isArray(p.fitur)) p.fitur = []; });
    // Pengaturan scan: ketelitian (% kemiripan minimal) dan flash. v1.2.0: auto bayar dihapus, diganti tombol potret manual.
    D.pengaturan = Object.assign({ ambangScan: 70, senterScan: true }, D.pengaturan || {});
    // v1.2.0: cukup 1 foto, jadi batas bawaan turun dari 80 ke 70. Hanya batas bawaan lama (80) yang diganti; angka yang sudah diubah pemilik tidak disentuh.
    if (!D.pengaturan.ambangV12) { if (D.pengaturan.ambangScan === 80) D.pengaturan.ambangScan = 70; D.pengaturan.ambangV12 = true; }
  }

  // ---------- Tema (lihat tema.css & tema.js) ----------
  var FONT_OK = ['Plus Jakarta Sans', 'Inter', 'Poppins', 'DM Sans', 'Space Grotesk', 'Nunito'];
  function terapkanTema(t) {
    var r = document.documentElement, st = r.style;
    if (t.utama) st.setProperty('--tema-utama', t.utama);
    if (t.aksen) st.setProperty('--tema-aksen', t.aksen);
    if (t.radius != null) st.setProperty('--tema-radius', typeof t.radius === 'number' ? t.radius + 'px' : t.radius);
    if (t.font) {
      var f = String(t.font).split(',')[0].replace(/["']/g, '').trim();
      st.setProperty('--tema-font', '"' + f + '", system-ui, sans-serif');
      var l = document.getElementById('fontTema');
      if (l && FONT_OK.indexOf(f) >= 0) l.href = 'https://fonts.googleapis.com/css2?family=' + f.replace(/ /g, '+') + ':wght@400;500;600;700;800&display=swap';
    }
    if (t.mode) { var m = t.mode === 'auto' ? (matchMedia('(prefers-color-scheme: dark)').matches ? 'gelap' : 'terang') : t.mode; r.setAttribute('data-mode', m); }
    if (t.bagian) terapkanBagian(t.bagian);
    setTimeout(hitungTeksBagian, 0);
    if (t.nama) {
      NAMA_TEMA = t.nama;
      if (D && D.toko.namaDariTema) { D.toko.nama = t.nama; $$('[data-tema-nama]').forEach(function (e) { e.textContent = t.nama; }); }
    }
  }
  window.addEventListener('message', function (e) { if (e.data && e.data.tipe === 'tema') terapkanTema(e.data); });
  // ---------- Bagian (customizer: warna per bagian, sorot, tap-untuk-pilih) ----------
  var PETA_BAGIAN = {
    nav: '.samping, .bawah, .masuk-merek',
    latar: 'main, .masuk-form, .pos-kiri, .hal',
    panel: '.panel, .kartu-produk, .keranjang, .ker-ringkas, .layar-uang, .numpad button, .tabel-bungkus, .trx, .angka:not(.sorot), dialog, .masuk-kartu',
    utama: '.tombol.utama, .nav.aktif, .chip.aktif, .tambah, .tautan, .angka.sorot, .pilih-kasir .aktif, .fab-keranjang',
    aksen: '.thumb, .di-ker, .masuk-ilus, .grafik .batang, .terlaris li, .stok.tipis',
    teks: 'h1, h2, h3, .total-besar, .kartu-produk b, .baris.total, .merek span'
  };
  var NAMA_BAGIAN = { nav: 'Navigasi', latar: 'Latar', panel: 'Panel', utama: 'Warna utama', aksen: 'Aksen', teks: 'Teks' };
  var VAR_BAGIAN = { latar: '--latar', panel: '--kartu', nav: '--nav', teks: '--teks' };
  function tandaiBagian() {
    var baru = 0;
    Object.keys(PETA_BAGIAN).forEach(function (b) {
      Array.prototype.forEach.call(document.querySelectorAll(PETA_BAGIAN[b]), function (el) { if (!el.hasAttribute('data-bagian')) { el.setAttribute('data-bagian', b); baru++; } });
    });
    if (baru && sorotAktif) sorot(sorotAktif);
  }
  // warna teks otomatis (terang/gelap) dari luminansi warna latar sebenarnya
  function warnaNyata(v) {
    var p = document.createElement('i'); p.style.cssText = 'position:absolute;width:0;height:0;background:var(' + v + ')';
    document.body.appendChild(p); var c = getComputedStyle(p).backgroundColor; p.remove();
    var m = c.match(/[\d.]+/g) || [255, 255, 255];
    if (/^color\(srgb/.test(c)) m = m.map(function (x) { return x * 255; });
    return m.slice(0, 3).map(Number);
  }
  function teksUntuk(v) {
    var l = warnaNyata(v).map(function (c) { c /= 255; return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); });
    var L = 0.2126 * l[0] + 0.7152 * l[1] + 0.0722 * l[2];
    return L > 0.4 ? '#14171a' : '#ffffff';
  }
  function hitungTeksBagian() {
    if (!document.body) return;
    var st = document.documentElement.style;
    st.setProperty('--tema-nav-teks', teksUntuk('--nav'));
    st.setProperty('--tema-utama-teks', teksUntuk('--utama'));
  }
  function terapkanBagian(bg) {
    var st = document.documentElement.style;
    Object.keys(VAR_BAGIAN).forEach(function (k) {
      if (bg[k] === undefined) return;
      if (bg[k]) { st.setProperty('--tema-' + k, bg[k]); st.setProperty(VAR_BAGIAN[k], bg[k]); }
      else { st.removeProperty('--tema-' + k); st.removeProperty(VAR_BAGIAN[k]); }
    });
  }
  var sorotAktif = null;
  function sorot(b) {
    sorotAktif = b;
    Array.prototype.forEach.call(document.querySelectorAll('[data-sorot]'), function (e) { e.removeAttribute('data-sorot'); });
    Array.prototype.forEach.call(document.querySelectorAll('.label-sorot'), function (e) { e.remove(); });
    if (!b) return;
    Array.prototype.forEach.call(document.querySelectorAll('[data-bagian="' + b + '"]'), function (e) {
      e.setAttribute('data-sorot', '');
      var r = e.getBoundingClientRect(); if (!r.width || !r.height) return;
      var lb = document.createElement('span'); lb.className = 'label-sorot'; lb.textContent = NAMA_BAGIAN[b] || b;
      lb.style.left = Math.max(2, r.left + 4) + 'px'; lb.style.top = Math.max(2, r.top + 4) + 'px';
      document.body.appendChild(lb);
    });
  }
  var modePilih = false, hoverEl = null;
  function bagianDari(t) { return t && t.closest ? t.closest('[data-bagian]') : null; }
  function setPilih(on) {
    modePilih = !!on; document.documentElement.classList.toggle('mode-pilih', modePilih);
    if (!modePilih && hoverEl) { hoverEl.removeAttribute('data-pilih-hover'); hoverEl = null; }
  }
  ['click', 'pointerdown', 'mousedown', 'touchstart', 'submit', 'keydown'].forEach(function (tipe) {
    document.addEventListener(tipe, function (e) {
      if (!modePilih) return;
      e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
      if (tipe === 'click') { var el = bagianDari(e.target); if (el) parent.postMessage({ tipe: 'bagian-dipilih', bagian: el.getAttribute('data-bagian') }, '*'); }
    }, { capture: true, passive: false });
  });
  document.addEventListener('mouseover', function (e) {
    if (!modePilih) return; var el = bagianDari(e.target);
    if (hoverEl && hoverEl !== el) hoverEl.removeAttribute('data-pilih-hover');
    hoverEl = el; if (el) el.setAttribute('data-pilih-hover', '');
  }, true);
  window.addEventListener('message', function (e) {
    var d = e.data; if (!d) return;
    if (d.tipe === 'sorot') sorot(d.bagian || null);
    else if (d.tipe === 'mode-pilih') setPilih(d.aktif);
  });
  new MutationObserver(function (ms) {
    var mode = ms.some(function (m) { return m.type === 'attributes'; });
    var dom = ms.some(function (m) { return m.type === 'childList' && Array.prototype.some.call(m.addedNodes, function (n) { return n.nodeType === 1 && n.className !== 'label-sorot'; }); });
    if (dom) tandaiBagian(); if (mode) hitungTeksBagian();
  }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['data-mode'] });
  tandaiBagian(); hitungTeksBagian();

  function simpan() { try { localStorage.setItem(KUNCI, JSON.stringify(D)); } catch (e) { toast('Gagal menyimpan: memori penuh'); } }

  // ---------- Utilitas ----------
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
  function rp(n) { return 'Rp' + Math.round(n || 0).toLocaleString('id-ID'); }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function uid() { return 'p' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6); }
  function dua(n) { return (n < 10 ? '0' : '') + n; }
  function tglKey(d) { return d.getFullYear() + '-' + dua(d.getMonth() + 1) + '-' + dua(d.getDate()); }
  function noTrx(d, n) { return 'TRX' + String(d.getFullYear()).slice(2) + dua(d.getMonth() + 1) + dua(d.getDate()) + '-' + String(n).padStart(4, '0'); }
  function fmtWaktu(iso) { var d = new Date(iso); return d.toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric' }) + ' ' + dua(d.getHours()) + ':' + dua(d.getMinutes()); }
  // ---------- Gambar produk: foto asli milik pengguna, atau inisial nama bila belum ada foto ----------
  function ilusInisial(p) { return '<span class="ilus-inisial" aria-hidden="true">' + esc(inisial(p.nama || '?')) + '</span>'; }
  function ilustrasi(p) {
    if (p.foto) return '<img class="ilus foto-produk" src="' + esc(p.foto) + '" alt="" loading="lazy" onerror="this.outerHTML=window.__ilusCadangan(\'' + p.id + '\')">';
    return ilusInisial(p);
  }
  window.__ilusCadangan = function (id) { var p = D.produk.filter(function (x) { return x.id === id; })[0]; return p ? ilusInisial(p) : ''; };
  // Logo: tampil di .merek bila gambar termuat; gagal dimuat -> inisial nama toko
  function pasangLogo() {
    if (!KONFIG.logo) return;
    $$('.merek .logo').forEach(function (svg) {
      if (svg.getAttribute('data-logo-siap')) return; svg.setAttribute('data-logo-siap', '1');
      var w = svg.getAttribute('width'), img = new Image(); img.className = 'logo logo-img'; img.alt = ''; img.width = w; img.height = w;
      img.onload = function () { svg.style.display = 'none'; svg.parentNode.insertBefore(img, svg); };
      img.onerror = function () { var sp = document.createElement('span'); sp.className = 'logo logo-inisial'; sp.setAttribute('aria-hidden', 'true'); sp.textContent = inisial((D && D.toko.nama) || NAMA_TEMA); sp.style.width = sp.style.height = w + 'px'; svg.style.display = 'none'; svg.parentNode.insertBefore(sp, svg); };
      img.src = KONFIG.logo;
    });
  }
  function kecilkanFoto(file, cb) {
    var r = new FileReader();
    r.onload = function () { var im = new Image(); im.onload = function () { var k = Math.min(1, 400 / Math.max(im.width, im.height)), c = document.createElement('canvas'); c.width = Math.round(im.width * k); c.height = Math.round(im.height * k); c.getContext('2d').drawImage(im, 0, 0, c.width, c.height); cb(c.toDataURL('image/jpeg', 0.8)); }; im.onerror = function () { toast('Berkas bukan gambar'); }; im.src = r.result; };
    r.readAsDataURL(file);
  }
  function nadaDari(s) { var h = 0; for (var i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0; return h % 4; }
  function inisial(s) { return s.split(/\s+/).slice(0, 2).map(function (w) { return w[0]; }).join('').toUpperCase(); }
  var tTimer;
  function toast(msg) { var t = $('#toast'); t.textContent = msg; t.classList.add('tampil'); clearTimeout(tTimer); tTimer = setTimeout(function () { t.classList.remove('tampil'); }, 2200); }
  function unduh(nama, isi, tipe) {
    if (window.AndroidBridge && AndroidBridge.saveFile) { // di dalam APK
      var fr = new FileReader();
      fr.onload = function () { AndroidBridge.saveFile(nama, tipe, String(fr.result).split(',')[1] || ''); };
      fr.readAsDataURL(new Blob([isi], { type: tipe }));
      return;
    }
    var a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([isi], { type: tipe }));
    a.download = nama; document.body.appendChild(a); a.click();
    setTimeout(function () { URL.revokeObjectURL(a.href); a.remove(); }, 500);
  }
  function csvSel(v) { v = String(v == null ? '' : v); return /[",\n]/.test(v) ? '"' + v.replace(/"/g, '""') + '"' : v; }
  function parseCSV(teks) {
    var baris = [], sel = '', row = [], kutip = false;
    for (var i = 0; i < teks.length; i++) {
      var c = teks[i];
      if (kutip) {
        if (c === '"' && teks[i + 1] === '"') { sel += '"'; i++; }
        else if (c === '"') kutip = false; else sel += c;
      } else if (c === '"') kutip = true;
      else if (c === ',') { row.push(sel); sel = ''; }
      else if (c === '\n' || c === '\r') { if (c === '\r' && teks[i + 1] === '\n') i++; row.push(sel); baris.push(row); row = []; sel = ''; }
      else sel += c;
    }
    if (sel || row.length) { row.push(sel); baris.push(row); }
    return baris.filter(function (r) { return r.join('').trim(); });
  }

  // ---------- Sesi kasir & login (nomor WhatsApp + password) ----------
  var pengguna = null, modeMasuk = 'masuk', gagalLogin = 0, kunciSampai = 0;
  function isAdmin() { return pengguna && pengguna.peran === 'admin'; }

  function normWa(s) {   // 0812..., +62812..., 812... -> 62812...
    var d = String(s || '').replace(/\D/g, '');
    if (d.indexOf('0') === 0) d = '62' + d.slice(1);
    else if (d.indexOf('8') === 0) d = '62' + d;
    return /^62\d{9,13}$/.test(d) ? d : '';
  }
  function tampilWa(d) { return d ? '0' + d.slice(2) : ''; }
  function samarWa(d) { var t = tampilWa(d); return t ? t.slice(0, 4) + '••••' + t.slice(-3) : ''; }
  function acakAngka(n) {
    var o = '', b = new Uint32Array(n), i;
    if (window.crypto && crypto.getRandomValues) crypto.getRandomValues(b); else for (i = 0; i < n; i++) b[i] = Math.random() * 4294967296;
    for (i = 0; i < n; i++) o += String(b[i] % 10);
    return o;
  }
  function acakHuruf(n) { var o = ''; while (o.length < n) o += Math.random().toString(36).slice(2); return o.slice(0, n); }
  function buatHash(garam, teks) {
    var enc = window.TextEncoder ? new TextEncoder() : null;
    if (enc && window.crypto && crypto.subtle) {
      return crypto.subtle.importKey('raw', enc.encode(teks), 'PBKDF2', false, ['deriveBits']).then(function (kunci) {
        return crypto.subtle.deriveBits({ name: 'PBKDF2', salt: enc.encode(garam), iterations: 20000, hash: 'SHA-256' }, kunci, 256);
      }).then(function (buf) { return Array.prototype.map.call(new Uint8Array(buf), function (x) { return ('0' + x.toString(16)).slice(-2); }).join(''); });
    }
    var s = garam + '|' + teks, h1 = 0xdeadbeef, h2 = 0x41c6ce57, i, c;   // cadangan kalau WebCrypto tidak ada
    for (i = 0; i < s.length; i++) { c = s.charCodeAt(i); h1 = Math.imul(h1 ^ c, 2654435761); h2 = Math.imul(h2 ^ c, 1597334677); }
    h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507) ^ Math.imul(h2 ^ (h2 >>> 13), 3266489909);
    h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507) ^ Math.imul(h1 ^ (h1 >>> 13), 3266489909);
    return Promise.resolve('x' + (4294967296 * (2097151 & h2) + (h1 >>> 0)).toString(16));
  }
  function setSandi(k, wa, sandi) {
    k.wa = wa; k.garam = acakHuruf(16);
    return buatHash(k.garam + ':sandi', sandi).then(function (h) { k.sandi = h; });
  }
  function setPulih(k) {
    var kode = acakAngka(8); k.garamP = acakHuruf(16);
    return buatHash(k.garamP + ':pulih', kode).then(function (h) { k.pulih = h; return kode; });
  }
  function cekSandi(k, teks) { return buatHash(k.garam + ':sandi', teks).then(function (h) { return h === k.sandi; }); }
  function cekKode(k, kode) { return k.pulih && k.garamP ? buatHash(k.garamP + ':pulih', kode).then(function (h) { return h === k.pulih; }) : Promise.resolve(false); }
  function terkunci() { return Date.now() < kunciSampai; }
  function catatGagal() { if (++gagalLogin >= 5) { kunciSampai = Date.now() + 30000; gagalLogin = 0; } }
  function pesanKunci() { return 'Terlalu banyak percobaan salah. Coba lagi ' + Math.ceil((kunciSampai - Date.now()) / 1000) + ' detik lagi.'; }

  function pesanMasuk(t) { var p = $('#masukPesan'); p.textContent = t || ''; p.hidden = !t; }
  function aturModeMasuk(m) {
    modeMasuk = m;
    var judul = { masuk: 'Masuk', daftar: 'Buat akun admin', pulih: 'Atur ulang password' };
    var info = { masuk: 'Masukkan nomor WhatsApp dan password.', daftar: 'Aplikasi ini belum punya akun. Buat nomor WhatsApp dan password untuk admin.', pulih: 'Masukkan nomor WhatsApp, kode pemulihan 8 angka, dan password baru.' };
    $('#masukJudul').textContent = judul[m]; $('#masukInfo').textContent = info[m];
    $('#lbKode').hidden = m !== 'pulih'; $('#lbSandi2').hidden = m === 'masuk';
    $('#tSandi').textContent = m === 'masuk' ? 'Password' : 'Password baru (min. 6 karakter)';
    $('#inSandi').setAttribute('autocomplete', m === 'masuk' ? 'current-password' : 'new-password');
    $('#btnMasuk').textContent = { masuk: 'Masuk', daftar: 'Simpan dan masuk', pulih: 'Simpan password baru' }[m];
    var lupa = $('#btnLupa'); lupa.hidden = m === 'daftar'; lupa.textContent = m === 'masuk' ? 'Lupa password?' : 'Kembali ke login';
    ['inSandi', 'inSandi2', 'inKode'].forEach(function (id) { $('#' + id).value = ''; });
    pesanMasuk('');
  }
  function tampilMasuk() {
    $('#aplikasi').hidden = true; $('#layarMasuk').hidden = false;
    $('#masukToko').textContent = D.toko.nama;
    var k = D.kasir[0];
    aturModeMasuk(k.wa && k.sandi ? 'masuk' : 'daftar');
    $('#inWa').value = k.wa ? tampilWa(k.wa) : '';
    setTimeout(function () { var f = k.wa ? $('#inSandi') : $('#inWa'); if (f && !$('#layarMasuk').hidden) f.focus(); }, 60);
  }

  function tampilKodePulih(kode, lanjut) {
    var d = dialog('<h3>Simpan kode pemulihan</h3>' +
      '<p class="redup kecil">Kode ini dipakai kalau lupa password. Aplikasi ini berjalan offline, jadi tidak bisa mengirim kode lewat WhatsApp. Catat atau screenshot kode ini, karena tidak akan ditampilkan lagi.</p>' +
      '<div class="kode-pulih" aria-label="Kode pemulihan">' + kode.slice(0, 4) + ' ' + kode.slice(4) + '</div>' +
      '<div class="dlg-aksi"><button type="button" class="tombol utama" id="kodeOk">Sudah saya simpan</button></div>', function (f) {
      $('#kodeOk', f).onclick = function () { $('#dlg').oncancel = null; tutupDialog(); if (lanjut) lanjut(); };
    });
    d.oncancel = function (e) { e.preventDefault(); };
  }

  function kirimMasuk() {
    var k = D.kasir[0], wa = normWa($('#inWa').value), s = $('#inSandi').value, s2 = $('#inSandi2').value;
    if (!wa) return pesanMasuk('Nomor WhatsApp tidak valid. Contoh: 081234567890');
    if (modeMasuk !== 'daftar' && terkunci()) return pesanMasuk(pesanKunci());
    if (modeMasuk === 'masuk') {
      if (!s) return pesanMasuk('Isi password dulu.');
      return cekSandi(k, s).then(function (ok) {
        if (ok && wa === k.wa) { gagalLogin = 0; masuk(k); }
        else { catatGagal(); pesanMasuk(terkunci() ? pesanKunci() : 'Nomor WhatsApp atau password salah.'); }
      });
    }
    if (s.length < 6) return pesanMasuk('Password minimal 6 karakter.');
    if (s !== s2) return pesanMasuk('Ulangi password belum sama.');
    if (modeMasuk === 'daftar') {
      return setSandi(k, wa, s).then(function () { return setPulih(k); }).then(function (kode) {
        simpan(); tampilKodePulih(kode, function () { masuk(k); });
      });
    }
    var kode = ($('#inKode').value || '').replace(/\D/g, '');
    cekKode(k, kode).then(function (ok) {
      if (!ok || wa !== k.wa) { catatGagal(); return pesanMasuk(terkunci() ? pesanKunci() : 'Nomor WhatsApp atau kode pemulihan salah.'); }
      gagalLogin = 0;
      setSandi(k, wa, s).then(function () { return setPulih(k); }).then(function (baru) {
        simpan(); toast('Password diganti'); tampilKodePulih(baru, function () { masuk(k); });
      });
    });
  }

  function dialogKeamanan() {
    var k = D.kasir[0];
    dialog('<h3>Keamanan akun</h3><div class="form">' +
      '<label>Nomor WhatsApp<input id="kWa" type="tel" inputmode="tel" autocomplete="off" value="' + esc(tampilWa(k.wa)) + '"></label>' +
      '<label>Password saat ini<input id="kLama" type="password" autocomplete="current-password"></label>' +
      '<label>Password baru <span class="redup kecil">(kosongkan kalau tidak diganti)</span><input id="kBaru" type="password" autocomplete="new-password"></label>' +
      '<label>Ulangi password baru<input id="kBaru2" type="password" autocomplete="new-password"></label>' +
      '<label class="cek"><input type="checkbox" id="kKode"> Buat kode pemulihan baru</label>' +
      '<p class="peringatan-scan" id="kPesan" hidden></p></div>' +
      '<div class="dlg-aksi"><button class="tombol" value="batal" formnovalidate>Batal</button><button class="tombol utama" type="button" id="kSimpan">Simpan</button></div>', function (f) {
      function pesan(t) { var p = $('#kPesan', f); p.textContent = t; p.hidden = !t; }
      $('#kSimpan', f).onclick = function () {
        var wa = normWa($('#kWa', f).value), lama = $('#kLama', f).value, baru = $('#kBaru', f).value, baru2 = $('#kBaru2', f).value, buatKode = $('#kKode', f).checked;
        if (terkunci()) return pesan(pesanKunci());
        if (!wa) return pesan('Nomor WhatsApp tidak valid. Contoh: 081234567890');
        if (baru && baru.length < 6) return pesan('Password baru minimal 6 karakter.');
        if (baru !== baru2) return pesan('Ulangi password baru belum sama.');
        cekSandi(k, lama).then(function (ok) {
          if (!ok) { catatGagal(); return pesan(terkunci() ? pesanKunci() : 'Password saat ini salah.'); }
          gagalLogin = 0;
          var kerja = baru ? setSandi(k, wa, baru) : Promise.resolve(); k.wa = wa;
          kerja.then(function () { return buatKode ? setPulih(k) : null; }).then(function (kode) {
            simpan(); renderAtur(); tutupDialog(); toast('Keamanan akun disimpan');
            if (kode) tampilKodePulih(kode);
          });
        });
      };
    });
  }

  function masuk(k) {
    pengguna = k; try { sessionStorage.setItem('kasir-sesi', k.id); } catch (e) {}
    $('#layarMasuk').hidden = true; $('#aplikasi').hidden = false;
    $('#namaKasir').textContent = k.nama;
    $('#namaTokoNav').textContent = D.toko.nama;
    $$('[data-hal="produk"],[data-hal="atur"]').forEach(function (b) { b.hidden = !isAdmin(); });
    var tg = $('#tglHariIni'); if (tg) tg.textContent = new Date().toLocaleDateString('id-ID', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
    var av = $('#avatarKasir'); if (av) av.textContent = inisial(k.nama);
    buka('kasir');
  }

  // ---------- Navigasi ----------
  function buka(hal) {
    $$('.hal').forEach(function (s) { s.classList.toggle('aktif', s.id === 'hal-' + hal); });
    try { $('main').scrollTop = 0; } catch (e) {}
    $$('.nav').forEach(function (b) { b.classList.toggle('aktif', b.dataset.hal === hal); });
    ({ kasir: renderPOS, produk: renderKelola, riwayat: renderRiwayat, laporan: renderLaporan, atur: renderAtur, zakat: function () { window.KasirFitur.zakat(); } })[hal]();
  }

  // ---------- POS ----------
  var keranjang = [], katAktif = 'Semua';
  function stokTerpakai(pid) { return keranjang.filter(function (i) { return i.pid === pid; }).reduce(function (s, i) { return s + i.qty; }, 0); }

  function renderPOS() {
    var kats = ['Semua'].concat(D.kategori);
    $('#chipKategori').innerHTML = kats.map(function (k) { var n = k === 'Semua' ? D.produk.length : D.produk.filter(function (p) { return p.kategori === k; }).length;
      return '<button class="chip' + (k === katAktif ? ' aktif' : '') + '" data-k="' + esc(k) + '" aria-pressed="' + (k === katAktif) + '">' + esc(k) + '<span class="chip-n">' + n + '</span></button>'; }).join('');
    var q = $('#cariProduk').value.trim().toLowerCase();
    var list = D.produk.filter(function (p) { return (katAktif === 'Semua' || p.kategori === katAktif) && p.nama.toLowerCase().indexOf(q) > -1; });
    $('#gridProduk').innerHTML = list.length ? list.map(function (p, n) {
      var sisa = p.stok - stokTerpakai(p.id), diKer = stokTerpakai(p.id);
      var min = Math.min.apply(null, p.varian.map(function (v) { return v.harga; }));
      return '<button class="kartu-produk' + (diKer ? ' dipilih' : '') + '" data-id="' + p.id + '" style="--i:' + Math.min(n, 14) + '"' + (sisa <= 0 ? ' disabled' : '') + ' aria-label="' + esc(p.nama) + ', ' + (p.varian.length > 1 ? 'mulai ' : '') + rp(min) + (sisa <= 0 ? ', stok habis' : '') + '">' +
        '<div class="thumb" data-nada="' + nadaDari(p.kategori + p.nama) + '">' + ilustrasi(p) + (diKer ? '<span class="di-ker">' + diKer + '</span>' : '') + (sisa <= 0 ? '<span class="habis">Habis</span>' : '') + '</div>' +
        '<span class="kp-teks"><b>' + esc(p.nama) + '</b><span class="stok' + (sisa <= 5 ? ' tipis' : '') + '">' + (sisa <= 0 ? 'Stok habis' : (sisa <= 5 ? 'Sisa ' : 'Stok ') + sisa) + (p.varian.length > 1 ? ' · ' + p.varian.length + ' varian' : '') + '</span></span>' +
        '<span class="kp-bawah"><span class="harga">' + (p.varian.length > 1 ? '<small>mulai</small> ' : '') + rp(min) + '</span><span class="tambah" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg></span></span></button>';
    }).join('') : '<div class="kosong"><svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="M20 20l-4-4"/></svg><b>Produk tidak ditemukan</b><span>Coba kata lain atau pilih kategori "Semua".</span></div>';
    renderKeranjang();
  }

  function tambahKeKeranjang(p, v) {
    if (p.stok - stokTerpakai(p.id) <= 0) return toast('Stok ' + p.nama + ' habis');
    var ada = keranjang.find(function (i) { return i.pid === p.id && i.varian === v.nama; });
    if (ada) ada.qty++; else keranjang.push({ pid: p.id, nama: p.nama, varian: v.nama, harga: v.harga, qty: 1 });
    renderPOS();
    var c = $('.kartu-produk[data-id="' + p.id + '"]'); if (c) { c.style.animation = 'none'; c.classList.add('bump'); }
    ['#kerJumlah', '#fabKeranjang'].forEach(function (q) { var e = $(q); if (e) { e.classList.remove('bump'); void e.offsetWidth; e.classList.add('bump'); } });
  }

  function hitung() {
    var sub = keranjang.reduce(function (s, i) { return s + i.harga * i.qty; }, 0);
    var nilai = Math.max(0, parseFloat($('#inDiskon').value) || 0);
    var dis = $('#tipeDiskon').value === 'persen' ? Math.round(sub * Math.min(nilai, 100) / 100) : Math.min(nilai, sub);
    return { subtotal: sub, diskon: dis, total: sub - dis };
  }

  function renderKeranjang() {
    var h = hitung(), jml = keranjang.reduce(function (s, i) { return s + i.qty; }, 0);
    $('#kerDaftar').innerHTML = keranjang.length ? keranjang.map(function (i, n) {
      var p = D.produk.find(function (x) { return x.id === i.pid; }) || { nama: i.nama, kategori: '', varian: [] };
      return '<li><span class="ker-thumb thumb" data-nada="' + nadaDari(p.kategori + p.nama) + '">' + ilustrasi(p) + '</span><span class="ker-info"><span class="nm">' + esc(i.nama) + '</span><span class="vr">' + esc(i.varian) + ' · ' + rp(i.harga) + '</span></span><span class="jml"><b>' + rp(i.harga * i.qty) + '</b><span class="qty"><button data-n="' + n + '" data-d="-1" aria-label="Kurangi ' + esc(i.nama) + '"><svg viewBox="0 0 24 24"><path d="M6 12h12"/></svg></button><span aria-live="polite">' + i.qty + '</span><button data-n="' + n + '" data-d="1" aria-label="Tambah ' + esc(i.nama) + '"><svg viewBox="0 0 24 24"><path d="M12 6v12M6 12h12"/></svg></button></span></span></li>';
    }).join('') : '<li class="ker-kosong"><svg viewBox="0 0 64 64" aria-hidden="true"><rect x="14" y="10" width="36" height="46" rx="6"/><path d="M22 22h20M22 30h20M22 38h12"/></svg><b>Belum ada pesanan</b><span>Ketuk menu di kiri untuk menambah.</span></li>';
    $('#kerNomor').textContent = '#' + String((D.nomor || 0) + 1).padStart(4, '0');
    $('#kerJumlah').textContent = jml + ' item';
    $('#kSubtotal').textContent = rp(h.subtotal);
    $('#kTotal').textContent = rp(h.total);
    $('#btnBayar').disabled = !keranjang.length;
    $('#fabJumlah').textContent = jml; $('#fabTotal').textContent = rp(h.total);
    var kd = $('#kDiskonBaris'); if (kd) kd.classList.toggle('ada', h.diskon > 0);
  }

  function dialog(html, siap) {
    var d = $('#dlg'); $('#dlgIsi').innerHTML = html;
    if (!d.open) d.showModal();
    if (siap) siap($('#dlgIsi'));
    return d;
  }
  function tutupDialog() { var d = $('#dlg'); if (d.open) d.close(); }

  function pilihVarian(p) {
    if (p.varian.length === 1) return tambahKeKeranjang(p, p.varian[0]);
    dialog('<h3>' + esc(p.nama) + '</h3><div class="pilih-varian">' + p.varian.map(function (v, i) {
      return '<button type="button" data-i="' + i + '"><span>' + esc(v.nama) + '</span><span>' + rp(v.harga) + '</span></button>';
    }).join('') + '</div><div class="dlg-aksi"><button class="tombol" value="batal">Batal</button></div>', function (f) {
      $$('[data-i]', f).forEach(function (b) { b.onclick = function () { tambahKeKeranjang(p, p.varian[+b.dataset.i]); tutupDialog(); }; });
    });
  }

  function dialogBayar() {
    var h = hitung();
    var cepat = [h.total, Math.ceil(h.total / 5000) * 5000, Math.ceil(h.total / 10000) * 10000, Math.ceil(h.total / 50000) * 50000, 100000]
      .filter(function (v, i, a) { return v >= h.total && a.indexOf(v) === i; }).slice(0, 4);
    var IK = { tunai: '<svg viewBox="0 0 24 24"><rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 10v4M18 10v4"/></svg>', qris: '<svg viewBox="0 0 24 24"><path d="M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 18h2v2h-2zM14 18h2M18 14h2"/></svg>', transfer: '<svg viewBox="0 0 24 24"><path d="M3 10l9-6 9 6M5 10v8M19 10v8M9 10v8M15 10v8M3 20h18"/></svg>' };
    var pad = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '000', '0', 'hapus'];
    dialog('<div class="bayar"><div class="bayar-kiri"><div class="bayar-kepala"><h3>Pembayaran</h3><span class="redup kecil">' + keranjang.reduce(function (s, i) { return s + i.qty; }, 0) + ' item' + (h.diskon ? ' · diskon ' + rp(h.diskon) : '') + '</span></div>' +
      '<div class="total-besar"><small>Total tagihan</small>' + rp(h.total) + '</div>' +
      '<div class="metode" role="radiogroup" aria-label="Metode bayar">' + ['tunai', 'qris', 'transfer'].map(function (m, i) { return '<label><input type="radio" name="metode" value="' + m + '"' + (i ? '' : ' checked') + '>' + IK[m] + '<span>' + { tunai: 'Tunai', qris: 'QRIS', transfer: 'Transfer' }[m] + '</span></label>'; }).join('') + '</div>' +
      '<div id="areaQris" class="qris" hidden>' + (D.toko.qris ? '<img src="' + esc(D.toko.qris) + '" alt="QRIS toko">' : '<b>QRIS belum diunggah. Pasang di menu Atur.</b>') + '<p class="redup kecil">Minta pelanggan memindai, cek notifikasi masuk, lalu selesaikan.</p></div>' +
      '<div id="areaTransfer" hidden class="rek"><small class="redup">Rekening tujuan</small><b>' + esc(D.toko.rekening || 'Atur nomor rekening di Pengaturan') + '</b><p class="redup kecil">Cek mutasi sebelum menyelesaikan.</p></div>' +
      '<div class="kembali" id="kembali"><span>Kembalian</span><span>Rp0</span></div></div>' +
      '<div class="bayar-kanan" id="areaTunai"><label class="layar-uang"><small>Uang diterima</small><span class="rp">Rp</span><input id="inBayar" type="number" inputmode="numeric" min="0" value="' + h.total + '"></label>' +
      '<div class="uang-cepat">' + cepat.map(function (v) { return '<button type="button" data-v="' + v + '">' + (v === h.total ? 'Uang pas' : rp(v)) + '</button>'; }).join('') + '</div>' +
      '<div class="numpad">' + pad.map(function (k) { return '<button type="button" data-np="' + k + '" aria-label="' + (k === 'hapus' ? 'Hapus angka' : k) + '">' + (k === 'hapus' ? '<svg viewBox="0 0 24 24"><path d="M9 5h11v14H9l-6-7z"/><path d="M13 9l5 6M18 9l-5 6"/></svg>' : k) + '</button>'; }).join('') + '</div></div>' +
      '<div class="dlg-aksi bayar-aksi"><button class="tombol" value="batal">Batal</button><button class="tombol utama besar" type="button" id="btnSelesai">Selesaikan pembayaran</button></div></div>', function (f) {
        var inB = $('#inBayar', f), baru = true;
        function upd() {
          var m = $('input[name=metode]:checked', f).value;
          $('#areaTunai', f).hidden = m !== 'tunai'; $('#areaQris', f).hidden = m !== 'qris'; $('#areaTransfer', f).hidden = m !== 'transfer';
          $('.bayar', f).classList.toggle('non-tunai', m !== 'tunai');
          var k = (parseFloat(inB.value) || 0) - h.total, el = $('#kembali', f);
          el.hidden = m !== 'tunai';
          el.classList.toggle('kurang', k < 0);
          el.innerHTML = '<span>' + (k < 0 ? 'Kurang' : 'Kembalian') + '</span><b>' + rp(Math.abs(k)) + '</b>';
        }
        $$('input[name=metode]', f).forEach(function (r) { r.onchange = upd; });
        inB.oninput = function () { baru = false; upd(); };
        $$('[data-v]', f).forEach(function (b) { b.onclick = function () { inB.value = b.dataset.v; baru = true; upd(); }; });
        $('.numpad', f).onclick = function (e) {
          var b = e.target.closest('[data-np]'); if (!b) return;
          var v = baru ? '' : String(inB.value || ''); baru = false;
          if (b.dataset.np === 'hapus') v = v.slice(0, -1); else if (v.length < 10) v = (v + b.dataset.np).replace(/^0+(?=\d)/, '');
          inB.value = v || 0; upd();
        };
        $('#btnSelesai', f).onclick = function () {
          var m = $('input[name=metode]:checked', f).value;
          var bayar = m === 'tunai' ? (parseFloat(inB.value) || 0) : h.total;
          if (bayar < h.total) { var k = $('#kembali', f); k.classList.remove('goyang'); void k.offsetWidth; k.classList.add('goyang'); return toast('Uang diterima masih kurang'); }
          selesaikan(m, bayar);
        };
        upd();
      });
  }

  function selesaikan(metode, bayar) {
    var h = hitung(), w = new Date();
    D.nomor = (D.nomor || 0) + 1;
    var trx = { id: noTrx(w, D.nomor), waktu: w.toISOString(), kasir: pengguna.nama, items: keranjang.map(function (i) { return Object.assign({}, i); }), subtotal: h.subtotal, diskon: h.diskon, total: h.total, metode: metode, bayar: bayar, kembali: bayar - h.total };
    trx.items.forEach(function (i) { var p = D.produk.find(function (x) { return x.id === i.pid; }); if (p) p.stok = Math.max(0, p.stok - i.qty); });
    D.transaksi.push(trx); simpan();
    keranjang = []; $('#inDiskon').value = 0; $('#panelKeranjang').classList.remove('buka');
    dialog('<div class="sukses"><svg class="centang" viewBox="0 0 52 52" aria-hidden="true"><circle cx="26" cy="26" r="24"/><path d="M15 27l7 7 15-16"/></svg><h3>Transaksi berhasil</h3><div class="total-besar"><small>' + { tunai: 'Tunai', qris: 'QRIS', transfer: 'Transfer' }[metode] + '</small>' + rp(trx.total) + '</div></div>' +
      (metode === 'tunai' ? '<div class="kembali"><span>Kembalian</span><span>' + rp(trx.kembali) + '</span></div>' : '') +
      '<p class="redup kecil" style="text-align:center;margin:0">' + trx.id + '</p>' +
      '<div class="dlg-aksi"><button class="tombol" type="button" id="btnCetak">Cetak struk</button><button class="tombol utama" value="ok">Transaksi baru</button></div>', function (f) {
        $('#btnCetak', f).onclick = function () { cetak(trx); };
      });
    renderPOS();
  }

  // ---------- Struk 58mm ----------
  function cetak(trx) {
    var t = D.toko;
    $('#struk').innerHTML = '<div class="tengah">' + (KONFIG.logo ? '<img class="struk-logo" src="' + esc(KONFIG.logo) + '" alt="" onerror="this.style.display=\'none\'">' : '') + '<h4>' + esc(t.nama) + '</h4>' + (t.alamat ? '<div>' + esc(t.alamat) + '</div>' : '') + (t.telp ? '<div>' + esc(t.telp) + '</div>' : '') + '</div>' +
      '<div class="gr"></div><div>' + trx.id + '</div><div>' + fmtWaktu(trx.waktu) + '</div><div>Kasir: ' + esc(trx.kasir) + '</div><div class="gr"></div>' +
      trx.items.map(function (i) { return '<div>' + esc(i.nama) + (i.varian ? ' (' + esc(i.varian) + ')' : '') + '</div><div class="br"><span>' + i.qty + ' x ' + rp(i.harga) + '</span><span>' + rp(i.qty * i.harga) + '</span></div>'; }).join('') +
      '<div class="gr"></div><div class="br"><span>Subtotal</span><span>' + rp(trx.subtotal) + '</span></div>' +
      (trx.diskon ? '<div class="br"><span>Diskon</span><span>-' + rp(trx.diskon) + '</span></div>' : '') +
      '<div class="br"><b>TOTAL</b><b>' + rp(trx.total) + '</b></div>' +
      '<div class="br"><span>' + trx.metode.toUpperCase() + '</span><span>' + rp(trx.bayar) + '</span></div>' +
      (trx.metode === 'tunai' ? '<div class="br"><span>Kembali</span><span>' + rp(trx.kembali) + '</span></div>' : '') +
      '<div class="gr"></div><div class="tengah">' + esc(t.footer) + '</div>';
    if (window.AndroidBridge && AndroidBridge.printPage) AndroidBridge.printPage(); else window.print();
  }

  // ---------- Kelola produk ----------
  function renderKelola() {
    var q = $('#cariKelola').value.trim().toLowerCase();
    var list = D.produk.filter(function (p) { return p.nama.toLowerCase().indexOf(q) > -1; });
    $('#tabelProduk').innerHTML = '<thead><tr><th>Produk</th><th>Kategori</th><th>Varian &amp; harga</th><th>Stok</th><th></th></tr></thead><tbody>' +
      (list.map(function (p) {
        return '<tr><td><b>' + esc(p.nama) + '</b></td><td>' + esc(p.kategori) + '</td><td>' + p.varian.map(function (v) { return esc(v.nama) + ' ' + rp(v.harga); }).join('<br>') + '</td>' +
          '<td><span class="lencana' + (p.stok <= 5 ? ' merah' : '') + '">' + p.stok + '</span></td>' +
          '<td style="text-align:right;white-space:nowrap"><button class="tautan" data-stok="' + p.id + '">+Stok</button> <button class="tautan" data-edit="' + p.id + '">Ubah</button></td></tr>';
      }).join('') || '<tr><td colspan="5" class="kosong">Belum ada produk.</td></tr>') + '</tbody>';
  }

  // Tambah produk sederhana: foto (kamera/galeri), nama, harga, simpan.
  function formProdukBaru() {
    var kat = D.kategori.indexOf('Lainnya') > -1 ? 'Lainnya' : (D.kategori[0] || '');
    dialog('<h3>Tambah produk</h3>' +
      '<div class="foto-ambil" style="display:grid;gap:10px;justify-items:center">' +
      '<span class="thumb foto-pratinjau" id="nFotoPra" data-nada="0" style="width:140px;height:140px"><span class="ilus-inisial" aria-hidden="true">+</span></span>' +
      '<div class="aksi wrap" style="justify-content:center">' +
      '<label class="tombol">Ambil foto<input id="nKamera" type="file" accept="image/*" capture="environment" hidden></label>' +
      '<label class="tombol">Pilih dari galeri<input id="nGaleri" type="file" accept="image/*" hidden></label></div></div>' +
      '<div class="form" style="margin-top:12px">' +
      '<label>Nama produk<input id="nNama" autocomplete="off"></label>' +
      '<label>Harga (Rp)<input id="nHarga" type="number" inputmode="numeric" min="0"></label>' +
      '<label>Kategori<select id="nKat">' + D.kategori.map(function (k) { return '<option' + (k === kat ? ' selected' : '') + '>' + esc(k) + '</option>'; }).join('') + '</select></label>' +
      '<label>Stok awal<input id="nStok" type="number" inputmode="numeric" min="0" value="100"></label>' +
      '</div>' +
      '<div class="dlg-aksi"><button class="tombol" value="batal" formnovalidate>Batal</button><button class="tombol utama" type="button" id="nSimpan">Simpan</button></div>', function (f) {
        var foto = '', fitur = [], tunggu = Promise.resolve();
        function pilih() {
          var fl = this.files && this.files[0]; this.value = ''; if (!fl) return;
          kecilkanFoto(fl, function (u) {
            foto = u; fitur = [];
            $('#nFotoPra', f).innerHTML = '<img class="ilus foto-produk" src="' + u + '" alt="">';
            tunggu = window.KasirFitur.ciriDariUrl(u).then(function (c) { fitur = c.slice(-window.KasirFitur.maksReferensi); }, function () {});
          });
        }
        $('#nKamera', f).onchange = pilih; $('#nGaleri', f).onchange = pilih;
        $('#nSimpan', f).onclick = function () {
          var nama = $('#nNama', f).value.trim(), harga = Math.max(0, parseInt($('#nHarga', f).value, 10) || 0);
          if (!nama) return toast('Nama produk wajib diisi');
          if (!harga) return toast('Harga produk wajib diisi');
          tunggu.then(function () {
            D.produk.push({ id: uid(), nama: nama, kategori: $('#nKat', f).value, stok: Math.max(0, parseInt($('#nStok', f).value, 10) || 0), foto: foto, fitur: fitur, varian: [{ nama: 'Reguler', harga: harga }] });
            simpan(); tutupDialog(); renderKelola(); toast('Produk disimpan');
          });
        };
      });
  }

  function formProduk(p) {
    var baru = !p; p = p || { nama: '', kategori: D.kategori[0] || '', stok: 0, varian: [{ nama: 'Reguler', harga: 0 }] };
    function barisV(v) { return '<div class="varian-baris"><input placeholder="Nama varian" value="' + esc(v.nama) + '" required><input type="number" min="0" placeholder="Harga" value="' + v.harga + '" required><button type="button" aria-label="Hapus varian">×</button></div>'; }
    dialog('<h3>' + (baru ? 'Tambah' : 'Ubah') + ' produk</h3><div class="form">' +
      '<label>Nama<input id="fNama" required value="' + esc(p.nama) + '"></label>' +
      '<label>Kategori<select id="fKat">' + D.kategori.map(function (k) { return '<option' + (k === p.kategori ? ' selected' : '') + '>' + esc(k) + '</option>'; }).join('') + '</select></label>' +
      '<label>Stok<input id="fStok" type="number" min="0" value="' + p.stok + '"></label>' +
      '<div class="foto-baris"><span class="thumb foto-pratinjau" id="fFotoPra" data-nada="' + nadaDari(p.kategori + p.nama) + '">' + (p.foto ? '<img class="ilus foto-produk" src="' + esc(p.foto) + '" alt="">' : '') + '</span><label>Foto produk (opsional)<input id="fFoto" type="file" accept="image/*"></label><button type="button" class="tautan" id="fFotoHapus">Hapus foto</button></div>' +
      '<div class="scan-form"><b class="kecil">Foto untuk scan <span class="redup" id="fScanN"></span></b><label class="tombol">Tambah foto<input id="fScan" type="file" accept="image/*" capture="environment" multiple hidden></label><button type="button" class="tautan" id="fScanHapus">Hapus semua</button><span class="redup kecil">Ambil 3-5 foto dari sudut berbeda agar scan lebih akurat.</span></div>' +
      '<div><b class="kecil">Varian &amp; harga</b><div id="fVarian" class="form" style="margin-top:6px">' + p.varian.map(barisV).join('') + '</div>' +
      '<button type="button" class="tautan" id="fTambahV">+ varian</button></div></div>' +
      '<div class="dlg-aksi">' + (baru ? '' : '<button type="button" class="tombol bahaya" id="fHapus" style="margin-right:auto">Hapus</button>') +
      '<button class="tombol" value="batal" formnovalidate>Batal</button><button class="tombol utama" type="button" id="fSimpan">Simpan</button></div>', function (f) {
        function ikatHapus() { $$('.varian-baris button', f).forEach(function (b) { b.onclick = function () { if ($$('.varian-baris', f).length > 1) b.parentNode.remove(); }; }); }
        ikatHapus();
        var fotoBaru = p.foto || '';
        var fiturBaru = (p.fitur || []).slice();
        function tampilFitur() { $('#fScanN', f).textContent = fiturBaru.length ? '(' + Math.ceil(fiturBaru.length / window.KasirFitur.perFoto) + ' foto tersimpan)' : '(belum ada)'; }
        function tambahCiri(c) { fiturBaru = fiturBaru.concat(c).slice(-window.KasirFitur.maksReferensi); tampilFitur(); }
        tampilFitur();
        $('#fScan', f).onchange = function () {
          var fl = Array.prototype.slice.call(this.files); this.value = '';
          fl.reduce(function (rantai, berkas) { return rantai.then(function () { return window.KasirFitur.ciriDariBerkas(berkas).then(tambahCiri); }); }, Promise.resolve())
            .then(function () { toast('Foto scan ditambahkan'); }, function () { toast('Foto tidak bisa dibaca'); });
        };
        $('#fScanHapus', f).onclick = function () { fiturBaru = []; tampilFitur(); };
        $('#fFoto', f).onchange = function () { var fl = this.files[0]; if (fl) kecilkanFoto(fl, function (u) { fotoBaru = u; window.KasirFitur.ciriDariUrl(u).then(tambahCiri, function () {}); $('#fFotoPra', f).innerHTML = '<img class="ilus foto-produk" src="' + u + '" alt="">'; }); };
        $('#fFotoHapus', f).onclick = function () { fotoBaru = ''; $('#fFoto', f).value = ''; $('#fFotoPra', f).innerHTML = ''; };
        $('#fTambahV', f).onclick = function () { $('#fVarian', f).insertAdjacentHTML('beforeend', barisV({ nama: '', harga: 0 })); ikatHapus(); };
        if (!baru) $('#fHapus', f).onclick = function () { if (confirm('Hapus ' + p.nama + '?')) { D.produk = D.produk.filter(function (x) { return x.id !== p.id; }); simpan(); tutupDialog(); renderKelola(); } };
        $('#fSimpan', f).onclick = function () {
          var nama = $('#fNama', f).value.trim();
          var varian = $$('.varian-baris', f).map(function (r) { var i = $$('input', r); return { nama: i[0].value.trim() || 'Reguler', harga: Math.max(0, +i[1].value || 0) }; });
          if (!nama) return toast('Nama produk wajib diisi');
          if (!D.kategori.length) return toast('Buat kategori dulu');
          var data = { nama: nama, kategori: $('#fKat', f).value, stok: Math.max(0, parseInt($('#fStok', f).value, 10) || 0), foto: fotoBaru, fitur: fiturBaru, varian: varian };
          if (baru) D.produk.push(Object.assign({ id: uid() }, data)); else Object.assign(p, data);
          simpan(); tutupDialog(); renderKelola(); toast('Produk disimpan');
        };
      });
  }

  function formKategori() {
    function isi() {
      return '<h3>Kategori</h3><ul class="daftar-kasir">' + D.kategori.map(function (k, i) {
        var n = D.produk.filter(function (p) { return p.kategori === k; }).length;
        return '<li><span>' + esc(k) + ' <span class="redup kecil">(' + n + ' produk)</span></span><button type="button" class="tautan" data-h="' + i + '"' + (n ? ' disabled title="Masih dipakai"' : '') + '>Hapus</button></li>';
      }).join('') + '</ul><div class="form sebaris" style="grid-template-columns:1fr auto"><input id="kBaru" placeholder="Kategori baru"><button type="button" class="tombol" id="kTambah">Tambah</button></div><div class="dlg-aksi"><button class="tombol utama" value="ok">Selesai</button></div>';
    }
    function ikat(f) {
      $('#kTambah', f).onclick = function () { var v = $('#kBaru', f).value.trim(); if (v && D.kategori.indexOf(v) < 0) { D.kategori.push(v); simpan(); dialog(isi(), ikat); } };
      $$('[data-h]', f).forEach(function (b) { b.onclick = function () { D.kategori.splice(+b.dataset.h, 1); simpan(); dialog(isi(), ikat); }; });
    }
    dialog(isi(), ikat);
  }

  // ---------- Riwayat ----------
  function trxFilter() {
    var t = $('#filterTanggal').value;
    return D.transaksi.filter(function (x) { return !t || tglKey(new Date(x.waktu)) === t; }).slice().reverse();
  }
  function renderRiwayat() {
    var list = trxFilter();
    $('#daftarTrx').innerHTML = list.length ? list.slice(0, 200).map(function (x) {
      return '<div class="trx"><div><b>' + x.id + '</b><div class="meta">' + fmtWaktu(x.waktu) + ' · ' + esc(x.kasir) + ' · ' + x.metode.toUpperCase() + ' · ' + x.items.reduce(function (s, i) { return s + i.qty; }, 0) + ' item</div>' +
        '<div class="meta">' + x.items.map(function (i) { return esc(i.nama) + ' ×' + i.qty; }).join(', ') + '</div></div><div class="tot">' + rp(x.total) + '</div>' +
        '<div class="aksi"><button class="tombol" data-cetak="' + x.id + '">Cetak</button>' + (isAdmin() ? '<button class="tombol bahaya" data-hapus="' + x.id + '">Batalkan</button>' : '') + '</div></div>';
    }).join('') : '<p class="kosong">Belum ada transaksi.</p>';
  }

  function eksporTrx() {
    var rows = [['id', 'waktu', 'kasir', 'produk', 'varian', 'qty', 'harga', 'subtotal_item', 'diskon_trx', 'total_trx', 'metode']];
    trxFilter().reverse().forEach(function (x) { x.items.forEach(function (i) { rows.push([x.id, x.waktu, x.kasir, i.nama, i.varian, i.qty, i.harga, i.qty * i.harga, x.diskon, x.total, x.metode]); }); });
    unduh('transaksi-' + ($('#filterTanggal').value || 'semua') + '.csv', '﻿' + rows.map(function (r) { return r.map(csvSel).join(','); }).join('\n'), 'text/csv');
  }

  // ---------- Laporan ----------
  var modeLap = 'hari';
  function ringkasan(list) {
    var omzet = 0, item = 0, perProduk = {}, metode = { tunai: 0, qris: 0, transfer: 0 };
    list.forEach(function (x) {
      omzet += x.total; metode[x.metode] = (metode[x.metode] || 0) + x.total;
      x.items.forEach(function (i) { item += i.qty; var k = i.nama; perProduk[k] = perProduk[k] || { nama: k, qty: 0, nilai: 0 }; perProduk[k].qty += i.qty; perProduk[k].nilai += i.qty * i.harga; });
    });
    var top = Object.keys(perProduk).map(function (k) { return perProduk[k]; }).sort(function (a, b) { return b.qty - a.qty || b.nilai - a.nilai; });
    return { omzet: omzet, trx: list.length, item: item, rata: list.length ? omzet / list.length : 0, top: top, metode: metode };
  }
  function renderLaporan() {
    var inp = $('#tglLaporan'); if (!inp.value) inp.value = tglKey(new Date());
    var t = new Date(inp.value + 'T00:00:00');
    var list = D.transaksi.filter(function (x) { var d = new Date(x.waktu); return modeLap === 'hari' ? tglKey(d) === inp.value : d.getFullYear() === t.getFullYear() && d.getMonth() === t.getMonth(); });
    var r = ringkasan(list);
    $('#kartuAngka').innerHTML = '<div class="angka sorot"><small>Omzet</small><b>' + rp(r.omzet) + '</b></div><div class="angka"><small>Transaksi</small><b>' + r.trx + '</b></div><div class="angka"><small>Item terjual</small><b>' + r.item + '</b></div><div class="angka"><small>Rata-rata/struk</small><b>' + rp(r.rata) + '</b></div>';
    var batang = [];
    if (modeLap === 'hari') {
      $('#judulGrafik').textContent = 'Penjualan per jam';
      for (var j = 7; j <= 22; j++) batang.push({ l: j, v: 0 });
      list.forEach(function (x) { var h = new Date(x.waktu).getHours(); var b = batang.find(function (z) { return z.l === h; }); if (b) b.v += x.total; });
    } else {
      $('#judulGrafik').textContent = 'Penjualan per tanggal';
      var hari = new Date(t.getFullYear(), t.getMonth() + 1, 0).getDate();
      for (var d = 1; d <= hari; d++) batang.push({ l: d, v: 0 });
      list.forEach(function (x) { batang[new Date(x.waktu).getDate() - 1].v += x.total; });
    }
    var maks = Math.max.apply(null, batang.map(function (b) { return b.v; }).concat([1]));
    $('#grafik').innerHTML = batang.map(function (b, i) {
      var lbl = modeLap === 'bulan' && i % 5 !== 0 && b.l !== batang.length ? '&nbsp;' : b.l;
      return '<div class="kol" title="' + b.l + ': ' + rp(b.v) + '"><div class="batang' + (b.v ? '' : ' nol') + '" style="height:' + (b.v / maks * 100) + '%"></div><small>' + lbl + '</small></div>';
    }).join('');
    $('#terlaris').innerHTML = r.top.slice(0, 7).map(function (p) { return '<li><span>' + esc(p.nama) + '</span><b>' + p.qty + '×</b></li>'; }).join('') || '<li style="display:block" class="redup">Belum ada penjualan.</li>';
    $('#metodeRingkas').innerHTML = ['tunai', 'qris', 'transfer'].map(function (m) { return '<div><small class="redup">' + m.toUpperCase() + '</small><b>' + rp(r.metode[m]) + '</b></div>'; }).join('');
  }

  // ---------- Pengaturan ----------
  function renderAtur() {
    var f = $('#formToko');
    ['nama', 'alamat', 'telp', 'footer', 'rekening'].forEach(function (k) { f.elements[k].value = D.toko[k] || ''; });
    $('#waAkun').textContent = samarWa(D.kasir[0].wa) || '-';
    $('#setAmbang').value = D.pengaturan.ambangScan;
    $('#qrisPratinjau').innerHTML = D.toko.qris ? '<img src="' + esc(D.toko.qris) + '" alt="QRIS toko">' : '<p class="redup kecil">Belum ada QRIS.</p>';
  }

  function eksporProdukCSV() {
    var rows = [['nama', 'kategori', 'stok', 'varian']].concat(D.produk.map(function (p) { return [p.nama, p.kategori, p.stok, p.varian.map(function (v) { return v.nama + ':' + v.harga; }).join('|')]; }));
    unduh('produk.csv', '﻿' + rows.map(function (r) { return r.map(csvSel).join(','); }).join('\n'), 'text/csv');
  }
  function imporProdukCSV(teks) {
    var rows = parseCSV(teks.replace(/^﻿/, ''));
    if (rows.length && /nama/i.test(rows[0][0])) rows.shift();
    var n = 0;
    rows.forEach(function (r) {
      var nama = (r[0] || '').trim(); if (!nama) return;
      var kat = (r[1] || 'Umum').trim();
      if (D.kategori.indexOf(kat) < 0) D.kategori.push(kat);
      var varian = (r[3] || 'Reguler:0').split('|').map(function (s) { var a = s.split(':'); return { nama: (a[0] || 'Reguler').trim(), harga: Math.max(0, parseInt(a[1], 10) || 0) }; });
      var ada = D.produk.find(function (p) { return p.nama.toLowerCase() === nama.toLowerCase(); });
      var data = { nama: nama, kategori: kat, stok: Math.max(0, parseInt(r[2], 10) || 0), varian: varian };
      if (ada) Object.assign(ada, data); else D.produk.push(Object.assign({ id: uid() }, data));
      n++;
    });
    simpan(); return n;
  }
  function bacaFile(input, cb) {
    var file = input.files[0]; if (!file) return;
    var r = new FileReader(); r.onload = function () { cb(String(r.result)); input.value = ''; }; r.readAsText(file);
  }

  // ---------- Event ----------
  function ikatEvent() {
    $('#formMasuk').onsubmit = function (e) { e.preventDefault(); kirimMasuk(); };
    $('#btnLupa').onclick = function () { aturModeMasuk(modeMasuk === 'masuk' ? 'pulih' : 'masuk'); };
    $('#btnKeamanan').onclick = dialogKeamanan;
    $('#setAmbang').onchange = function () {
      var n = Math.max(50, Math.min(95, parseInt(this.value, 10) || 70)); this.value = n; D.pengaturan.ambangScan = n; simpan(); toast('Ketelitian scan ' + n + '%');
    };

    $('#navBawah').innerHTML = $$('.samping .nav').map(function (b) { return b.outerHTML; }).join('');
    document.addEventListener('click', function (e) { var n = e.target.closest('.nav'); if (n) buka(n.dataset.hal); });
    $('#btnKeluar').onclick = function () { pengguna = null; keranjang = []; try { sessionStorage.removeItem('kasir-sesi'); } catch (er) {} tampilMasuk(); };

    $('#cariProduk').oninput = renderPOS;
    $('#chipKategori').onclick = function (e) { var c = e.target.closest('.chip'); if (c) { katAktif = c.dataset.k; renderPOS(); } };
    $('#gridProduk').onclick = function (e) { var k = e.target.closest('.kartu-produk'); if (k) pilihVarian(D.produk.find(function (p) { return p.id === k.dataset.id; })); };
    $('#kerDaftar').onclick = function (e) {
      var b = e.target.closest('[data-n]'); if (!b) return;
      var it = keranjang[+b.dataset.n], d = +b.dataset.d;
      if (d > 0) { var p = D.produk.find(function (x) { return x.id === it.pid; }); if (p && p.stok - stokTerpakai(p.id) <= 0) return toast('Stok tidak cukup'); }
      it.qty += d; if (it.qty <= 0) keranjang.splice(+b.dataset.n, 1);
      renderPOS();
    };
    $('#inDiskon').oninput = renderKeranjang; $('#tipeDiskon').onchange = renderKeranjang;
    $('#btnKosongkan').onclick = function () { keranjang = []; renderPOS(); };
    $('#btnBayar').onclick = dialogBayar;
    $('#fabKeranjang').onclick = function () { $('#panelKeranjang').classList.toggle('buka'); };
    document.addEventListener('click', function (e) {
      var pk = $('#panelKeranjang');
      if (pk.classList.contains('buka') && !pk.contains(e.target) && !e.target.closest('#fabKeranjang') && !e.target.closest('dialog')) pk.classList.remove('buka');
    });

    // geser panel pesanan ke bawah untuk menutup (tampilan HP)
    (function () {
      var pk = $('#panelKeranjang'), y0 = null, dy = 0;
      pk.addEventListener('touchstart', function (e) {
        if (!pk.classList.contains('buka')) return;
        var t = e.touches[0];
        if (t.clientY - pk.getBoundingClientRect().top > 72 && !e.target.closest('.ker-kepala')) return;
        y0 = t.clientY; dy = 0; pk.style.transition = 'none';
      }, { passive: true });
      pk.addEventListener('touchmove', function (e) {
        if (y0 === null) return;
        dy = Math.max(0, e.touches[0].clientY - y0);
        pk.style.transform = 'translateY(' + dy + 'px)';
      }, { passive: true });
      function selesai() {
        if (y0 === null) return;
        var tutup = dy > 90;
        y0 = null; dy = 0; pk.style.transition = ''; pk.style.transform = '';
        if (tutup) pk.classList.remove('buka');
      }
      pk.addEventListener('touchend', selesai);
      pk.addEventListener('touchcancel', selesai);
    })();

    $('#cariKelola').oninput = renderKelola;
    $('#btnTambahProduk').onclick = function () { formProdukBaru(); };
    $('#btnKategori').onclick = formKategori;
    $('#tabelProduk').onclick = function (e) {
      var ed = e.target.closest('[data-edit]'), st = e.target.closest('[data-stok]');
      if (ed) formProduk(D.produk.find(function (p) { return p.id === ed.dataset.edit; }));
      if (st) { var p = D.produk.find(function (x) { return x.id === st.dataset.stok; }); var n = parseInt(prompt('Tambah stok ' + p.nama + ' sebanyak:', '10'), 10); if (n) { p.stok = Math.max(0, p.stok + n); simpan(); renderKelola(); toast('Stok jadi ' + p.stok); } }
    };

    $('#filterTanggal').onchange = renderRiwayat;
    $('#btnEksporTrx').onclick = eksporTrx;
    $('#daftarTrx').onclick = function (e) {
      var c = e.target.closest('[data-cetak]'), h = e.target.closest('[data-hapus]');
      if (c) cetak(D.transaksi.find(function (x) { return x.id === c.dataset.cetak; }));
      if (h && confirm('Batalkan transaksi ini? Stok akan dikembalikan.')) {
        var x = D.transaksi.find(function (t) { return t.id === h.dataset.hapus; });
        x.items.forEach(function (i) { var p = D.produk.find(function (q) { return q.id === i.pid; }); if (p) p.stok += i.qty; });
        D.transaksi = D.transaksi.filter(function (t) { return t !== x; }); simpan(); renderRiwayat(); toast('Transaksi dibatalkan');
      }
    };

    $('#segLaporan').onclick = function (e) { var b = e.target.closest('button'); if (!b) return; modeLap = b.dataset.mode; $$('#segLaporan button').forEach(function (x) { x.classList.toggle('aktif', x === b); }); renderLaporan(); };
    $('#tglLaporan').onchange = renderLaporan;

    $('#formToko').onsubmit = function (e) {
      e.preventDefault(); var f = e.target;
      var namaLama = D.toko.nama;
      ['nama', 'alamat', 'telp', 'footer', 'rekening'].forEach(function (k) { D.toko[k] = f.elements[k].value.trim(); });
      if (D.toko.nama !== namaLama) D.toko.namaDariTema = false;
      simpan(); $('#namaTokoNav').textContent = D.toko.nama; toast('Profil toko disimpan');
    };
    $('#fileQris').onchange = function () {
      var inp = this, fl = inp.files && inp.files[0]; if (!fl) return;
      var r = new FileReader();
      r.onload = function () {
        var im = new Image();
        im.onload = function () {
          var k = Math.min(1, 700 / Math.max(im.width, im.height)), c = document.createElement('canvas');
          c.width = Math.round(im.width * k); c.height = Math.round(im.height * k);
          var g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(im, 0, 0, c.width, c.height);
          D.toko.qris = c.toDataURL('image/png'); simpan(); renderAtur(); toast('QRIS disimpan'); inp.value = '';
        };
        im.onerror = function () { toast('Gambar tidak bisa dibaca'); };
        im.src = r.result;
      };
      r.readAsDataURL(fl);
    };
    $('#btnQrisHapus').onclick = function () { if (D.toko.qris && confirm('Hapus QRIS toko?')) { D.toko.qris = ''; simpan(); renderAtur(); toast('QRIS dihapus'); } };
    $('#btnBackup').onclick = function () { unduh('backup-kasir-' + tglKey(new Date()) + '.json', JSON.stringify(D, null, 1), 'application/json'); };
    $('#fileBackup').onchange = function () {
      bacaFile(this, function (t) {
        try { var x = JSON.parse(t); if (!x.produk || !x.kasir) throw 0; if (confirm('Timpa semua data dengan backup ini?')) { D = x; kunciAdmin(); simpan(); if (window.KasirFitur) KasirFitur.migrasi(); toast('Backup dipulihkan'); tampilMasuk(); } }
        catch (er) { toast('File backup tidak valid'); }
      });
    };
    $('#btnEksporProduk').onclick = eksporProdukCSV;
    $('#fileCsv').onchange = function () { bacaFile(this, function (t) { toast(imporProdukCSV(t) + ' produk diimpor'); }); };
    $('#btnReset').onclick = function () { if (confirm('Yakin hapus SEMUA data? Backup dulu ya.')) { D = dataKosong(); simpan(); toast('Data dikosongkan. Buat akun admin baru.'); tampilMasuk(); } };
  }

  // ---------- Mulai ----------
  window.KasirCtx = { data: function () { return D; }, simpan: simpan, dialog: dialog, tutupDialog: tutupDialog, toast: toast, esc: esc, pilihVarian: pilihVarian, stokTerpakai: stokTerpakai,
    jumlahItem: function () { return keranjang.reduce(function (s, i) { return s + i.qty; }, 0); },
    bayar: function () { if (keranjang.length) dialogBayar(); },
    // Ringkasan keranjang per produk (semua varian digabung) untuk tombol - dan + di layar scan.
    keranjangRingkas: function () {
      var m = {}, o = [];
      keranjang.forEach(function (i) { if (!m[i.pid]) { m[i.pid] = { pid: i.pid, qty: 0 }; o.push(m[i.pid]); } m[i.pid].qty += i.qty; });
      return o;
    },
    // d > 0: tambah satu (varian terakhir yang dipakai); d < 0: kurangi satu, hapus dari keranjang kalau habis.
    ubahQty: function (p, d) {
      var item = null, n;
      for (n = keranjang.length - 1; n >= 0; n--) if (keranjang[n].pid === p.id) { item = keranjang[n]; break; }
      if (d > 0) {
        if (!item) return pilihVarian(p);
        return tambahKeKeranjang(p, p.varian.find(function (v) { return v.nama === item.varian; }) || p.varian[0]);
      }
      if (!item) return;
      item.qty--; if (item.qty <= 0) keranjang.splice(keranjang.indexOf(item), 1);
      renderPOS();
    } };
  var elVersi = document.getElementById('versiApp'); if (elVersi) elVersi.textContent = 'Kasir v' + KONFIG.versi + ' · ' + KONFIG.paket;
  muat(); ikatEvent(); pasangLogo();
  if (window.KasirFitur && KasirFitur.migrasi) KasirFitur.migrasi();
  var sesi = null; try { sesi = sessionStorage.getItem('kasir-sesi'); } catch (e) {}
  var k = sesi && D.kasir.find(function (x) { return x.id === sesi; });
  if (k && k.wa && k.sandi) masuk(k); else tampilMasuk();

  if ('serviceWorker' in navigator && location.protocol !== 'file:' && location.hostname !== 'appassets.androidplatform.net') navigator.serviceWorker.register('sw.js').catch(function () {});

  // untuk pengujian
  window.__kasir = { hitung: hitung, ringkasan: ringkasan, parseCSV: parseCSV, imporProdukCSV: imporProdukCSV, data: function () { return D; }, tema: terapkanTema, keranjang: function () { return keranjang; }, tambah: tambahKeKeranjang, selesaikan: selesaikan };
})();
