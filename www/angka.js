/* Format angka otomatis di semua kolom angka: 1.000.000 (titik ribuan), koma untuk desimal.
   Cara kerja: input type=number diubah jadi teks, tapi properti .value tetap mengembalikan angka mentah
   ("1000000" atau "2.5"), jadi kode lain tidak perlu diubah. Berkas ini dimuat paling awal. */
(function () {
  'use strict';

  var MAKS_DIGIT = 15;
  var descValue = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');

  function mentah(tampil, desimal) {
    var s = String(tampil == null ? '' : tampil), hasil = '', koma = false, i, c;
    for (i = 0; i < s.length; i++) {
      c = s.charAt(i);
      if (c >= '0' && c <= '9') hasil += c;
      else if (desimal && c === ',' && !koma) { hasil += '.'; koma = true; }
    }
    return hasil.replace(/^0+(?=\d)/, '');
  }

  function tampil(raw) {
    if (raw === '' || raw == null) return '';
    var bagian = String(raw).split('.'), bulat = bagian[0].replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    return bagian.length > 1 ? bulat + ',' + bagian[1] : bulat;
  }

  function rapikan(angka) {  // nilai dari kode (bisa 12000, "12000", 2.5) -> string mentah
    if (angka === '' || angka == null) return '';
    var s = String(angka).replace(',', '.');
    return /^\d*\.?\d*$/.test(s) ? s : mentah(s, true);
  }

  function pasang(el) {
    if (el.dataset.angka) return;
    el.dataset.angka = '1';
    var desimal = el.getAttribute('inputmode') === 'decimal';
    var awal = el.getAttribute('value');
    el.type = 'text';
    el.setAttribute('inputmode', desimal ? 'decimal' : 'numeric');
    el.setAttribute('autocomplete', 'off');
    if (!el.getAttribute('pattern')) el.setAttribute('pattern', desimal ? '[0-9.,]*' : '[0-9.]*');

    Object.defineProperty(el, 'value', {
      configurable: true,
      get: function () { return mentah(descValue.get.call(el), desimal); },
      set: function (v) { descValue.set.call(el, tampil(rapikan(v))); }
    });
    Object.defineProperty(el, 'valueAsNumber', {
      configurable: true,
      get: function () { var n = parseFloat(el.value); return isNaN(n) ? NaN : n; }
    });

    function format() {
      var teks = descValue.get.call(el), pos = el.selectionStart == null ? teks.length : el.selectionStart;
      var sebelum = mentah(teks.slice(0, pos), desimal).length;
      var raw = mentah(teks, desimal);
      if (raw.replace('.', '').length > MAKS_DIGIT) raw = raw.slice(0, raw.length - 1);
      var baru = tampil(raw);
      if (baru === teks) return;
      descValue.set.call(el, baru);
      // kembalikan kursor ke posisi karakter yang sama
      var hitung = 0, p = 0;
      while (p < baru.length && hitung < sebelum) { if (baru.charAt(p) !== '.') hitung++; p++; }
      while (p < baru.length && baru.charAt(p) === '.') p++;
      try { el.setSelectionRange(p, p); } catch (e) {}
    }
    el.addEventListener('input', format, true);
    if (awal !== null) el.value = awal; else format();
  }

  function pindai(akar) {
    if (!akar || akar.nodeType !== 1) return;
    if (akar.matches && akar.matches('input[type="number"]')) pasang(akar);
    var anak = akar.querySelectorAll ? akar.querySelectorAll('input[type="number"]') : [];
    for (var i = 0; i < anak.length; i++) pasang(anak[i]);
  }

  function mulai() {
    pindai(document.body);
    new MutationObserver(function (daftar) {
      daftar.forEach(function (m) { Array.prototype.forEach.call(m.addedNodes, pindai); });
    }).observe(document.body, { childList: true, subtree: true });
  }

  window.FormatAngka = { tampil: tampil, mentah: mentah };
  // dipasang segera setelah elemen ada di halaman; pemanggilan sebelum app.js jalan
  if (document.body) mulai(); else document.addEventListener('DOMContentLoaded', mulai);
})();
