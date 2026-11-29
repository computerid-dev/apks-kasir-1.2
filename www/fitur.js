/* Fitur tambahan: scan produk lewat kamera live (offline, tanpa latih) dan kalkulator zakat.
   Berkas ini dimuat sebelum app.js. Ia memakai window.KasirCtx yang disediakan app.js. */
(function () {
  'use strict';

  var UKURAN = 64;                 // foto diperkecil jadi 64x64 sebelum dihitung cirinya
  var SKALA_REF = [1, 0.8, 0.64];  // variasi bidikan per foto referensi (penuh, zoom 80%, zoom 64%)
  var SKALA_LIVE = [1, 0.8];       // variasi bidikan per frame kamera
  var MAKS_REFERENSI = 30;         // batas ciri per produk, supaya penyimpanan tidak membengkak
  var VERSI_CIRI = 2;              // naik kalau rumus ciri berubah (ciri lama dihitung ulang dari foto produk)
  var AMBANG_BAWAAN = 70;          // % kemiripan minimal agar produk langsung terpilih (bisa diubah di Atur). v1.2.0: 70 karena cukup 1 foto (v1.1.0: 80 dengan 3 foto)
  var T_ADA = 0.06;                // selisih piksel terhadap latar kosong yang dianggap "ada benda di depan kamera"
  var T_WARNA = 0.09;              // selisih warna rata-rata (0-1) terhadap latar kosong: menangkap benda polos satu warna yang tidak punya pola
  var T_DIAM = 0.025;              // selisih antar-frame di bawah ini dianggap benda sudah diam
  var SELISIH = 0.12;              // jarak minimal skor terbaik dari kandidat kedua
  var AMBANG_SATU = 0.95;          // kalau baru satu produk punya foto referensi (tanpa pembanding)
  var JEDA_FRAME = 220;            // ms antar frame saat scan live
  var DIM = 136;                   // panjang vektor ciri: 16 (warna) + 48 (tata letak warna) + 72 (arah tepi)

  function ctx() { return window.KasirCtx; }
  function $(s, r) { return (r || document).querySelector(s); }

  /* ================= Ciri gambar ================= */

  function rgbKeHsv(r, g, b) {
    var mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn, h = 0;
    if (d > 0) {
      if (mx === r) h = ((g - b) / d + 6) % 6;
      else if (mx === g) h = (b - r) / d + 2;
      else h = (r - g) / d + 4;
    }
    return [h / 6, mx === 0 ? 0 : d / mx, mx / 255];
  }

  function normalL2(v) {
    var s = 0, i;
    for (i = 0; i < v.length; i++) s += v[i] * v[i];
    s = Math.sqrt(s) || 1;
    return v.map(function (x) { return x / s; });
  }

  // Ciri = histogram warna + tata letak warna 4x4 + arah tepi 3x3 (bentuk/tulisan kasar pada kemasan).
  function ciriDariPiksel(px, w, h) {
    var warna = new Array(16).fill(0), petak = new Array(48).fill(0), cacah = new Array(16).fill(0);
    var abu = new Float32Array(w * h), i, x, y, n = 0, luma = 0;
    for (y = 0; y < h; y++) {
      for (x = 0; x < w; x++) {
        i = (y * w + x) * 4;
        var r = px[i], g = px[i + 1], b = px[i + 2], hsv = rgbKeHsv(r, g, b);
        abu[y * w + x] = 0.299 * r + 0.587 * g + 0.114 * b;
        luma += abu[y * w + x]; n++;
        if (hsv[1] > 0.18 && hsv[2] > 0.15) warna[Math.min(11, Math.floor(hsv[0] * 12))]++;
        else warna[12 + Math.min(3, Math.floor(hsv[2] * 4))]++;
        var p = Math.min(3, Math.floor(y * 4 / h)) * 4 + Math.min(3, Math.floor(x * 4 / w));
        petak[p * 3] += r; petak[p * 3 + 1] += g; petak[p * 3 + 2] += b; cacah[p]++;
      }
    }
    luma = luma / n || 1;
    for (i = 0; i < 16; i++) for (var c = 0; c < 3; c++) petak[i * 3 + c] = petak[i * 3 + c] / (cacah[i] || 1) / luma;  // kebal terang-gelapnya foto
    var hist = warna.map(function (v) { return Math.sqrt(v / n); });

    var arah = new Array(72).fill(0);
    for (y = 1; y < h - 1; y++) {
      for (x = 1; x < w - 1; x++) {
        var gx = abu[y * w + x + 1] - abu[y * w + x - 1], gy = abu[(y + 1) * w + x] - abu[(y - 1) * w + x];
        var mag = Math.sqrt(gx * gx + gy * gy);
        if (mag < 4) continue;
        var sudut = (Math.atan2(gy, gx) + Math.PI) % Math.PI, bin = Math.min(7, Math.floor(sudut / Math.PI * 8));
        arah[(Math.min(2, Math.floor(y * 3 / h)) * 3 + Math.min(2, Math.floor(x * 3 / w))) * 8 + bin] += mag;
      }
    }
    var tiga = [normalL2(hist), normalL2(petak), normalL2(arah)];
    var bobot = [Math.sqrt(0.3), Math.sqrt(0.4), Math.sqrt(0.3)];
    var hasil = [];
    tiga.forEach(function (blok, k) { blok.forEach(function (v) { hasil.push(Math.round(v * bobot[k] * 1000) / 1000); }); });
    return hasil;
  }

  function valid(v) { return Array.isArray(v) && v.length === DIM; }

  /* ================= Pencocokan ================= */

  var cacheRef = { tanda: '', mu: null, pusat: null, produk: 0 };

  // Ciri acuan produk = ciri dari foto produk + ciri hasil latihan kamera.
  function refsProduk(p) { return (p.fitur || []).concat(p.latihFitur || []).filter(valid); }
  function ambang() {
    var K = ctx(), d = K && K.data && K.data().pengaturan, n = d && +d.ambangScan;
    return Math.max(50, Math.min(95, n > 0 ? n : AMBANG_BAWAAN)) / 100;
  }

  function siapkanRef(produk) {
    var tanda = produk.map(function (p) { return p.id + ':' + (p.fitur ? p.fitur.length : 0) + ':' + (p.latihFitur ? p.latihFitur.length : 0); }).join('|');
    if (cacheRef.tanda === tanda) return cacheRef;
    var semua = [], adaRef = 0, i, k;
    produk.forEach(function (p) {
      var ada = refsProduk(p);
      if (ada.length) adaRef++;
      semua = semua.concat(ada);
    });
    var mu = new Array(DIM).fill(0);
    semua.forEach(function (v) { for (k = 0; k < DIM; k++) mu[k] += v[k] / semua.length; });
    var pusat = adaRef >= 2;   // dengan >= 2 produk, kurangi rata-rata supaya yang dibandingkan hanya BEDANYA
    var peta = {};
    produk.forEach(function (p) {
      var ada = refsProduk(p);
      if (ada.length) peta[p.id] = ada.map(function (v) { return pusat ? normalL2(v.map(function (x, j) { return x - mu[j]; })) : v; });
    });
    cacheRef = { tanda: tanda, mu: mu, pusat: pusat, produk: adaRef, peta: peta };
    return cacheRef;
  }

  function dot(a, b) { var s = 0; for (var i = 0; i < a.length; i++) s += a[i] * b[i]; return s; }

  // Mengembalikan daftar { p, skor } terurut dari yang paling mirip; hanya produk yang punya foto referensi.
  function peringkat(ciriFoto, produk) {
    var R = siapkanRef(produk), hasil = [];
    var qs = ciriFoto.filter(valid).map(function (v) { return R.pusat ? normalL2(v.map(function (x, j) { return x - R.mu[j]; })) : v; });
    if (!qs.length) return hasil;
    produk.forEach(function (p) {
      var refs = R.peta[p.id];
      if (!refs) return;
      var skor = -1;
      refs.forEach(function (rf) { qs.forEach(function (q) { var s = dot(q, rf); if (s > skor) skor = s; }); });
      hasil.push({ p: p, skor: skor });
    });
    return hasil.sort(function (a, b) { return b.skor - a.skor; });
  }

  function lolos(atas, kedua) {
    if (!atas) return false;
    if (cacheRef.pusat) return atas.skor >= ambang() && (!kedua || atas.skor - kedua.skor >= SELISIH);
    return atas.skor >= AMBANG_SATU;
  }

  function persen(skor) { return Math.max(0, Math.min(100, Math.round(skor * 100))); }

  /* ================= Ambil ciri dari foto / kamera ================= */

  function muatGambar(sumber) {
    return new Promise(function (ok, gagal) {
      var im = new Image();
      im.onload = function () { ok(im); };
      im.onerror = function () { gagal(new Error('Foto tidak bisa dibaca')); };
      im.src = sumber;
    });
  }

  function ciriDariSumber(sumber, sw, sh, sx0, sy0, sisaAwal, skalaList) {
    var hasil = [], c = document.createElement('canvas');
    c.width = c.height = UKURAN;
    var g = c.getContext('2d', { willReadFrequently: true });
    skalaList.forEach(function (skala) {
      var s = sisaAwal * skala;
      g.fillStyle = '#000'; g.fillRect(0, 0, UKURAN, UKURAN);
      g.drawImage(sumber, sx0 + (sisaAwal - s) / 2, sy0 + (sisaAwal - s) / 2, s, s, 0, 0, UKURAN, UKURAN);
      hasil.push(ciriDariPiksel(g.getImageData(0, 0, UKURAN, UKURAN).data, UKURAN, UKURAN));
    });
    return hasil;
  }

  // Foto referensi: kotak tengah penuh, zoom 80% dan zoom 64%, supaya jarak foto tidak terlalu menentukan.
  function ciriDariGambar(im) {
    var iw = im.naturalWidth || im.width, ih = im.naturalHeight || im.height, sisi = Math.min(iw, ih);
    return ciriDariSumber(im, iw, ih, (iw - sisi) / 2, (ih - sisi) / 2, sisi, SKALA_REF);
  }

  function ciriDariBerkas(file) {
    var url = URL.createObjectURL(file);
    return muatGambar(url).then(function (im) { URL.revokeObjectURL(url); return ciriDariGambar(im); },
      function (e) { URL.revokeObjectURL(url); throw e; });
  }

  function ciriDariUrl(url) { return muatGambar(url).then(ciriDariGambar); }

  // Hitung ulang ciri lama (rumus versi sebelumnya) dari foto produk yang tersimpan. Data pengguna tidak dihapus.
  function migrasi() {
    var K = ctx(), D = K.data(), rantai = Promise.resolve(), ubah = false;
    D.produk.forEach(function (p) {
      var kosong = !(p.fitur && p.fitur.length) && !!p.foto;   // punya foto tapi belum punya ciri
      var lama = (p.fitur || []).some(function (v) { return !valid(v); });
      if (!lama && !kosong) return;
      p.fitur = []; ubah = true;
      if (p.foto) rantai = rantai.then(function () {
        return ciriDariUrl(p.foto).then(function (c) { p.fitur = c; }, function () {});
      });
    });
    if (ubah) rantai.then(function () { K.simpan(); });
    return rantai;
  }

  // Belajar dari koreksi: bingkai yang tadi gagal dikenali ditambahkan sebagai referensi produk yang dipilih kasir.
  function belajar(p, ciri) {
    var K = ctx(), dasar = (p.fitur || []).slice(0, SKALA_REF.length), tambahan = (p.fitur || []).slice(SKALA_REF.length);
    ciri.forEach(function (v) { if (valid(v)) tambahan.push(v); });
    p.fitur = dasar.concat(tambahan.slice(-(MAKS_REFERENSI - SKALA_REF.length)));
    K.simpan();
  }

  /* ================= Scan manual lewat foto (cadangan kalau kamera tidak bisa dipakai) ================= */

  function kartuHasil(r, n) {
    var K = ctx(), p = r.p;
    var sisa = p.stok - K.stokTerpakai(p.id);
    var thumb = p.foto ? '<img src="' + K.esc(p.foto) + '" alt="">' : '<span>' + K.esc(p.nama.slice(0, 2).toUpperCase()) + '</span>';
    return '<button type="button" class="hasil-scan' + (n === 0 ? ' terbaik' : '') + '" data-id="' + p.id + '"' + (sisa <= 0 ? ' disabled' : '') + '>' +
      '<span class="scan-thumb">' + thumb + '</span>' +
      '<span class="scan-teks"><b>' + K.esc(p.nama) + '</b><span class="redup kecil">' + (n === 0 ? 'Paling mirip' : 'Mirip') + ' · ' + persen(r.skor) + '%' + (sisa <= 0 ? ' · stok habis' : '') + '</span></span>' +
      '<span class="scan-skor" aria-hidden="true"><i style="width:' + persen(r.skor) + '%"></i></span></button>';
  }

  function scanFoto(kembali) {
    var K = ctx(), D = K.data();
    var adaRef = D.produk.some(function (p) { return refsProduk(p).length > 0; });
    var dlgScan = K.dialog('<h3>Scan produk lewat foto</h3>' +
      '<p class="redup kecil">Foto produk di depan latar polos dengan cahaya cukup. Aplikasi mencocokkan dengan foto referensi yang sudah didaftarkan di menu Produk.</p>' +
      (adaRef ? '' : '<p class="peringatan-scan">Belum ada foto referensi. Buka Produk, ubah produk, lalu tambahkan foto untuk scan.</p>') +
      '<label class="tombol utama besar">Ambil foto<input type="file" id="fScanFoto" accept="image/*" capture="environment" hidden></label>' +
      '<div id="hasilScan" class="hasil-scan-daftar" aria-live="polite"></div>' +
      '<div class="dlg-aksi"><button class="tombol" value="batal">Tutup</button></div>', function (f) {
      $('#fScanFoto', f).onchange = function () {
        var fl = this.files[0], out = $('#hasilScan', f);
        if (!fl) return;
        out.innerHTML = '<p class="redup kecil">Mencocokkan foto…</p>';
        ciriDariBerkas(fl).then(function (ciri) {
          var urut = peringkat(ciri, K.data().produk).slice(0, 3);
          if (!urut.length) { out.innerHTML = '<p class="peringatan-scan">Tidak ada produk dengan foto referensi.</p>'; return; }
          out.innerHTML = urut.map(kartuHasil).join('') +
            (!lolos(urut[0], urut[1]) ? '<p class="redup kecil">Belum yakin. Coba foto ulang dari jarak dan sudut yang mirip foto referensi, atau pilih produk yang benar dari daftar.</p>' : '');
          Array.prototype.forEach.call(out.querySelectorAll('.hasil-scan'), function (b) {
            b.onclick = function () {
              var p = K.data().produk.find(function (x) { return x.id === b.dataset.id; });
              if (p) belajar(p, ciri);
              K.tutupDialog(); if (p) K.pilihVarian(p);
            };
          });
        }).catch(function (e) { out.innerHTML = '<p class="peringatan-scan">' + K.esc(e.message) + '</p>'; });
        this.value = '';
      };
    });
    // dari layar scan live: apa pun yang dipilih/ditutup, kembali otomatis ke kamera
    if (kembali) dlgScan.addEventListener('close', function h() { dlgScan.removeEventListener('close', h); scanLive(); });
  }

  /* ================= Scan live: tanpa latih. Tahan produk -> hitung mundur 3 detik -> 1 kali potret (atau tombol Potret manual) ================= */

  var terakhir = [];               // hasil gabungan scan terakhir (untuk pengujian)
  var FOTO_SCAN = 1;               // v1.2.0: cukup 1 kali potret per produk (v1.1.0: 3)
  var T_GANTI = 0.06;              // selisih pola terhadap foto produk sebelumnya yang dianggap produk berbeda
  var T_GANTI_W = 0.10;            // selisih warna rata-rata yang dianggap produk berbeda
  var DETIK_HITUNG = 3;            // hitung mundur sebelum tiap foto
  var SUARA_MIN = 1;               // minimal berapa foto yang harus menunjuk produk yang sama (dengan 1 foto: 1)

  function bunyi() {
    try {
      var A = window.AudioContext || window.webkitAudioContext; if (!A) return;
      var a = new A(), o = a.createOscillator(), g = a.createGain();
      o.frequency.value = 880; g.gain.value = 0.08; o.connect(g); g.connect(a.destination);
      o.start(); setTimeout(function () { o.stop(); a.close(); }, 90);
    } catch (e) {}
  }

  // Gabungkan hasil 3 foto. "4 gambar yang sama": foto produk terdaftar + 3 foto scan.
  //  ref   = rata-rata kemiripan 3 foto scan ke foto produk terdaftar (3 pasangan)
  //  kons  = rata-rata kemiripan 3 foto scan satu sama lain (3 pasangan)
  //  skor  = rata-rata keenam pasangan = (ref + kons) / 2  -> persen yang ditampilkan (kalau ada >= 2 produk terdaftar)
  //  suara = berapa dari 3 foto yang menunjuk produk itu sebagai yang paling mirip
  function gabungFoto(daftarCiri, produk) {
    var agg = {}, suara = {}, urut = [];
    daftarCiri.forEach(function (ciri) {
      var r = peringkat(ciri, produk);
      if (r[0]) suara[r[0].p.id] = (suara[r[0].p.id] || 0) + 1;
      r.forEach(function (x) {
        var a = agg[x.p.id] || (agg[x.p.id] = { p: x.p, jml: 0, n: 0 });
        a.jml += x.skor; a.n++;
      });
    });
    var u = daftarCiri.map(function (c) { var v = c[0]; return cacheRef.pusat ? normalL2(v.map(function (x, j) { return x - cacheRef.mu[j]; })) : v; });
    var jml = 0, n = 0, a, b;
    for (a = 0; a < u.length; a++) for (b = a + 1; b < u.length; b++) { jml += dot(u[a], u[b]); n++; }
    var kons = n ? jml / n : 1;
    Object.keys(agg).forEach(function (id) {
      var ref = agg[id].jml / agg[id].n;
      urut.push({ p: agg[id].p, ref: ref, kons: kons, skor: (cacheRef.pusat && u.length >= 2) ? (ref + kons) / 2 : ref, suara: suara[id] || 0 });   // 1 foto: tidak ada pasangan antar-foto, skor = kemiripan ke foto terdaftar
    });
    return urut.sort(function (x, y) { return y.ref - x.ref; });
  }

  // Yakin kalau: minimal 2 dari 3 foto menunjuk produk yang sama, kemiripan ke-4 gambar mencapai batas (bawaan 80%),
  // foto scan memang mirip foto terdaftar (bukan cuma mirip satu sama lain), dan produk kedua jauh di bawahnya.
  function yakin(atas, kedua) {
    if (!atas || atas.suara < SUARA_MIN) return false;
    if (!cacheRef.pusat) return atas.ref >= AMBANG_SATU;   // baru satu produk yang punya foto: tanpa pembanding, aturannya lebih ketat
    return atas.skor >= ambang() && atas.ref >= ambang() - 0.2 && (!kedua || atas.ref - kedua.ref >= SELISIH);
  }

  // Pilih kamera belakang UTAMA (1x), bukan ultra-lebar 0.5x: ambil kamera belakang dengan nomor terkecil
  // dan buang yang labelnya menyebut ultra/wide/macro/depth/tele.
  function urutKamera(label) {
    var m = /(?:camera2?|kamera)\s*(\d+)/i.exec(label || '') || /(\d+)/.exec(label || '');
    return m ? +m[1] : 99;
  }
  function kameraUtama(list) {
    var belakang = list.filter(function (d) { return d.kind === 'videoinput' && d.deviceId && /back|rear|environment|belakang/i.test(d.label); });
    if (!belakang.length) return '';
    var biasa = belakang.filter(function (d) { return !/ultra|wide|0[.,]5|lebar|macro|depth|tele/i.test(d.label); });
    var pakai = (biasa.length ? biasa : belakang).slice().sort(function (a, b) { return urutKamera(a.label) - urutKamera(b.label); });
    return pakai[0].deviceId;
  }
  function bukaKamera() {
    var dasar = { width: { ideal: 1280 }, height: { ideal: 720 } };
    function minta(v) { return navigator.mediaDevices.getUserMedia({ video: v, audio: false }); }
    function cadangan() { return minta(Object.assign({ facingMode: { ideal: 'environment' } }, dasar)); }
    return cadangan().then(function (s) {
      if (!navigator.mediaDevices.enumerateDevices) return s;
      return navigator.mediaDevices.enumerateDevices().then(function (list) {   // setelah izin diberi, nama kamera baru terbaca
        var aktif = ''; try { aktif = s.getVideoTracks()[0].getSettings().deviceId || ''; } catch (e) {}
        var pilih = kameraUtama(list);
        if (!pilih || pilih === aktif) return s;
        s.getTracks().forEach(function (t) { t.stop(); });
        return minta(Object.assign({ deviceId: { exact: pilih } }, dasar)).catch(cadangan);
      }, function () { return s; });
    });
  }

  function scanLive() {
    var K = ctx();
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) { K.toast('Kamera live tidak didukung, pakai scan foto'); return scanFoto(false); }
    if (!K.data().produk.length) return K.toast('Belum ada produk. Tambah produk dulu di menu Produk.');

    var el = document.createElement('div');
    el.className = 'scan-live'; el.setAttribute('role', 'dialog'); el.setAttribute('aria-label', 'Scan produk');
    el.innerHTML = '<video playsinline muted autoplay></video>' +
      '<div class="sl-kotak" aria-hidden="true"><i></i><i></i><i></i><i></i></div>' +
      '<div class="sl-hitung" id="slHitung" aria-hidden="true" hidden><b id="slAngka"></b></div>' +
      '<div class="sl-atas"><button type="button" class="sl-tombol" id="slTutup" aria-label="Tutup scan">&times;</button>' +
      '<div class="sl-status" id="slStatus" aria-live="polite">Menyalakan kamera…</div>' +
      '<button type="button" class="sl-tombol" id="slSenter" aria-label="Flash" aria-pressed="false" hidden>' +
      '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M13 2 4 14h6l-1 8 9-12h-6z"/></svg></button></div>' +
      '<div class="sl-bawah"><div class="sl-kandidat" id="slKandidat"></div><div class="sl-strip" id="slStrip"></div>' +
      '<div class="sl-aksi"><button type="button" class="sl-selesai" id="slSelesai">Selesai</button></div>' +
      '<div class="sl-opsi"><button type="button" class="sl-teks" id="slPotret">Potret manual</button>' +
      '<button type="button" class="sl-teks" id="slPilih">Pilih produk</button></div></div>' +
      '<div class="sl-pilih" id="slPanel" role="dialog" aria-label="Pilih produk" hidden>' +
      '<div class="sl-pilih-kepala"><b>Pilih produk</b><button type="button" class="sl-tombol" id="slPilihTutup" aria-label="Tutup daftar">&times;</button></div>' +
      '<div class="sl-pilih-daftar" id="slPilihDaftar"></div></div>';
    document.body.appendChild(el);

    var video = $('video', el), status = $('#slStatus', el), kand = $('#slKandidat', el), strip = $('#slStrip', el);
    var boxHitung = $('#slHitung', el), angka = $('#slAngka', el);
    var panel = $('#slPanel', el), daftarPilih = $('#slPilihDaftar', el), btnSenter = $('#slSenter', el);
    var stream = null, trek = null, tutup = false, timer = null, adaSenter = false, panelBuka = false;
    var fase = 'tunggu', hasil = [], hitungMulai = 0, hilang = 0, kosongN = 0, stabil = 0, ciriGagal = null;
    var latar = null, latarRgb = null, tPrev = null, tScan = null, kalibrasiSampai = Date.now() + 1500, diamSejak = 0;
    var kecil = document.createElement('canvas'); kecil.width = kecil.height = 16;

    function selesai() {
      tutup = true; clearTimeout(timer);
      if (stream) stream.getTracks().forEach(function (t) { t.stop(); });   // senter ikut mati bersama kamera
      document.removeEventListener('keydown', tombol);
      el.remove();
    }
    function tombol(e) {
      if (e.key !== 'Escape' || $('#dlg').open) return;
      if (panelBuka) tutupPanel(); else selesai();
    }
    document.addEventListener('keydown', tombol);
    $('#slTutup', el).onclick = selesai; $('#slSelesai', el).onclick = selesai;

    function pengaturan() {
      var D = K.data();
      if (!D.pengaturan) D.pengaturan = { ambangScan: AMBANG_BAWAAN, senterScan: true };
      return D.pengaturan;
    }

    /* ---- Flash: nyala otomatis, bisa dimatikan ---- */
    function senter(nyala) {
      if (!trek) return Promise.resolve(false);
      return trek.applyConstraints({ advanced: [{ torch: !!nyala }] }).then(function () { return true; }, function () { return false; });
    }
    function tampilSenter() {
      var on = pengaturan().senterScan !== false;
      btnSenter.classList.toggle('aktif', on); btnSenter.setAttribute('aria-pressed', on);
      btnSenter.setAttribute('aria-label', on ? 'Flash nyala, ketuk untuk mematikan' : 'Flash mati, ketuk untuk menyalakan');
    }
    btnSenter.onclick = function () {
      var d = pengaturan(), baru = d.senterScan === false;   // dibalik
      senter(baru).then(function (ok) {
        if (!ok) { K.toast('Flash tidak bisa diubah'); return; }
        d.senterScan = baru; K.simpan(); tampilSenter(); kalibrasiSampai = Date.now() + 1200;   // terang berubah: hitung ulang latar kosong
        K.toast(baru ? 'Flash dinyalakan' : 'Flash dimatikan');
      });
    };

    /* ---- Ukuran kotak panduan pada piksel asli video ---- */
    function sisiAsli() {
      var vw = video.videoWidth, vh = video.videoHeight, k = Math.max(el.clientWidth / vw, el.clientHeight / vh);
      return Math.min(el.clientWidth, el.clientHeight) * 0.7 / k;
    }
    function tangkap(skalaList) {
      var vw = video.videoWidth, vh = video.videoHeight;
      if (!vw || !vh) return null;
      var sisi = sisiAsli();
      return ciriDariSumber(video, vw, vh, (vw - sisi) / 2, (vh - sisi) / 2, sisi, skalaList);
    }
    // Gambar 16x16 abu-abu (dikurangi rata-rata terang) untuk mendeteksi ada/tidaknya benda dan apakah sudah diam.
    function tipis() {
      var vw = video.videoWidth, vh = video.videoHeight; if (!vw || !vh) return null;
      var sisi = sisiAsli(), g = kecil.getContext('2d', { willReadFrequently: true });
      g.drawImage(video, (vw - sisi) / 2, (vh - sisi) / 2, sisi, sisi, 0, 0, 16, 16);
      var d = g.getImageData(0, 0, 16, 16).data, o = new Float32Array(256), m = 0, rr = 0, gg = 0, bb = 0, i;
      for (i = 0; i < 256; i++) { o[i] = (0.299 * d[i * 4] + 0.587 * d[i * 4 + 1] + 0.114 * d[i * 4 + 2]) / 255; m += o[i]; rr += d[i * 4]; gg += d[i * 4 + 1]; bb += d[i * 4 + 2]; }
      m /= 256; for (i = 0; i < 256; i++) o[i] -= m;
      o.rgb = [rr / 256 / 255, gg / 256 / 255, bb / 256 / 255];   // warna rata-rata: benda polos satu warna tidak punya pola, tapi warnanya beda dari latar
      return o;
    }
    function selisihPiksel(a, b) { var s = 0; for (var i = 0; i < 256; i++) s += Math.abs(a[i] - b[i]); return s / 256; }
    function bedaWarna(a, b) { return Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1]), Math.abs(a[2] - b[2])); }

    function umpan() {   // getar + bunyi + kilat hijau (produk berhasil masuk)
      el.classList.add('berhasil'); setTimeout(function () { el.classList.remove('berhasil'); }, 350);
      if (navigator.vibrate) navigator.vibrate(50);
      bunyi();
    }
    function kilatFoto() {   // kilat putih singkat tiap foto diambil
      el.classList.add('jepret'); setTimeout(function () { el.classList.remove('jepret'); }, 160);
      if (navigator.vibrate) navigator.vibrate(25);
    }

    /* ---- Keranjang: ubin produk dengan tombol - dan + ---- */
    var sigStrip = '';
    function gambarStrip() {
      var r = K.keranjangRingkas(), sig = r.map(function (x) { return x.pid + ':' + x.qty; }).join('|');
      if (sig === sigStrip) return; sigStrip = sig;
      strip.innerHTML = r.map(function (x) {
        var p = K.data().produk.find(function (y) { return y.id === x.pid; }); if (!p) return '';
        return '<div class="sl-tile" data-id="' + x.pid + '"><div class="sl-foto" title="' + K.esc(p.nama) + '">' +
          (p.foto ? '<img src="' + K.esc(p.foto) + '" alt="' + K.esc(p.nama) + '">' : '<span>' + K.esc(p.nama.slice(0, 2).toUpperCase()) + '</span>') +
          '<b>' + x.qty + '</b></div>' +
          '<div class="sl-qty"><button type="button" data-d="-1" aria-label="Kurangi ' + K.esc(p.nama) + '">&minus;</button>' +
          '<button type="button" data-d="1" aria-label="Tambah ' + K.esc(p.nama) + '">+</button></div></div>';
      }).join('');
    }
    function tambah(p) {
      var sisa = p.stok - K.stokTerpakai(p.id);
      if (sisa <= 0) { K.toast('Stok ' + p.nama + ' habis'); return; }
      K.pilihVarian(p); gambarStrip();
      if (p.varian.length === 1) K.toast(p.nama + ' ditambahkan');
      umpan();
    }
    strip.onclick = function (e) {
      var b = e.target.closest('[data-d]'); if (!b) return;
      var t = b.closest('.sl-tile'), p = t && K.data().produk.find(function (y) { return y.id === t.dataset.id; });
      if (!p) return;
      K.ubahQty(p, +b.dataset.d); gambarStrip();
    };

    // Pilihan manual setelah scan belum yakin: foto tadi jadi bahan belajar produk yang dipilih kasir.
    function pilihManual(p) {
      if (ciriGagal) belajar(p, ciriGagal.map(function (s) { return s[0]; }));
      ciriGagal = null; kand.innerHTML = ''; el.classList.remove('kenal');
      tambah(p);
    }
    kand.onclick = function (e) {
      var b = e.target.closest('[data-id]'); if (!b) return;
      var p = K.data().produk.find(function (x) { return x.id === b.dataset.id; });
      if (p) pilihManual(p);
    };

    /* ---- Tombol "Pilih produk": daftar produk untuk dipilih manual, kamera tetap menyala ---- */
    function bukaPanel() {
      daftarPilih.innerHTML = K.data().produk.map(function (p) {
        var sisa = p.stok - K.stokTerpakai(p.id);
        return '<button type="button" data-id="' + p.id + '"' + (sisa <= 0 ? ' disabled' : '') + '>' +
          '<span class="sl-mini">' + (p.foto ? '<img src="' + K.esc(p.foto) + '" alt="">' : '<span>' + K.esc(p.nama.slice(0, 2).toUpperCase()) + '</span>') + '</span>' +
          '<span class="sl-pilih-teks"><b>' + K.esc(p.nama) + '</b><span class="kecil">' + (sisa <= 0 ? 'Stok habis' : 'Stok ' + sisa) + '</span></span></button>';
      }).join('');
      panelBuka = true; panel.hidden = false;
      if (fase === 'hitung') batalHitung();
    }
    function tutupPanel() { panelBuka = false; panel.hidden = true; }
    $('#slPilih', el).onclick = bukaPanel;
    $('#slPilihTutup', el).onclick = tutupPanel;
    daftarPilih.onclick = function (e) {
      var b = e.target.closest('[data-id]'); if (!b || b.disabled) return;
      var p = K.data().produk.find(function (x) { return x.id === b.dataset.id; });
      if (!p) return;
      tutupPanel(); pilihManual(p);
    };

    /* ---- Hitung mundur 3 detik lalu 1 kali potret ---- */
    function tampilHitung(sisa) {
      boxHitung.hidden = false;
      if (angka.textContent !== String(sisa)) {
        angka.textContent = sisa; angka.classList.remove('ping'); void angka.offsetWidth; angka.classList.add('ping');
      }
      status.textContent = 'Tahan produk · dipotret dalam ' + sisa + ' dtk';
    }
    function sembunyiHitung() { boxHitung.hidden = true; angka.textContent = ''; }
    function mulaiHitung(now) {
      fase = 'hitung'; hasil = []; hitungMulai = now; hilang = 0;
      kand.innerHTML = ''; ciriGagal = null; el.classList.remove('kenal');
      tampilHitung(DETIK_HITUNG);
    }
    function batalHitung(pesan) {
      hasil = []; fase = 'tunggu'; stabil = 0; sembunyiHitung();
      if (pesan) status.textContent = pesan;
    }
    function jepret() {
      var vec = tangkap(SKALA_REF); if (!vec) return;
      hasil.push(vec); kilatFoto();
      if (hasil.length >= FOTO_SCAN) return proses();
      hitungMulai = Date.now(); angka.textContent = ''; tampilHitung(DETIK_HITUNG);   // kalau FOTO_SCAN > 1: hitung mundur lagi untuk foto berikutnya
    }

    // Potret manual: langsung memotret dari kamera di halaman scan ini (kamera web, bukan kamera bawaan HP), tanpa hitung mundur.
    function potretManual() {
      if ($('#dlg').open || panelBuka) return;
      if (!refsAda()) { K.toast('Belum ada foto produk. Pakai Pilih produk, atau tambah foto di menu Produk'); return; }
      var vec = tangkap(SKALA_REF);
      if (!vec) { K.toast('Kamera belum siap, coba lagi'); return; }
      hasil = [vec]; kilatFoto(); proses();
    }
    $('#slPotret', el).onclick = potretManual;

    // Foto sudah ada: cocokkan dengan foto produk terdaftar.
    function proses() {
      var sets = hasil.slice(); hasil = []; sembunyiHitung();
      var urut = gabungFoto(sets, K.data().produk), atas = urut[0], kedua = urut[1];
      terakhir = urut;
      fase = 'angkat'; kosongN = 0; diamSejak = 0; tScan = tPrev;   // tScan: bingkai saat dipotret, untuk mengenali produk berikutnya
      if (yakin(atas, kedua)) {
        ciriGagal = null; kand.innerHTML = ''; el.classList.add('kenal');
        status.textContent = atas.p.nama + ' · ' + persen(atas.skor) + '%';
        tambah(atas.p);
      } else {
        ciriGagal = sets; el.classList.remove('kenal');
        status.textContent = 'Belum yakin. Angkat lalu scan ulang, atau pakai Pilih produk';
        kand.innerHTML = urut.slice(0, 2).filter(function (r) { return r.ref > 0.25; }).map(function (r) {
          return '<button type="button" data-id="' + r.p.id + '">' + K.esc(r.p.nama) + '?</button>';
        }).join('');
      }
    }

    /* ---- Putaran utama ---- */
    function tick() {
      if (tutup) return;
      timer = setTimeout(tick, JEDA_FRAME);
      try { langkah(); } catch (e) { if (window.console) console.error(e); }   // satu frame yang error tidak boleh menghentikan scan
    }
    function langkah() {
      if (video.readyState < 2) return;
      if ($('#dlg').open || panelBuka) { if (fase === 'hitung') batalHitung(); return; }
      var now = Date.now(), t = tipis(); if (!t) return;
      gambarStrip();
      if (!latar || now < kalibrasiSampai) { latar = new Float32Array(t); latarRgb = t.rgb.slice(); }
      var adaFisik = selisihPiksel(t, latar) > T_ADA || bedaWarna(t.rgb, latarRgb) > T_WARNA;
      var diam = tPrev ? (selisihPiksel(t, tPrev) < T_DIAM && bedaWarna(t.rgb, tPrev.rgb) < 0.03) : false; tPrev = t;
      stabil = diam ? stabil + 1 : 0;
      if (!adaFisik) { for (var i = 0; i < 256; i++) latar[i] = latar[i] * 0.85 + t[i] * 0.15; for (i = 0; i < 3; i++) latarRgb[i] = latarRgb[i] * 0.85 + t.rgb[i] * 0.15; diamSejak = 0; }   // latar kosong ikut menyesuaikan cahaya
      else if (diam) diamSejak = diamSejak || now; else diamSejak = 0;

      if (now < kalibrasiSampai) { status.textContent = 'Kosongkan area kamera…'; return; }

      if (fase === 'hitung') {
        if (!adaFisik) { if (++hilang >= 5) return batalHitung('Produk terangkat. Taruh lagi untuk mulai ulang'); } else hilang = 0;
        var lewat = now - hitungMulai;
        if (lewat >= DETIK_HITUNG * 1000) { if (adaFisik) jepret(); else batalHitung('Produk tidak terlihat'); return; }
        tampilHitung(DETIK_HITUNG - Math.floor(lewat / 1000));
        return;
      }

      if (fase === 'angkat') {   // supaya tidak ter-scan dua kali: tunggu produk diangkat, ATAU diganti produk lain langsung
        var diganti = adaFisik && stabil >= 3 && tScan && (selisihPiksel(t, tScan) > T_GANTI || bedaWarna(t.rgb, tScan.rgb) > T_GANTI_W);
        if (diganti) { fase = 'tunggu'; stabil = 0; kosongN = 0; }   // produk baru sudah ditaruh dan diam: lanjut ke hitung mundur
        else if (!adaFisik) { if (++kosongN >= 3) { fase = 'tunggu'; stabil = 0; kosongN = 0; status.textContent = 'Arahkan produk ke dalam kotak'; } } else kosongN = 0;
        if (fase === 'angkat' && adaFisik && diamSejak && now - diamSejak > 10000) { latar = new Float32Array(t); latarRgb = t.rgb.slice(); diamSejak = 0; fase = 'tunggu'; stabil = 0; }   // latar berubah permanen
      } else {   // fase 'tunggu'
        if (!refsAda()) status.textContent = 'Belum ada foto produk. Pakai Pilih produk, atau tambah foto di menu Produk';
        else if (adaFisik && stabil >= 3) { mulaiHitung(now); return; }
        else status.textContent = adaFisik ? 'Tahan produk dengan tenang…' : 'Arahkan produk ke dalam kotak';
      }
    }
    function refsAda() { return K.data().produk.some(function (p) { return refsProduk(p).length > 0; }); }

    bukaKamera()
      .then(function (s) {
        if (tutup) { s.getTracks().forEach(function (t) { t.stop(); }); return; }
        stream = s; video.srcObject = s; trek = s.getVideoTracks()[0];
        var kap = trek && trek.getCapabilities ? trek.getCapabilities() : {};
        // Kalau kamera yang terbuka ternyata punya zoom di bawah 1x (0.5x), paksa ke 1x.
        if (kap.zoom && typeof kap.zoom.min === 'number' && kap.zoom.min < 1) trek.applyConstraints({ advanced: [{ zoom: 1 }] }).catch(function () {});
        adaSenter = !!kap.torch;
        status.textContent = 'Arahkan produk ke dalam kotak';
        var mulai = function () {
          if (tutup) return;
          if (adaSenter) {
            btnSenter.hidden = false; tampilSenter();
            if (pengaturan().senterScan !== false) senter(true).then(function () { kalibrasiSampai = Date.now() + 1200; });   // flash nyala otomatis
          }
          tick();
        };
        video.play().then(mulai, mulai);
      })
      .catch(function (e) {
        selesai();
        K.toast(e && e.name === 'NotAllowedError' ? 'Izin kamera ditolak. Aktifkan izin kamera, atau pakai scan foto.' : 'Kamera tidak bisa dipakai, pakai scan foto');
        scanFoto(false);
      });
  }

  /* ================= Kalkulator zakat (berdiri sendiri) ================= */

  var KUNCI_ZAKAT = 'kasir-zakat';
  var NISAB_EMAS_GRAM = 85, TARIF = 0.025;
  var zakat = { tab: 'penghasilan', hargaEmas: 0 };

  try { var simpanan = JSON.parse(localStorage.getItem(KUNCI_ZAKAT)); if (simpanan && simpanan.hargaEmas > 0) zakat.hargaEmas = simpanan.hargaEmas; } catch (e) {}

  function angka(el) { var n = parseFloat(el && el.value); return n > 0 ? n : 0; }
  function rpz(n) { return 'Rp' + Math.round(n || 0).toLocaleString('id-ID'); }

  var TAB_ZAKAT = [
    { id: 'penghasilan', nama: 'Penghasilan' },
    { id: 'harta', nama: 'Harta & usaha' },
    { id: 'emas', nama: 'Emas' }
  ];
  var FIELD_ZAKAT = {
    penghasilan: [['gaji', 'Penghasilan per bulan (Rp)'], ['lain', 'Pendapatan lain per bulan (Rp)']],
    harta: [['kas', 'Uang tunai & tabungan (Rp)'], ['invest', 'Deposito & investasi (Rp)'], ['logam', 'Nilai emas/perak simpanan (Rp)'], ['piutang', 'Piutang yang bisa ditagih (Rp)'], ['dagang', 'Nilai stok barang dagangan (Rp)'], ['hutang', 'Hutang jatuh tempo (Rp, pengurang)']],
    emas: [['gram', 'Emas simpanan (gram)']]
  };

  function hitungZakat() {
    var nisab = zakat.hargaEmas * NISAB_EMAS_GRAM, v = {}, hasil = { nisab: nisab, ada: nisab > 0 };
    (FIELD_ZAKAT[zakat.tab] || []).forEach(function (f) { v[f[0]] = angka($('#zk-' + f[0])); });
    if (zakat.tab === 'penghasilan') {
      var total = v.gaji + v.lain;
      hasil.ukur = total; hasil.label = 'Penghasilan per bulan'; hasil.batas = nisab / 12; hasil.batasLabel = 'Nisab per bulan';
      hasil.wajib = hasil.ada && total >= hasil.batas && total > 0; hasil.zakat = hasil.wajib ? total * TARIF : 0;
      hasil.catatan = 'Dihitung bulanan dengan nisab setara 85 gram emas per tahun dibagi 12.';
    } else if (zakat.tab === 'harta') {
      var bersih = Math.max(0, v.kas + v.invest + v.logam + v.piutang + v.dagang - v.hutang);
      hasil.ukur = bersih; hasil.label = 'Harta bersih'; hasil.batas = nisab; hasil.batasLabel = 'Nisab (85 gram emas)';
      hasil.wajib = hasil.ada && bersih >= nisab && bersih > 0; hasil.zakat = hasil.wajib ? bersih * TARIF : 0;
      hasil.catatan = 'Zakat harta berlaku jika sudah dimiliki penuh selama satu tahun (haul).';
    } else {
      hasil.ukur = v.gram; hasil.label = 'Emas simpanan'; hasil.unit = ' gram'; hasil.batas = NISAB_EMAS_GRAM; hasil.batasLabel = 'Nisab emas';
      hasil.wajib = v.gram >= NISAB_EMAS_GRAM; hasil.zakatGram = hasil.wajib ? v.gram * TARIF : 0;
      hasil.zakat = hasil.zakatGram * zakat.hargaEmas; hasil.ada = true;
      hasil.catatan = 'Zakat emas berlaku jika sudah dimiliki penuh selama satu tahun (haul).';
    }
    return hasil;
  }

  function tampilHasilZakat() {
    var h = hitungZakat(), el = $('#zakatHasil');
    if (!el) return;
    var K = ctx();
    if (!h.ada) { el.innerHTML = '<p class="peringatan-scan">Isi harga emas per gram dulu agar nisab bisa dihitung.</p>'; return; }
    var ukur = h.unit ? h.ukur.toLocaleString('id-ID') + h.unit : rpz(h.ukur);
    var batas = h.unit ? h.batas + h.unit : rpz(h.batas);
    var zk = h.zakatGram != null ? h.zakatGram.toLocaleString('id-ID', { maximumFractionDigits: 3 }) + ' gram' + (zakat.hargaEmas > 0 ? ' (≈ ' + rpz(h.zakat) + ')' : '') : rpz(h.zakat);
    el.innerHTML = '<div class="zk-baris"><span>' + K.esc(h.label) + '</span><b>' + ukur + '</b></div>' +
      '<div class="zk-baris"><span>' + K.esc(h.batasLabel) + '</span><b>' + batas + '</b></div>' +
      '<div class="zk-status ' + (h.wajib ? 'wajib' : 'belum') + '">' + (h.wajib ? 'Sudah mencapai nisab' : 'Belum mencapai nisab') + '</div>' +
      '<div class="zk-total"><span>Zakat yang dikeluarkan (2,5%)</span><b>' + (h.wajib ? zk : 'Rp0') + '</b></div>' +
      '<p class="redup kecil">' + K.esc(h.catatan) + ' Hasil ini perkiraan; untuk kepastian tanyakan ke lembaga zakat resmi (misalnya BAZNAS).</p>';
  }

  function renderZakat() {
    var K = ctx(), box = $('#zakatIsi');
    if (!box) return;
    box.innerHTML = '<div class="chip-baris" role="tablist" aria-label="Jenis zakat">' + TAB_ZAKAT.map(function (t) {
      return '<button type="button" class="chip' + (t.id === zakat.tab ? ' aktif' : '') + '" role="tab" aria-selected="' + (t.id === zakat.tab) + '" data-tab="' + t.id + '">' + t.nama + '</button>';
    }).join('') + '</div>' +
      '<div class="dua-kolom">' +
      '<div class="panel form">' +
      '<label>Harga emas per gram hari ini (Rp)<input id="zk-emas" type="number" min="0" inputmode="numeric" value="' + (zakat.hargaEmas || '') + '" placeholder="Isi dari harga emas terbaru"></label>' +
      FIELD_ZAKAT[zakat.tab].map(function (f) {
        return '<label>' + f[1] + '<input id="zk-' + f[0] + '" type="number" min="0" inputmode="decimal" placeholder="0"></label>';
      }).join('') +
      '</div>' +
      '<div class="panel" id="zakatHasil" aria-live="polite"></div></div>' +
      '<p class="redup kecil">Kalkulator ini berdiri sendiri dan tidak terhubung ke data kasir atau laporan keuangan.</p>';
    Array.prototype.forEach.call(box.querySelectorAll('[data-tab]'), function (b) {
      b.onclick = function () { zakat.tab = b.dataset.tab; renderZakat(); };
    });
    Array.prototype.forEach.call(box.querySelectorAll('input'), function (i) {
      i.oninput = function () {
        if (i.id === 'zk-emas') {
          zakat.hargaEmas = angka(i);
          try { localStorage.setItem(KUNCI_ZAKAT, JSON.stringify({ hargaEmas: zakat.hargaEmas })); } catch (e) {}
        }
        tampilHasilZakat();
      };
    });
    tampilHasilZakat();
  }

  /* ================= Pemasangan ================= */

  document.addEventListener('click', function (e) {
    if (e.target.closest('#btnScan')) scanLive();
  });

  window.KasirFitur = {
    zakat: renderZakat,
    ciriDariBerkas: ciriDariBerkas,
    ciriDariUrl: ciriDariUrl,
    maksReferensi: MAKS_REFERENSI,
    perFoto: SKALA_REF.length,
    valid: valid,
    migrasi: migrasi,
    // untuk pengujian
    _ciriDariPiksel: ciriDariPiksel, _peringkat: peringkat, _gabung: gabungFoto, _terakhir: function () { return terakhir.map(function (r) { return { id: r.p.id, skor: r.skor, ref: r.ref, kons: r.kons, suara: r.suara }; }); }, _lolos: lolos, _DIM: DIM, _ambang: ambang, _hitungZakat: hitungZakat, _zakat: zakat
  };
})();
