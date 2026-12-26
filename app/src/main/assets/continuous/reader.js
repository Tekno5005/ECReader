/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * "Dikey (devamlı)" modu. Her bölüm kendi iframe'inde, içeriği kadar yüksek durur; kaydıran
 * yalnızca dış sayfadır. Ekranın çevresindeki bölümler yüklenir, uzaktakiler kaldırılır.
 * iframe'ler sandbox'lıdır: kitabın betikleri çalışmaz, uygulama köprüsüne (EcrNative) erişemez.
 */
'use strict';
var ECR = (function () {
  var AHEAD = 3, BEHIND = 2, KEEP = 4; // ekran yüksekliği cinsinden
  var XHTML = 'http://www.w3.org/1999/xhtml';
  var BOOK = location.origin + '/book/';
  var order = [], css = null, look = null, marks = [];
  var speech = null;       // sesli okunan cümle
  var items = [];          // yüklü, art arda gelen bölümler
  var pending = {};        // 'up' / 'down' yönünde süren yükleme
  var generation = 0;      // başka yere gidilince eski yüklemeler yok sayılır
  var anchor = null;       // ekranın üstündeki yer; yükseklikler değişince buna dönülür
  var goal = false;        // gidilen yer, altı henüz yüklenmediği için ekranın üstüne gelemedi
  var idleTimer = 0, reportTimer = 0, hadSelection = false;

  function vh() { return window.innerHeight; }
  function topOf(item) { return item.wrap.offsetTop; }

  // ---------------------------------------------------------------- bölüm yükleme

  function load(i, place, done) {
    var gen = generation;
    var wrap = document.createElement('div');
    wrap.className = 'chapter';
    var frame = document.createElement('iframe');
    frame.setAttribute('sandbox', 'allow-same-origin');
    frame.style.height = vh() + 'px';
    wrap.appendChild(frame);
    var item = { i: i, wrap: wrap, frame: frame, doc: null, height: 0, observer: null, tappable: [] };
    frame.addEventListener('load', function () {
      if (gen !== generation || item.doc) return;
      item.doc = frame.contentDocument;
      try { prepare(item); } catch (e) { console.error('bölüm hazırlanamadı', e); }
      var fonts = item.doc.fonts ? item.doc.fonts.ready : Promise.resolve();
      var late = new Promise(function (r) { setTimeout(r, 1500); });
      Promise.race([fonts, late]).then(function () { if (gen === generation) done(item); });
    });
    frame.src = BOOK + order[i];
    if (place === 'up') document.body.insertBefore(wrap, items[0].wrap);
    else document.body.appendChild(wrap);
  }

  function prepare(item) {
    var doc = item.doc, root = doc.documentElement;
    doc.addEventListener('click', onClick);
    doc.addEventListener('pointerdown', onPointerDown, true);
    if (root.namespaceURI !== XHTML) return; // tek başına SVG sayfası
    var hasStyles = doc.styleSheets.length > 0 || doc.querySelector('[style]') !== null;
    Array.prototype.forEach.call(doc.styleSheets, fixSheet);
    Array.prototype.forEach.call(doc.querySelectorAll('[style*="vh"]'), function (el) { fixStyle(el.style); });
    var head = doc.head || root.insertBefore(doc.createElementNS(XHTML, 'head'), root.firstChild);
    head.insertBefore(style(doc, css.fonts + fixText(css.before)), head.firstChild);
    if (!hasStyles) head.appendChild(style(doc, fixText(css.normal)));
    head.appendChild(style(doc, fixText(css.after)));
    head.appendChild(style(doc,
      'html,body{height:auto!important;min-height:0!important;max-height:none!important}' +
      'html{overflow-x:auto;overflow-y:hidden}' +
      Object.keys(css.markColors).map(function (kind) {
        return '::highlight(ecr-mark-' + kind + '){background-color:' + css.markColors[kind] + '}';
      }).join('') +
      '::highlight(ecr-speech){background-color:' + css.speechColor + '}'));
    if (css.rtl && !root.hasAttribute('dir')) root.setAttribute('dir', 'rtl');
    applyLook(item);
  }

  function style(doc, text) {
    var el = doc.createElementNS(XHTML, 'style');
    el.textContent = text;
    return el;
  }

  // iframe içerik kadar yüksek olduğu için vh birimi kendi kendini büyütürdü; ekrana göre sabitlenir.
  function fixText(text) {
    return text.replace(/(\d*\.?\d+)(?:[sld]?vh)\b/g, function (m, n) { return (n * vh() / 100) + 'px'; });
  }

  function fixStyle(s) {
    for (var k = 0; k < s.length; k++) {
      var name = s[k], value = s.getPropertyValue(name);
      if (/\d[sld]?vh\b/.test(value)) s.setProperty(name, fixText(value), s.getPropertyPriority(name));
    }
  }

  function fixSheet(sheet) {
    var rules;
    try { rules = sheet.cssRules; } catch (e) { return; }
    fixRules(rules);
  }

  function fixRules(rules) {
    Array.prototype.forEach.call(rules || [], function (rule) {
      if (rule.style) fixStyle(rule.style);
      if (rule.styleSheet) fixSheet(rule.styleSheet);
      else if (rule.cssRules) fixRules(rule.cssRules);
    });
  }

  function applyLook(item) {
    var root = item.doc.documentElement;
    if (root.namespaceURI !== XHTML) return;
    Object.keys(look.properties).forEach(function (name) {
      var value = look.properties[name];
      if (value === null) root.style.removeProperty(name); else root.style.setProperty(name, value);
    });
  }

  /** Bölümün yüksekliğini içeriğine eşitler; değiştiyse true. */
  function fit(item) {
    var root = item.doc.documentElement, h;
    if (root.localName === 'svg') {
      var box = root.viewBox && root.viewBox.baseVal;
      h = box && box.width ? item.frame.clientWidth * box.height / box.width : vh();
    } else {
      h = root.getBoundingClientRect().height;
      var scroller = item.doc.scrollingElement || root;
      if (scroller.scrollHeight > item.frame.clientHeight) h = Math.max(h, scroller.scrollHeight);
    }
    h = Math.max(1, Math.ceil(h));
    if (h === item.height) return false;
    item.height = h;
    item.frame.style.height = h + 'px';
    item.wrap.style.height = h + 'px';
    return true;
  }

  function reveal(item, place) {
    if (place === 'up') items.unshift(item); else items.push(item);
    fit(item);
    highlight(item);
    highlightSpeech(item);
    // Bölüm ekrana geldikten sonra, boş zamanda.
    requestIdleCallback(function () { if (items.indexOf(item) >= 0) underlineWords(item); });
    item.observer = new ResizeObserver(function () {
      if (items.indexOf(item) >= 0 && fit(item)) { restore(); ensure(); }
    });
    item.observer.observe(item.doc.documentElement);
    restore();
  }

  function remove(item) {
    if (item.observer) item.observer.disconnect();
    item.wrap.remove();
  }

  /** Ekranın altında ve üstünde yeterli bölüm hazır tutar. */
  function ensure() {
    if (!items.length) return;
    var y = window.scrollY, last = items[items.length - 1], first = items[0];
    if (!pending.down && last.i < order.length - 1 && topOf(last) + last.height - y - vh() < AHEAD * vh()) grow('down', last.i + 1);
    if (!pending.up && first.i > 0 && y - topOf(first) < BEHIND * vh()) grow('up', first.i - 1);
  }

  function grow(place, i) {
    pending[place] = true;
    load(i, place, function (item) {
      pending[place] = false;
      capture();
      reveal(item, place);
      ensure();
    });
  }

  /** Uzaktaki bölümleri bırakır; yalnızca kaydırma durunca, seçim yokken. */
  function trim() {
    if (pending.up || pending.down || selection()) return;
    var y = window.scrollY, changed = false;
    capture();
    while (items.length > 1 && topOf(items[items.length - 1]) > y + vh() * (1 + AHEAD + KEEP)) remove(items.pop());
    while (items.length > 1 && topOf(items[1]) < y - vh() * (BEHIND + KEEP)) {
      y -= topOf(items[1]); // silinen bölüm kadar yukarı kayılır; eski y ile okunan bölüm de silinirdi
      remove(items.shift());
      changed = true;
    }
    if (changed) restore();
  }

  // ---------------------------------------------------------------- konum

  /** Sayfayı değiştiren her işten hemen önce de çağrılır; kaydırma olayı gecikmiş olabilir. */
  function capture() {
    if (goal || !items.length) return;
    var y = window.scrollY, item = items[items.length - 1];
    for (var k = 0; k < items.length; k++) {
      if (y < topOf(items[k]) + items[k].height - 0.5) { item = items[k]; break; }
    }
    var rel = y - topOf(item), el = item.doc.elementFromPoint(item.frame.clientWidth / 2, rel + 2);
    anchor = { item: item, progression: Math.min(1, Math.max(0, rel / item.height)), el: null, part: 0 };
    if (el && el !== item.doc.body && el !== item.doc.documentElement) {
      var r = el.getBoundingClientRect();
      if (r.height > 0 && r.height < 4 * vh()) { anchor.el = el; anchor.part = (rel - r.top) / r.height; }
    }
  }

  function restore() {
    if (!anchor || items.indexOf(anchor.item) < 0) return;
    var rel = anchor.progression * anchor.item.height;
    if (anchor.el && anchor.el.isConnected) {
      var r = anchor.el.getBoundingClientRect();
      rel = r.top + anchor.part * r.height;
    }
    var y = topOf(anchor.item) + rel;
    if (Math.abs(y - window.scrollY) >= 1) window.scrollTo(0, y);
    if (goal && Math.abs(y - window.scrollY) < 2) goal = false;
  }

  function report() {
    reportTimer = 0;
    if (anchor) EcrNative.onPosition(anchor.item.i, anchor.progression);
  }

  function moved() {
    capture();
    if (!reportTimer) reportTimer = setTimeout(report, 100);
    clearTimeout(idleTimer);
    idleTimer = setTimeout(trim, 400);
  }

  window.addEventListener('scroll', function () { moved(); ensure(); }, { passive: true });

  /** target: { i, progression, fragment, text: { before, highlight } } */
  function go(target) {
    for (var k = 0; k < items.length; k++) if (items[k].i === target.i) { settle(items[k], target); return; }
    generation++;
    pending = {};
    items.forEach(remove);
    items = [];
    anchor = null;
    // Yarım kalan yüklemelerin kutuları.
    Array.prototype.forEach.call(document.querySelectorAll('.chapter'), function (w) { w.remove(); });
    load(target.i, 'down', function (item) {
      reveal(item, 'down');
      settle(item, target);
      EcrNative.onReady();
    });
  }

  function settle(item, target) {
    var rel = (target.progression || 0) * item.height;
    var el = target.fragment ? item.doc.getElementById(target.fragment) : null;
    if (el) rel = el.getBoundingClientRect().top;
    var range = target.text && target.text.highlight ? findText(item, target.text, target.progression) : null;
    if (range) rel = range.getBoundingClientRect().top - vh() * 0.2;
    anchor = { item: item, progression: Math.min(1, Math.max(0, rel / item.height)), el: null, part: 0 };
    // Bölüm kısaysa altı dolana kadar sayfa oraya kayamaz; restore() sonraki bölüm gelince tamamlar.
    goal = true;
    restore();
    if (!reportTimer) reportTimer = setTimeout(report, 100);
    ensure();
  }

  // ---------------------------------------------------------------- metin arama, notlar, vurgular, seçim

  /** Bölümün boşluksuz metni ve parçaları; [findText] bunda arar. */
  function bareText(item) {
    if (!item.doc.body) return null;
    var walker = item.doc.createTreeWalker(item.doc.body, NodeFilter.SHOW_TEXT);
    var parts = [], starts = [], nodes = [], length = 0, node;
    while ((node = walker.nextNode())) {
      var bare = node.data.replace(/\s+/g, '');
      if (!bare) continue;
      nodes.push(node); starts.push(length); parts.push(bare);
      length += bare.length;
    }
    return { all: parts.join(''), starts: starts, nodes: nodes };
  }

  /** Alıntıyı boşluklara bakmadan arar; birden çoksa öncesi en çok uyanı, sonra en yakını seçer. */
  function findText(item, text, progression, bare) {
    var needle = text.highlight.replace(/\s+/g, '');
    bare = bare || bareText(item);
    if (!needle || !bare) return null;
    var all = bare.all, starts = bare.starts, nodes = bare.nodes, before = (text.before || '').replace(/\s+/g, '').slice(-60);
    var best = -1, bestScore = -1;
    for (var at = all.indexOf(needle); at >= 0; at = all.indexOf(needle, at + 1)) {
      var same = 0;
      while (same < before.length && at - same > 0 && all[at - same - 1] === before[before.length - same - 1]) same++;
      var score = same + 1 - Math.abs(at / all.length - (progression || 0));
      if (score > bestScore) { bestScore = score; best = at; }
    }
    if (best < 0) return null;
    function locate(pos) {
      var lo = 0, hi = starts.length - 1;
      while (lo < hi) { var mid = (lo + hi + 1) >> 1; if (starts[mid] <= pos) lo = mid; else hi = mid - 1; }
      var data = nodes[lo].data, left = pos - starts[lo], k = 0;
      for (; k < data.length; k++) if (!/\s/.test(data[k]) && left-- === 0) break;
      return [nodes[lo], k];
    }
    var range = item.doc.createRange(), s = locate(best), e = locate(best + needle.length - 1);
    range.setStart(s[0], s[1]);
    range.setEnd(e[0], e[1] + 1);
    return range;
  }

  /** Notları ve vurguları metni değiştirmeden renklendirir (CSS Custom Highlight, WebView 105+). */
  function highlight(item) {
    var win = item.frame.contentWindow;
    if (!win || !win.CSS || !win.CSS.highlights || !win.Highlight) return;
    var found = {}, bare = null;
    Object.keys(css.markColors).forEach(function (kind) { found[kind] = new win.Highlight(); });
    item.tappable = [];
    marks.forEach(function (m) {
      if (m.i !== item.i) return;
      // Metin bir kez toplanır; çok vurgulu uzun bölümde her biri için yeniden okumak yavaş olurdu.
      bare = bare || bareText(item);
      var range = findText(item, m.text, m.progression, bare);
      if (!range) return;
      found[m.kind].add(range);
      if (m.tappable) item.tappable.push({ uid: m.uid, range: range });
    });
    Object.keys(found).forEach(function (kind) { win.CSS.highlights.set('ecr-mark-' + kind, found[kind]); });
  }

  /** Dokunulan yerdeki vurgunun kimliği; üst üste binenlerde bölümde sonra başlayan. */
  function highlightAt(event) {
    var uid = null;
    items.forEach(function (item) {
      if (item.doc !== event.target.ownerDocument) return;
      item.tappable.forEach(function (t) {
        Array.prototype.forEach.call(t.range.getClientRects(), function (r) {
          if (event.clientX >= r.left && event.clientX <= r.right && event.clientY >= r.top && event.clientY <= r.bottom) uid = t.uid;
        });
      });
    });
    return uid;
  }

  /** Sözlükteki kelimelerin altını çizer (bkz. words.js). */
  function underlineWords(item) {
    var text = ecrWords.text(item.doc);
    if (text !== null) ecrWords.draw(item.doc, JSON.parse(EcrNative.savedWordsIn(text)));
  }

  /** Okunan cümlenin aralığı; bu bölümde değilse null. */
  function highlightSpeech(item) {
    var range = speech && speech.i === item.i ? findText(item, speech.text, speech.progression) : null;
    var win = item.frame.contentWindow;
    if (win && win.CSS && win.CSS.highlights && win.Highlight) {
      if (range) win.CSS.highlights.set('ecr-speech', new win.Highlight(range));
      else win.CSS.highlights.delete('ecr-speech');
    }
    return range;
  }

  /** Cümle rahat okunan bölgeden çıkmadıkça sayfa kaymaz. */
  function setSpeech(target) {
    speech = target;
    var found = null, range = null;
    items.forEach(function (item) {
      var r = highlightSpeech(item);
      if (target && item.i === target.i) { found = item; range = r; }
    });
    if (!target) return;
    if (!found) { go(target); return; }
    if (!range) return;
    var r = range.getBoundingClientRect(), y = topOf(found) + r.top - window.scrollY;
    // Çok uzun cümlede başı görünsün yeter.
    if (y >= 0.03 * vh() && y + Math.min(r.height, 0.4 * vh()) <= 0.85 * vh()) return;
    goal = false;
    // Uzağa giderken canlandırma yok: yolda bölümler yüklenip kaldırılırken hedef kayardı.
    var near = Math.abs(y) < 2 * vh();
    window.scrollTo({ top: window.scrollY + y - 0.2 * vh(), behavior: near ? 'smooth' : 'auto' });
  }

  /** Ekranda görünen ilk metin ve öncesi. */
  function firstText() {
    for (var k = 0; k < items.length; k++) {
      var item = items[k], doc = item.doc, top = window.scrollY - topOf(item);
      if (!doc.body || top >= item.height || top + vh() <= 0) continue;
      for (var y = Math.max(0, top) + 4; y < Math.min(item.height, top + vh()); y += 8) {
        for (var x = 0; x < 3; x++) {
          var c = doc.caretRangeFromPoint(item.frame.clientWidth * [0.04, 0.12, 0.3][x], y);
          if (!c || c.startContainer.nodeType !== 3 || !c.startContainer.data.trim()) continue;
          var n = c.startContainer, o = Math.min(c.startOffset, n.data.length - 1), one = doc.createRange();
          one.setStart(n, o);
          one.setEnd(n, o + 1);
          var box = one.getBoundingClientRect();
          if (box.bottom <= top || box.top >= top + vh()) continue;
          var before = doc.createRange(), after = doc.createRange();
          before.selectNodeContents(doc.body);
          before.setEnd(n, o);
          after.selectNodeContents(doc.body);
          after.setStart(n, o);
          return { i: item.i, before: before.toString().slice(-200), after: after.toString().slice(0, 400) };
        }
      }
    }
    return null;
  }

  function selection() {
    for (var k = 0; k < items.length; k++) {
      var s = items[k].frame.contentWindow.getSelection();
      if (s && s.rangeCount && !s.isCollapsed) return { item: items[k], selection: s };
    }
    return null;
  }

  function selectedText() {
    var found = selection();
    if (!found) return null;
    var doc = found.item.doc, range = found.selection.getRangeAt(0);
    var before = doc.createRange(), after = doc.createRange();
    before.selectNodeContents(doc.body);
    before.setEnd(range.startContainer, range.startOffset);
    after.selectNodeContents(doc.body);
    after.setStart(range.endContainer, range.endOffset);
    return {
      i: found.item.i,
      progression: Math.min(1, Math.max(0, range.getBoundingClientRect().top / found.item.height)),
      highlight: found.selection.toString(),
      before: before.toString().slice(-300),
      after: after.toString().slice(0, 300)
    };
  }

  function clearSelection() {
    var found = selection();
    if (found) found.selection.removeAllRanges();
  }

  // ---------------------------------------------------------------- dokunma

  function onPointerDown() { goal = false; hadSelection = selection() !== null; }

  function onClick(event) {
    var link = event.target.closest ? event.target.closest('a') : null;
    var raw = link && (link.getAttribute('href') || link.getAttributeNS('http://www.w3.org/1999/xlink', 'href'));
    if (raw) {
      event.preventDefault();
      follow(raw, event.target.ownerDocument.baseURI);
    } else if (!hadSelection && !selection()) {
      var uid = highlightAt(event);
      if (uid) EcrNative.onHighlight(uid); else EcrNative.onTap();
    }
  }

  function follow(raw, base) {
    var url;
    try { url = new URL(raw, base); } catch (e) { return; }
    var href = url.href.split('#')[0];
    if (href.indexOf(BOOK) !== 0) { EcrNative.onExternalLink(url.href); return; }
    var i = order.indexOf(href.slice(BOOK.length));
    var fragment = url.hash.slice(1);
    try { fragment = decodeURIComponent(fragment); } catch (e) { /* olduğu gibi kalsın */ }
    if (i >= 0) go({ i: i, fragment: fragment });
  }

  document.addEventListener('pointerdown', onPointerDown, true);
  document.addEventListener('click', onClick);

  return {
    init: function (config) {
      order = config.order;
      css = config.css;
      marks = config.marks;
      look = config.look;
      document.documentElement.style.background = look.background;
      go(config.target);
    },
    go: go,
    setLook: function (next) {
      capture();
      look = next;
      document.documentElement.style.background = look.background;
      items.forEach(applyLook);
      items.forEach(fit);
      restore();
      ensure();
    },
    setMarks: function (next) {
      marks = next;
      items.forEach(highlight);
    },
    savedWordsChanged: function () {
      items.forEach(underlineWords);
    },
    page: function (forward) {
      goal = false;
      window.scrollBy({ top: (forward ? 0.9 : -0.9) * vh(), behavior: 'smooth' });
    },
    setSpeech: setSpeech,
    firstText: firstText,
    selectedText: selectedText,
    clearSelection: clearSelection,
    // Yalnızca denemeler için.
    debug: function () { return items.map(function (x) { return [x.i, topOf(x), x.height]; }); }
  };
})();
