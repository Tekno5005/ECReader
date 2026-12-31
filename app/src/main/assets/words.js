/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * "Sözlüğüm"deki kelimelerin altını çizer; bütün EPUB görünümleri kullanır. Metne dokunulmaz ve
 * yeniden dizilmez: çizgiler sayfanın üstünde duran, yer kaplamayan bir SVG'dedir. Kelimeleri uygulama
 * bulur (SavedWords): önce text() ile bölümün metni alınır, bulunan yerler hemen ardından draw() ile çizilir.
 */
'use strict';
var ecrWords = (function () {
  /** Kelimeyi bölmeyen etiketler; diğer etiketlerin ve <br>'nin iki yanındaki harfler ayrı kelimelerdir. */
  var INLINE = /^(?:a|abbr|b|bdi|bdo|big|cite|code|dfn|del|em|font|i|ins|kbd|mark|q|s|samp|small|span|strong|tt|u|var)$/i;
  var SVG = 'http://www.w3.org/2000/svg';
  // Kitabın kendi svg kuralları karışmasın diye !important.
  // Boyu html kadardır: Chromium SVG'nin kutusunu tam ekran pikseline yuvarlar ve içini yuvarlama oranında ölçekler.
  // Küçük kutuda bu oran büyüktür (1,33 yoğunlukta 1 px için 1 / 1,33 = 0,75) ve çizgiler başka yere düşer.
  var LAYER_STYLE = important({
    display: 'block', visibility: 'visible', position: 'absolute', left: '0', top: '0', width: '100%', height: '100%',
    'max-width': 'none', 'max-height': 'none', background: 'none',
    margin: '0', padding: '0', border: '0', overflow: 'visible', transform: 'none', filter: 'none', opacity: '1',
    'mix-blend-mode': 'normal', 'pointer-events': 'none'
  });
  // SavedWordLine.kt'dekiyle aynı.
  var LINE_STYLE = important({
    fill: 'none', stroke: 'rgba(128,128,128,.85)', 'stroke-width': '1.5px', 'stroke-dasharray': '3px,2px'
  });
  /** Bir SVG yolundaki en çok parça; WebView ekrandan uzaktaki yolları çizmeden geçer. */
  var PATH_PIECES = 200;

  function important(style) {
    return Object.keys(style).map(function (name) { return name + ':' + style[name] + '!important'; }).join(';');
  }

  function block(node) {
    var el = node.parentNode;
    while (INLINE.test(el.localName)) el = el.parentNode;
    return el;
  }

  /** Bölümün metni; bölümde metin yoksa null. */
  function text(doc) {
    if (!doc.body) return null;
    var nodes = [], starts = [];
    var walker = doc.createTreeWalker(doc.body, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT);
    var parts = [], length = 0, last = null, node;
    while ((node = walker.nextNode())) {
      if (node.nodeType !== 3) {
        if (node.localName === 'br') last = null;
        continue;
      }
      var at = block(node);
      if (at !== last) {
        parts.push('\uFFFC');
        length++;
        last = at;
      }
      nodes.push(node);
      starts.push(length);
      parts.push(node.data);
      length += node.data.length;
    }
    doc.ecrText = { nodes: nodes, starts: starts };
    return parts.join('');
  }

  /** found: text() içindeki yerler, sırayla [başlangıç, bitiş, başlangıç, bitiş…]; bitiş dahil değildir. */
  function draw(doc, found) {
    if (!found.length && !doc.ecrLines) return;
    doc.ecrLines = doc.ecrLines || addLines(doc);
    doc.ecrLines.pieces = pieces(doc.ecrText, found);
    paint(doc.ecrLines);
  }

  /** Bulunan yerlerin metin düğümlerindeki parçaları: [düğüm, başlangıç, bitiş]. */
  function pieces(read, found) {
    var nodes = read.nodes, starts = read.starts, result = [], k = 0;
    function node(position) {
      while (k + 1 < starts.length && starts[k + 1] <= position) k++;
      return k;
    }
    for (var f = 0; f < found.length; f += 2) {
      var first = node(found[f]), last = node(found[f + 1] - 1);
      for (var n = first; n <= last; n++) {
        result.push([
          nodes[n],
          n === first ? found[f] - starts[n] : 0,
          n === last ? found[f + 1] - starts[n] : nodes[n].data.length
        ]);
      }
    }
    return result;
  }

  /** Çizgi katmanını ekler; metin yer değiştirince (yazı boyu, hizalama, ekran, geç yüklenen resim ve yazı tipi) yeniden çizer. */
  function addLines(doc) {
    var layer = doc.createElementNS(SVG, 'svg');
    layer.style.cssText = LAYER_STYLE;
    // body'nin dışında: kitap body'yi konumlandırsa da çizgiler sayfalara (sütunlara) bölünmez.
    doc.documentElement.appendChild(layer);
    var lines = { layer: layer, pieces: [] }, waiting = false;
    function moved() {
      if (waiting) return;
      waiting = true;
      requestAnimationFrame(function () {
        waiting = false;
        paint(lines);
      });
    }
    new ResizeObserver(moved).observe(doc.body);
    new MutationObserver(moved).observe(doc.documentElement, { attributes: true }); // okuma ayarları burada durur
    doc.fonts.addEventListener('loadingdone', moved);
    return lines;
  }

  function paint(lines) {
    var doc = lines.layer.ownerDocument, origin = lines.layer.getBoundingClientRect();
    var range = doc.createRange(), paths = doc.createDocumentFragment(), d = '';
    lines.pieces.forEach(function (piece, i) {
      range.setStart(piece[0], piece[1]);
      range.setEnd(piece[0], piece[2]);
      Array.prototype.forEach.call(range.getClientRects(), function (r) {
        // Yazı tiplerinde taban çizgisi, kutunun altından boyunun beşte biri kadar yukarıdadır; çizgi onun 3 piksel altında başlar.
        var y = r.bottom - r.height / 5 + 3.75 - origin.top;
        d += 'M' + (r.left - origin.left).toFixed(1) + ' ' + y.toFixed(1) + 'h' + r.width.toFixed(1);
      });
      if (d && ((i + 1) % PATH_PIECES === 0 || i + 1 === lines.pieces.length)) {
        var path = doc.createElementNS(SVG, 'path');
        path.setAttribute('d', d);
        path.style.cssText = LINE_STYLE;
        paths.appendChild(path);
        d = '';
      }
    });
    lines.layer.textContent = '';
    lines.layer.appendChild(paths);
  }

  return { text: text, draw: draw };
})();
