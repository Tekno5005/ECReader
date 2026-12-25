/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * "Sözlüğüm"deki kelimelerin altını çizer; bütün EPUB görünümleri kullanır. Metin değişmez ve
 * yeniden dizilmez (CSS Custom Highlight, WebView 105+). Kelimeleri uygulama bulur (SavedWords):
 * önce text() ile bölümün metni alınır, bulunan yerler hemen ardından draw() ile çizilir.
 */
'use strict';
var ecrWords = (function () {
  /** Kelimeyi bölmeyen etiketler; diğer etiketlerin ve <br>'nin iki yanındaki harfler ayrı kelimelerdir. */
  var INLINE = /^(?:a|abbr|b|bdi|bdo|big|cite|code|dfn|del|em|font|i|ins|kbd|mark|q|s|samp|small|span|strong|tt|u|var)$/i;
  // Sabit renk: eski WebView'lar burada currentColor'ı yanlış hesaplar. SavedWordLine.kt'dekiyle aynı.
  var STYLE = '::highlight(ecr-word){text-decoration:underline dashed 1.5px rgba(128,128,128,.85);text-underline-offset:3px}';
  var nodes = [], starts = []; // son text() çağrısındaki metin parçaları

  function block(node) {
    var el = node.parentNode;
    while (INLINE.test(el.localName)) el = el.parentNode;
    return el;
  }

  /** Bölümün metni; çizim desteklenmiyorsa ya da bölümde metin yoksa null. */
  function text(doc) {
    var win = doc.defaultView;
    if (!doc.body || !win.CSS || !win.CSS.highlights || !win.Highlight) return null;
    nodes = [];
    starts = [];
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
    return parts.join('');
  }

  /** found: text() içindeki yerler, sırayla [başlangıç, bitiş, başlangıç, bitiş…]; bitiş dahil değildir. */
  function draw(doc, found) {
    var win = doc.defaultView, marks = new win.Highlight(), k = 0;
    function node(position) {
      while (k + 1 < starts.length && starts[k + 1] <= position) k++;
      return k;
    }
    for (var f = 0; f < found.length; f += 2) {
      var s = node(found[f]), e = node(found[f + 1] - 1);
      marks.add(new win.StaticRange({
        startContainer: nodes[s], startOffset: found[f] - starts[s],
        endContainer: nodes[e], endOffset: found[f + 1] - starts[e]
      }));
    }
    if (!win.CSS.highlights.has('ecr-word')) {
      var sheet = new win.CSSStyleSheet();
      sheet.replaceSync(STYLE);
      doc.adoptedStyleSheets = doc.adoptedStyleSheets.concat(sheet);
    }
    win.CSS.highlights.set('ecr-word', marks);
  }

  return { text: text, draw: draw };
})();
