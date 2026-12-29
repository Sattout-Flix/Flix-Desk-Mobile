// Draws the page from window.APP, once. Language, theme and sky change in place, so the page keeps its spot.
(function () {
  "use strict";
  var A = window.APP, W = A.words, N = A.notchi, root = document.documentElement, app = document.getElementById("app");
  var repo = "https://github.com/" + A.repo, download = repo + "/releases/latest/download/" + A.file;
  // WhatsApp and Facebook read the picture of a link from its address, so each language has its own: / and /en/.
  var base = new URL("..", document.currentScript.src).href;
  var still = matchMedia("(prefers-reduced-motion: reduce)");
  var lang = root.lang === "en" ? "en" : stored("lang") || ((navigator.language || "").indexOf("ar") === 0 ? "ar" : "en");
  var theme = stored("theme") || "dark", sky = "maghrib", said = [];

  // The same keys as the other Flix pages: they share one address, so a choice holds on all of them.
  function stored(k) { try { return localStorage.getItem(k); } catch (e) { return null; } }
  function keep(k, v) { try { localStorage.setItem(k, v); } catch (e) { } }
  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]; }); }
  function now(pair) { return pair[lang === "ar" ? 0 : 1]; }
  function $(q) { return app.querySelector(q); }
  function all(q) { return Array.prototype.slice.call(app.querySelectorAll(q)); }

  // A text that follows the language: t() is an element, a() an attribute of one.
  function t(pair, tag, more) { said.push(pair); return "<" + (tag || "span") + ' data-t="' + (said.length - 1) + '"' + (more ? " " + more : "") + "></" + (tag || "span") + ">"; }
  function a(name, pair) { said.push(pair); return ' data-a-' + name + '="' + (said.length - 1) + '" '; }
  function pic(path, alt, more) { return '<img data-src="' + path + '" width="640" height="1425"' + a("alt", alt) + (more || "") + ">"; }
  function section(id, title, body) { return '<section id="' + id + '">' + t(title, "h2") + body + "</section>"; }
  function mishmish(clip, pair) { return '<button class="mishmish ' + clip + '" data-clip="' + clip + '"' + a("aria-label", pair) + "><i></i></button>"; }

  // ---------- The app's own mosque (ui/Art.kt): 400 units wide, the ground at y 0 ----------
  function f(n) { return +n.toFixed(1); }
  function block(cx, b, w, h) { return "M" + f(cx - w / 2) + " " + f(b - h) + "h" + f(w) + "v" + f(h) + "h" + f(-w) + "z"; }
  function dome(cx, b, w, h) {
    return "M" + f(cx - w / 2) + " " + f(b) + "C" + f(cx - w * .64) + " " + f(b - h * .48) + " " + f(cx - w * .2) + " " + f(b - h * .7) + " " + f(cx) + " " + f(b - h) +
      "C" + f(cx + w * .2) + " " + f(b - h * .7) + " " + f(cx + w * .64) + " " + f(b - h * .48) + " " + f(cx + w / 2) + " " + f(b) + "z";
  }
  function minaret(cx, w, h) { return block(cx, 0, w, h * .6) + block(cx, -h * .58, w * 1.75, h * .03) + block(cx, -h * .6, w * .74, h * .2) + block(cx, -h * .79, w * 1.35, h * .022) + dome(cx, -h * .81, w * .8, h * .15) + block(cx, -h * .94, w * .12, h * .06); }
  function arch(cx, b, w, h) { return "M" + f(cx - w / 2) + " " + f(b) + "V" + f(b - h * .55) + "Q" + f(cx - w / 2) + " " + f(b - h * .85) + " " + f(cx) + " " + f(b - h) + "Q" + f(cx + w / 2) + " " + f(b - h * .85) + " " + f(cx + w / 2) + " " + f(b - h * .55) + "V" + f(b) + "z"; }
  function mosque() {
    var back = "", front = "", windows = "";
    [[-190, 40], [-128, 58], [136, 52], [196, 44]].forEach(function (p) { back += block(p[0], 0, p[1], 34) + dome(p[0], -33, p[1] * .7, p[1] * .62); });
    back += minaret(-160, 7, 104) + minaret(166, 7, 96);
    front += block(0, 1, 230, 46) + block(0, 0, 300, 26) + block(0, -45, 104, 18) + dome(0, -62, 108, 82) + block(0, -140, 1.8, 20);
    [-1, 1].forEach(function (s) { front += dome(s * 84, -45, 44, 36) + block(s * 84, -78, 1.4, 9) + dome(s * 136, -25, 24, 20) + minaret(s * 114, 12, 176); });
    front += "M6 -162.6A6.5 6.5 0 1 1 -.8 -171.5A5.6 5.6 0 1 0 6 -162.6z";
    for (var k = -4; k <= 4; k++) windows += arch(k * 22, 0, 12, k ? 26 : 34);
    for (k = -2; k <= 2; k++) windows += arch(k * 18, -48, 6, 11);
    return '<path class="back" d="' + back + '"/><path class="front" d="' + front + '"/><path class="windows" d="' + windows + '"/>';
  }
  function light() {
    return '<g class="sun"><circle r="102" fill="url(#glow)"/><circle r="17" fill="#FFF4D6"/></g>' +
      '<g class="moon"><circle r="64" fill="url(#shine)"/><path d="M0 -15A15 15 0 0 0 0 15A6.6 15 0 0 0 0 -15" fill="#FFF6DF"/></g>';
  }
  function scene() { return '<svg class="mosque" viewBox="-220 -190 440 190" aria-hidden="true">' + light() + mosque() + "</svg>"; }
  var defs = '<defs><radialGradient id="glow"><stop stop-color="#FFE9B8" stop-opacity=".75"/><stop offset="1" stop-color="#FFE9B8" stop-opacity="0"/></radialGradient>' +
    '<radialGradient id="shine"><stop stop-color="#DDE6FF" stop-opacity=".32"/><stop offset="1" stop-color="#DDE6FF" stop-opacity="0"/></radialGradient>' +
    '<linearGradient id="walls" gradientUnits="userSpaceOnUse" x1="0" y1="-170" x2="0" y2="0"><stop class="wall"/><stop offset="1" class="floor"/></linearGradient></defs>';
  function stars() {
    var out = "", seed = 7;
    function r() { seed = seed * 16807 % 2147483647; return seed / 2147483647; }
    for (var i = 0; i < 80; i++) { var s = (1 + r() * 1.6).toFixed(1); out += '<i style="left:' + (r() * 100).toFixed(1) + "%;top:" + (r() * 70).toFixed(1) + "%;width:" + s + "px;height:" + s + "px;opacity:" + (.25 + r() * .6).toFixed(2) + '"></i>'; }
    return '<div class="stars" aria-hidden="true">' + out + "</div>";
  }

  // ---------- The app's small line icons ----------
  var G = {
    prayer: '<path d="M4 21v-6.5h13V21M5.5 14.5C4 10 9 8.6 10.5 5.5c1.5 3.1 6.500 4.500 5 9M20.500 21V7M20.500 3.600v.6M2 21h20M10.500 21v-3M10.500 2.600v.6"/>',
    dhikr: '<g fill="currentColor" stroke="none">' + [0, 1, 2, 3, 4, 5, 6, 7, 8, 9].map(function (k) { var g = k * Math.PI / 5 - Math.PI / 2; return '<circle cx="' + f(12 + 6.8 * Math.cos(g)) + '" cy="' + f(9.4 + 6.8 * Math.sin(g)) + '" r="1.700"/>'; }).join("") + '</g><path d="M12 18v4"/>',
    timer: '<circle cx="12" cy="13.500" r="7.500"/><path d="M12 13.500V9.500M9.500 2.500h5M12 2.500V6M18.500 6.500l1.300 1.300"/>',
    water: '<path d="M12 3c3.500 4.300 6 7.400 6 10.700a6 6 0 0 1-12 0C6 10.400 8.500 7.300 12 3z"/>'
  };
  function glyph(n) { return '<svg class="glyph" viewBox="0 0 24 24" aria-hidden="true">' + G[n] + "</svg>"; }

  // ---------- Notchi on the first phone ----------
  var keys = Object.keys(N.pages);
  function notchi() {
    var P = {
      prayer: '<div class="little">' + scene() + '<b class="next"></b></div>' + t(N.prayer, "p"),
      dhikr: '<button class="bead" id="bead">' + t(N.dhikr, "span", 'lang="ar" dir="rtl"') + '<b id="beads">0</b></button>' + t(N.count, "p"),
      timer: '<b class="clock" id="clock" role="timer">25:00</b>' + t(N.focus, "p") + '<button class="pill hot" id="run"></button>',
      water: '<svg class="glass" viewBox="0 0 60 74" aria-hidden="true"><clipPath id="cup"><path d="M6 4h48l-6 62a5 5 0 0 1-5 4H17a5 5 0 0 1-5-4z"/></clipPath><g clip-path="url(#cup)"><rect id="level" x="0" y="72" width="60" height="74"/></g><path d="M6 4h48l-6 62a5 5 0 0 1-5 4H17a5 5 0 0 1-5-4z"/></svg>' +
        '<div class="drunk"><b id="ml">0</b>' + t(N.of, "p") + '<div><button class="pill hot" id="drink">' + t(N.drink) + '</button><button class="pill" id="less"' + a("aria-label", N.less) + ">−</button></div></div>"
    };
    return '<button class="hole" id="hole" aria-expanded="false" aria-controls="notchi"' + a("aria-label", N.open) + "><i></i></button>" +
      '<div class="notchi" id="notchi" hidden><div class="glassy">' +
      keys.map(function (k, i) { return '<div class="leaf ' + k + '" id="leaf-' + k + '" role="tabpanel" aria-labelledby="tab-' + k + '"' + (i ? " hidden" : "") + ">" + P[k] + "</div>"; }).join("") +
      '<div class="row" role="tablist"' + a("aria-label", ["صفحات نوتشي", "Notchi's pages"]) + ">" +
      keys.map(function (k, i) { return '<button role="tab" id="tab-' + k + '" data-leaf="' + k + '" aria-controls="leaf-' + k + '" aria-selected="' + !i + '" tabindex="' + (i ? -1 : 0) + '"' + a("aria-label", N.pages[k]) + ">" + glyph(k) + "</button>"; }).join("") +
      "</div></div></div>";
  }

  function draw() {
    var S = A.skies, T = A.tour, M = A.mishmish, I = A.install, P = A.privacy, C = A.check;
    app.innerHTML =
      '<svg width="0" height="0" class="defs" aria-hidden="true">' + defs + "</svg>" +
      '<div class="scene" id="top">' +
        '<header><a class="brand" href="#top"><img src="' + base + 'page/icon.svg" alt="" width="34" height="34">' + t(A.name) + "</a>" +
          "<nav>" + t(W.tour, "a", 'href="#tour"') + t(W.install, "a", 'href="#install"') + t(W.faq, "a", 'href="#faq"') + '<a href="' + repo + '">GitHub</a></nav>' +
          '<button class="quiet" id="theme"' + a("aria-label", W.theme) + "></button>" + t(W.lang, "button", 'class="quiet" id="lang"') + "</header>" +
        '<div class="hero"><div class="sky">' + stars() + "</div>" +
          '<div class="words">' + t(A.tagline, "p", 'class="eyebrow"') + t(A.name, "h1") + t(A.intro, "p", 'class="intro"') +
            '<p class="actions">' + t(W.download, "a", 'class="btn main" href="' + download + '"') + t(W.phone, "a", 'class="btn wide" href="#install"') + t(W.see, "a", 'class="btn narrow" href="#tour"') + "</p>" +
            '<p class="meta">' + t(W.version) + "&nbsp;<b>" + esc(A.version) + "</b> · " + t(A.needs) + "</p>" + t(C.ask, "a", 'class="trust" href="#check"') +
            '<div class="horizon">' + scene() + mishmish("wave", M.wave) + "</div></div>" +
          '<div class="choose"><div class="skies" role="radiogroup"' + a("aria-label", S.label) + ">" +
            Object.keys(S.names).map(function (k) { return t(S.names[k], "button", 'role="radio" data-sky="' + k + '"'); }).join("") + "</div>" + t(S.said, "p") + "</div>" +
          '<div class="stand"><div class="phone" id="first"><div class="glassed">' + pic(S.shot, S.alt, ' id="screen" fetchpriority="high"') + "</div>" + notchi() + "</div>" + mishmish("wave", M.wave) +
            '<div class="demo"><button class="pill" id="try" aria-controls="notchi" aria-expanded="false"></button>' + t(N.said, "p") + "</div></div></div></div>" +
      "<main>" +
        section("facts", A.facts.title, '<ul class="facts">' + A.facts.tiles.map(function (x) {
          return '<li><p class="count"><b>' + x[0] + "</b> " + t(x[1]) + "</p>" + t(x[2], "p") + (x[3] ? '<ul class="chips">' + x[3].map(function (c) { return t(c, "li"); }).join("") + "</ul>" : "") + "</li>";
        }).join("") + "</ul>") +

        section("tour", T.title, '<div class="tour"><div class="tabs" role="tablist" aria-orientation="vertical">' + T.items.map(function (x, i) {
          return '<button role="tab" id="see-' + x[0] + '" data-shot="' + x[0] + '" aria-controls="shot-' + x[0] + '" aria-selected="' + !i + '" tabindex="' + (i ? -1 : 0) + '">' + t(x[1], "b") + t(x[2]) + "</button>";
        }).join("") + '</div><div class="shots" tabindex="-1">' + T.items.map(function (x, i) {
          return '<figure id="shot-' + x[0] + '"' + (i ? "" : ' class="on"') + "><figcaption>" + t(x[1], "b") + t(x[2]) + '</figcaption><div class="phone"><div class="glassed">' + pic("shots/{lang}/" + x[0] + ".webp", x[1], ' loading="lazy"') + "</div></div></figure>";
        }).join("") + "</div></div>") +

        section("mishmish", M.title, t(M.said, "p", 'class="lead"') + '<div class="looks"' + a("aria-label", M.alt) + ' role="img"><img src="' + base + 'readme/mishmish-looks.webp" alt="" width="1980" height="850" loading="lazy"></div>' +
          '<ul class="friends">' + M.cards.map(function (c) { return "<li>" + mishmish(c[0], c[1]) + "<div>" + t(c[1], "h3") + t(c[2], "p") + "</div></li>"; }).join("") + "</ul>") +

        section("honest", A.honest.title, '<ul class="honest">' + A.honest.items.map(function (h) { return t(h, "li"); }).join("") + "</ul>") +
        section("check", C.title, '<ul class="honest">' + C.items.map(function (h) { return t(h, "li"); }).join("") + '</ul><p class="proof">' + t(C.code, "a", 'href="' + repo + '"') + t(C.release, "a", 'href="' + repo + '/releases/latest"') + "</p>") +

        section("install", I.title, '<div class="install"><div><ol class="flow">' + I.steps.map(function (s) { return "<li>" + t(s[0], "h3") + t(s[1], "p") + "</li>"; }).join("") + "</ol>" + t(I.samsung, "p", 'class="note"') + "</div>" +
          '<div class="scan"><img src="' + base + 'page/qr.svg" width="148" height="148"' + a("alt", I.scan) + ">" + t(I.scan, "p") + "</div></div>") +

        section("privacy", P.title, t(P.said, "p", 'class="lead"') + '<dl class="places">' + P.items.map(function (p) { return "<div><dt>" + p[0] + "</dt>" + t(p[1], "dd") + "</div>"; }).join("") + "</dl>" + t(P.last, "p", 'class="lead"') + t(P.page, "p", 'class="lead"')) +
        section("faq", A.faq.title, A.faq.items.map(function (q) { return "<details>" + t(q[0], "summary") + t(q[1], "p") + (q[2] ? '<p class="verse" lang="ar" dir="rtl">﴿' + q[2] + "﴾</p>" : "") + "</details>"; }).join("")) +
        '<div class="last">' + t(W.get, "a", 'class="btn main" href="' + download + '"') + '<p><button class="pill" id="send">' + t(W.send) + '</button></p><p class="copied" role="status"></p></div></main>' +
      '<footer><span class="flix"><img src="' + base + 'page/flix.png" alt="" width="24" height="24"> FLIX</span>' + t(W.also, "a", 'href="https://sattout-flix.github.io/Flix-RestAura/"') + t(W.issue, "a", 'href="' + repo + '/issues"') + '<a href="' + repo + '/blob/main/LICENSE">GPL-3.0</a>' + t(W.ties, "p") + "</footer>";
  }

  // ---------- Language, theme, sky ----------
  function speak() {
    root.lang = lang; root.dir = lang === "ar" ? "rtl" : "ltr"; document.title = now(A.title);
    all("[data-t]").forEach(function (e) { e.textContent = now(said[+e.dataset.t]); });
    ["alt", "aria-label"].forEach(function (n) { all("[data-a-" + n + "]").forEach(function (e) { e.setAttribute(n, now(said[+e.getAttribute("data-a-" + n)])); }); });
    $("#lang").lang = lang === "ar" ? "en" : "ar";
    all("[data-src]").forEach(function (e) { e.src = path(e.dataset.src); });
    names(); runs();
    var home = base + (lang === "en" ? "en/" : "");
    if (location.href.split(/[?#]/)[0] !== home) try { history.replaceState(null, "", home + location.hash); } catch (e) { }
  }
  function path(p) { return base + p.replace("{lang}", lang).replace("{sky}", sky); }
  function paint() { root.dataset.theme = theme; $("#theme").textContent = theme === "dark" ? "☀" : "☾"; }
  function names() {
    all(".next").forEach(function (e) { e.textContent = now(A.skies.names[sky]); });
    var open = !$("#notchi").hidden;
    $("#try").textContent = now(open ? N.close : N.again); $("#hole").setAttribute("aria-label", now(open ? N.close : N.open));
  }
  function choose(k) {
    var img = $("#screen"), old = img.cloneNode(), next = new Image();
    sky = k; root.dataset.sky = k; names();
    all("[data-sky]").forEach(function (b) { var on = b.dataset.sky === k; b.setAttribute("aria-checked", on); b.tabIndex = on ? 0 : -1; });
    next.src = path(A.skies.shot);
    if (img.src === next.src) return;
    // The new picture is there first, then the old one fades away over it.
    (next.decode ? next.decode() : Promise.resolve()).catch(function () { }).then(function () {
      if (sky !== k) return;
      if (!still.matches && old.animate) { old.removeAttribute("id"); old.alt = ""; old.className = "going"; img.after(old); old.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 600, easing: "ease" }).onfinish = function () { old.remove(); }; }
      img.src = next.src;
    });
  }

  // ---------- Notchi ----------
  var beads = 0, ml = 0, left = 25 * 60, until = 0, tick = 0, opener = null;
  function toggle(open, from) {
    var n = $("#notchi");
    if (n.hidden === !open) return;
    if (open) opener = from; n.hidden = !open;
    [$("#hole"), $("#try")].forEach(function (b) { b.setAttribute("aria-expanded", open); });
    $("#first").classList.toggle("open", open); names();
    if (!open && opener && n.contains(document.activeElement) || !open && document.activeElement === document.body && opener) opener.focus({ preventScroll: true });
  }
  function leaf(k, focus) {
    keys.forEach(function (x) { var b = $("#tab-" + x), on = x === k; $("#leaf-" + x).hidden = !on; b.setAttribute("aria-selected", on); b.tabIndex = on ? 0 : -1; if (on && focus) b.focus({ preventScroll: true }); });
  }
  function runs() {
    var s = until ? Math.max(0, Math.round((until - Date.now()) / 1000)) : left;
    if (until && !s) { until = 0; left = 25 * 60; s = left; clearInterval(tick); }
    $("#clock").textContent = String(Math.floor(s / 60)).padStart(2, "0") + ":" + String(s % 60).padStart(2, "0");
    $("#run").textContent = now(until ? N.pause : left < 25 * 60 ? N.go : N.start);
  }
  function water(d) { ml = Math.max(0, Math.min(2000, ml + d)); $("#ml").textContent = ml; $("#level").style.transform = "translateY(" + -ml / 2000 * 60 + "px)"; $("#less").disabled = !ml; }

  // ---------- Passing it on: the phone's own share sheet, or the link copied ----------
  function send() {
    var it = { title: now(A.name), text: now(W.sent), url: location.origin + location.pathname };
    if (navigator.share) { navigator.share(it).catch(function () { }); return; }
    navigator.clipboard.writeText(it.text + " " + it.url).then(function () { $(".copied").textContent = now(W.copied); setTimeout(function () { $(".copied").textContent = ""; }, 3000); }).catch(function () { });
  }

  // The row of outfits is a stop for the keyboard only where it scrolls.
  function strip() { var l = $(".looks"); if (l.scrollWidth > l.clientWidth + 1) l.tabIndex = 0; else l.removeAttribute("tabindex"); }

  // ---------- Mishmish: one turn of a clip at a time ----------
  function play(b) { b.classList.remove("plays"); void b.offsetWidth; b.classList.add("near", "plays"); }

  function show(k, focus) {
    all("[data-shot]").forEach(function (b) { var on = b.dataset.shot === k; b.setAttribute("aria-selected", on); b.tabIndex = on ? 0 : -1; if (on && focus) b.focus(); });
    all(".shots figure").forEach(function (x) { x.classList.toggle("on", x.id === "shot-" + k); });
  }

  app.addEventListener("click", function (e) {
    var b = e.target.closest("button"), d = b && b.dataset;
    if (!b) return;
    if (b.id === "lang") { lang = lang === "ar" ? "en" : "ar"; keep("lang", lang); speak(); }
    else if (b.id === "theme") { theme = theme === "dark" ? "light" : "dark"; keep("theme", theme); paint(); }
    else if (d.sky) choose(d.sky);
    else if (d.shot) show(d.shot);
    else if (d.leaf) leaf(d.leaf);
    else if (d.clip) play(b);
    else if (b.id === "hole" || b.id === "try") { toggle($("#notchi").hidden, b); if (!e.detail && !$("#notchi").hidden) $('.row [aria-selected="true"]').focus({ preventScroll: true }); }
    else if (b.id === "send") send();
    else if (b.id === "bead") { beads = beads % 33 + 1; $("#beads").textContent = beads; }
    else if (b.id === "drink") water(250);
    else if (b.id === "less") water(-250);
    else if (b.id === "run") { if (until) { left = Math.max(1, Math.round((until - Date.now()) / 1000)); until = 0; clearInterval(tick); } else { until = Date.now() + left * 1000; tick = setInterval(runs, 500); } runs(); }
  });
  document.addEventListener("click", function (e) { if (!e.target.closest("#notchi, #hole, #try, .skies")) toggle(false); });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape" && !$("#notchi").hidden) { toggle(false); return; }
    var b = e.target.closest("[role=tab], [role=radio]"), way = { ArrowDown: 1, ArrowUp: -1, ArrowRight: root.dir === "rtl" ? -1 : 1, ArrowLeft: root.dir === "rtl" ? 1 : -1 }[e.key];
    if (!b || !way) return;
    e.preventDefault();
    var row = Array.prototype.slice.call(b.parentNode.querySelectorAll("[role=" + b.getAttribute("role") + "]")), to = row[(row.indexOf(b) + way + row.length) % row.length];
    if (to.dataset.sky) { choose(to.dataset.sky); to.focus(); } else if (to.dataset.leaf) leaf(to.dataset.leaf, true); else show(to.dataset.shot, true);
  });

  draw(); paint(); root.dataset.sky = sky; speak(); choose(sky); water(0);
  strip(); addEventListener("resize", strip); addEventListener("load", strip);

  // The clips come only when they are near, and each plays once when it is seen.
  if (window.IntersectionObserver) {
    var near = new IntersectionObserver(function (es) { es.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add("near"); near.unobserve(e.target); } }); }, { rootMargin: "300px" });
    var seen = new IntersectionObserver(function (es) { es.forEach(function (e) { if (e.isIntersecting) { seen.unobserve(e.target); if (!still.matches) setTimeout(play, 700, e.target); } }); }, { threshold: .8 });
    addEventListener("load", function () { all(".mishmish").forEach(function (m) { near.observe(m); seen.observe(m); }); });
  } else all(".mishmish").forEach(function (m) { m.classList.add("near"); });
  if (!still.matches) setTimeout(function () { $("#hole").classList.add("hint"); }, 1200);
})();
