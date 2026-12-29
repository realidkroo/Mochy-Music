// the wiki: nested sidebar tree (main > submain > sub-submain), breadcrumbs, in-page jump pills, search, code copy/highlight, and interactive module architecture simulators
(function () {
  var pages = Array.prototype.slice.call(document.querySelectorAll(".page"));
  var toc = document.getElementById("toc");
  var next = document.getElementById("next");
  var links = {};
  var linkBranches = {};
  var firstPageOfPath = {};

  // keep every old bookmark and in-app link working cleanly
  var aliases = {
    "modules-weather": "modules-weather",
    "modules-overlay": "modules-weather",
    "modules-opening": "modules-weather--launch-opening",
    "modules-first": "modules-builder",
    "modules-files": "modules-manifest--file-structure",
    "modules-shelves": "modules-manifest--shelves-and-rows",
    "modules-art": "modules-manifest--icon-and-banner",
    "modules-install": "modules-how--adding-updating-and-removing",
    "modules-github": "modules-share--publishing-on-github",
    "modules-fonts": "modules-look--fonts",
    "modules-theme": "modules-look--whole-app-theme",
    "modules-theme-example": "modules-look--example-retrocrt",
    "modules-player-blocks": "modules-player--blocks",
    "modules-player-backgrounds": "modules-player-panels--backgrounds",
    "modules-player-covers": "modules-player--covers-that-move",
    "modules-player-keyframes": "modules-player-motion--keyframes",
    "modules-player-states": "modules-player-motion--states-and-events",
    "modules-player-styles": "modules-player-motion--style-sheets",
    "modules-player-custom": "modules-player-sheets--customise-buttons-and-menu",
    "modules-player-surface": "modules-player-shaders--live-surfaces",
    "modules-players-many": "modules-player-sheets--several-players-and-sub-styles",
    "modules-player-editor": "modules-player-sheets--your-own-editor",
    "modules-player-info": "modules-player-lyrics--live-info-placeholders",
    "modules-scaling": "modules-player--fitting-every-screen",
    "modules-player-example": "modules-player",
    "modules-navbar": "modules-glass--custom-nav-bar",
    "modules-mini": "modules-glass--custom-mini-player",
    "modules-interface-example": "modules-glass--real-example-liquid-glass",
    "modules-page-blocks": "modules-pages--live-media-and-catalog-blocks",
    "modules-custom-settings": "modules-takeover--custom-settings-pages",
    "modules-bubble-and-sheets": "modules-floating--bubble-menu-and-native-sheets",
    "modules-floating-and-sheets": "modules-floating",
    "modules-recreate-app": "modules-takeover",
    "modules-metadata": "modules-lyrics--song-info-providers",
    "modules-zip": "modules-js--zips-with-their-own-code",
    "modules-pack": "packs",
    "packs-modules": "packs-make--bring-modules-along",
    "packs-json": "packs-make--pack-json-reference",
    "modules-sandbox": "modules-trouble--security-and-sandbox",
  };

  function chevronSvg() {
    return '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M6 3.5L10.5 8 6 12.5"/></svg>';
  }

  // build nested sidebar tree: Main (data-group) -> Submain (data-sub) -> Sub-submain (data-sub2)
  var branchMap = {};
  var currentGroup = null;

  function getOrCreateBranch(parentList, key, label) {
    if (branchMap[key]) return branchMap[key];
    var li = document.createElement("li");
    li.className = "toc-branch";
    var btn = document.createElement("button");
    btn.type = "button";
    btn.className = "toc-toggle";
    btn.setAttribute("aria-expanded", "false");
    btn.innerHTML = "<span>" + label + "</span>" + chevronSvg();
    var ul = document.createElement("ul");
    ul.className = "toc-children";
    btn.addEventListener("click", function () {
      var open = li.classList.toggle("open");
      btn.setAttribute("aria-expanded", String(open));
    });
    li.appendChild(btn);
    li.appendChild(ul);
    parentList.appendChild(li);
    var rec = { li: li, btn: btn, ul: ul };
    branchMap[key] = rec;
    return rec;
  }

  pages.forEach(function (page) {
    var grp = page.dataset.group || "";
    var sub = page.dataset.sub || "";
    var sub2 = page.dataset.sub2 || "";

    if (grp && !firstPageOfPath[grp]) firstPageOfPath[grp] = page.id;
    if (sub && !firstPageOfPath[grp + "/" + sub]) firstPageOfPath[grp + "/" + sub] = page.id;
    if (sub2 && !firstPageOfPath[grp + "/" + sub + "/" + sub2]) firstPageOfPath[grp + "/" + sub + "/" + sub2] = page.id;

    if (grp !== currentGroup) {
      currentGroup = grp;
      var head = document.createElement("li");
      head.className = "group";
      head.textContent = grp;
      toc.appendChild(head);
    }

    var targetUl = toc;
    var ownedBranches = [];
    if (sub) {
      var b1 = getOrCreateBranch(toc, grp + "/" + sub, sub);
      ownedBranches.push(b1);
      targetUl = b1.ul;
      if (sub2) {
        var b2 = getOrCreateBranch(b1.ul, grp + "/" + sub + "/" + sub2, sub2);
        ownedBranches.push(b2);
        targetUl = b2.ul;
      }
    }

    var li = document.createElement("li");
    var a = document.createElement("a");
    a.href = "#" + page.id;
    a.innerHTML = page.dataset.title;
    li.appendChild(a);
    targetUl.appendChild(li);
    links[page.id] = a;
    linkBranches[page.id] = ownedBranches;

    // inject breadcrumb trail at the top of nested module pages
    if (grp === "Modules") {
      var nav = document.createElement("div");
      nav.className = "crumbs";
      var parts = [];
      parts.push({ label: "Modules", id: firstPageOfPath[grp] });
      if (sub) parts.push({ label: sub, id: firstPageOfPath[grp + "/" + sub] });
      if (sub2) parts.push({ label: sub2, id: firstPageOfPath[grp + "/" + sub + "/" + sub2] });
      parts.forEach(function (part) {
        if (part.id && part.id !== page.id) {
          var ca = document.createElement("a");
          ca.href = "#" + part.id;
          ca.textContent = part.label;
          nav.appendChild(ca);
        } else {
          var cs = document.createElement("span");
          cs.textContent = part.label;
          nav.appendChild(cs);
        }
        var sep = document.createElement("i");
        sep.textContent = "/";
        nav.appendChild(sep);
      });
      var cur = document.createElement("span");
      cur.innerHTML = page.dataset.title;
      nav.appendChild(cur);
      page.insertBefore(nav, page.firstChild);
    }
  });

  // build an "on this page" strip for pages with 3+ h2 headings
  function slug(text) {
    return text.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "section";
  }
  pages.forEach(function (page) {
    var heads = Array.prototype.slice.call(page.querySelectorAll(":scope > h2"));
    var seen = {};
    heads.forEach(function (h) {
      var base = slug(h.textContent);
      seen[base] = (seen[base] || 0) + 1;
      var secId = page.id + "--" + base + (seen[base] > 1 ? "-" + seen[base] : "");
      if (!h.id) h.id = secId;
    });
    if (heads.length < 3) return;
    var nav = document.createElement("nav");
    nav.className = "onpage";
    nav.setAttribute("aria-label", "On this page");
    var label = document.createElement("small");
    label.textContent = "on this page";
    nav.appendChild(label);
    heads.forEach(function (h) {
      var a = document.createElement("a");
      a.href = "#" + h.id;
      a.className = "press";
      a.textContent = h.textContent;
      a.addEventListener("click", function (e) {
        e.preventDefault();
        h.scrollIntoView({ behavior: still ? "auto" : "smooth", block: "start" });
      });
      nav.appendChild(a);
    });
    var sub = page.querySelector(":scope > .sub") || page.querySelector(":scope > h1");
    if (sub && sub.nextSibling) page.insertBefore(nav, sub.nextSibling);
    else page.appendChild(nav);
  });

  var current = null;
  var leaving = 0;

  function resolveTarget(raw) {
    var clean = (raw || "").trim();
    if (!clean) return { page: pages[0], section: null };
    if (aliases[clean]) clean = aliases[clean];
    var el = document.getElementById(clean);
    if (el && el.classList.contains("page")) return { page: el, section: null };
    if (el) {
      var owner = el.closest(".page");
      if (owner) return { page: owner, section: el };
    }
    if (clean.indexOf("--") > 0) {
      var pagePart = clean.split("--")[0];
      if (aliases[pagePart]) pagePart = aliases[pagePart].split("--")[0];
      var fallbackPage = document.getElementById(pagePart);
      if (fallbackPage && fallbackPage.classList.contains("page")) return { page: fallbackPage, section: null };
    }
    return { page: pages[0], section: null };
  }

  function syncTree(pageId) {
    Object.keys(links).forEach(function (k) { links[k].classList.toggle("on", k === pageId); });
    Object.keys(branchMap).forEach(function (k) {
      branchMap[k].li.classList.remove("has-active");
    });
    var owned = linkBranches[pageId] || [];
    owned.forEach(function (b) {
      b.li.classList.add("has-active");
      b.li.classList.add("open");
      b.btn.setAttribute("aria-expanded", "true");
    });
  }

  function show(id) {
    var resolved = resolveTarget(id);
    var page = resolved.page;
    var section = resolved.section;
    syncTree(page.id);
    if (links[page.id] && links[page.id].scrollIntoView) {
      try { links[page.id].scrollIntoView({ block: "nearest" }); } catch (e) {}
    }
    document.title = page.dataset.title.replace(/&amp;/g, "&") + " · Mochy Music Wiki";
    document.getElementById("side").classList.remove("open");
    document.getElementById("tocToggle").setAttribute("aria-expanded", "false");
    clearTimeout(leaving);
    var old = current;
    current = page;
    if (!old || old === page || still) {
      swap(old, page, section);
      return;
    }
    old.classList.add("leaving");
    leaving = setTimeout(function () { swap(old, page, section); }, 160);
  }

  function swap(old, page, section) {
    pages.forEach(function (p) { p.classList.remove("leaving"); });
    if (old && old !== page) old.classList.remove("on");
    page.classList.add("on");
    page.querySelectorAll("img[loading]").forEach(function (img) { img.loading = "eager"; });
    var i = pages.indexOf(page);
    next.innerHTML = "";
    if (i > 0) next.appendChild(step(pages[i - 1], "previous"));
    else next.appendChild(document.createElement("span"));
    if (i < pages.length - 1) next.appendChild(step(pages[i + 1], "next"));
    next.classList.remove("in");
    void next.offsetWidth;
    next.classList.add("in");
    if (section) {
      requestAnimationFrame(function () { section.scrollIntoView({ behavior: "auto", block: "start" }); });
    } else {
      toTop();
      requestAnimationFrame(toTop);
    }
  }

  function toTop() { window.scrollTo({ top: 0, behavior: "instant" }); }

  function step(page, word) {
    var a = document.createElement("a");
    a.href = "#" + page.id;
    a.className = "press";
    var prefix = page.dataset.sub ? page.dataset.sub + " · " : "";
    a.innerHTML = "<small>" + word + (prefix ? " (" + prefix.slice(0, -3) + ")" : "") + "</small><b>" + page.dataset.title + "</b>";
    return a;
  }

  var still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  window.addEventListener("load", function () { if (!location.hash.includes("--") && window.scrollY < 400) toTop(); });
  window.addEventListener("hashchange", function () { show(location.hash.slice(1)); });
  show(location.hash.slice(1));

  // mobile sidebar toggle
  var burger = document.getElementById("tocToggle");
  burger.addEventListener("click", function () {
    burger.setAttribute("aria-expanded", String(document.getElementById("side").classList.toggle("open")));
  });

  // desktop sidebar fold toggle
  var root = document.documentElement;
  var fold = document.getElementById("sideFold");
  function setFolded(folded) {
    root.classList.toggle("side-folded", folded);
    fold.setAttribute("aria-expanded", String(!folded));
    fold.setAttribute("aria-label", folded ? "Show the sidebar" : "Hide the sidebar");
  }
  setFolded(root.classList.contains("side-folded"));
  fold.addEventListener("click", function () {
    var folded = !root.classList.contains("side-folded");
    setFolded(folded);
    try { localStorage.setItem("wikiSideFolded", folded ? "1" : "0"); } catch (e) {}
  });
  requestAnimationFrame(function () { requestAnimationFrame(function () { root.classList.add("ready"); }); });

  // code highlighting + copy button
  function formatCode(text, isJson) {
    var html = text.replace(/&/g, "&amp;").replace(/</g, "&lt;");
    if (isJson) {
      html = html
        .replace(/("(?:[^"\\]|\\.)*")(\s*:)/g, '<span class="k">$1</span>$2')
        .replace(/:\s*("(?:[^"\\]|\\.)*")/g, function (m, s) { return m.replace(s, '<span class="s">' + s + "</span>"); })
        .replace(/([\[,]\s*)("(?:[^"\\]|\\.)*")/g, '$1<span class="s">$2</span>')
        .replace(/\b(-?\d+(?:\.\d+)?)\b(?![^<]*<\/span>)/g, '<span class="n">$1</span>');
    } else {
      html = html.replace(/(\/\/.*|\/\*.*?\*\/)/g, '<span class="c">$1</span>');
    }
    return html;
  }

  function enhancePre(pre) {
    if (pre.dataset.enhanced) return;
    var code = pre.querySelector("code");
    if (!code) return;
    pre.dataset.enhanced = "1";
    var text = code.textContent;
    code.innerHTML = formatCode(text, code.classList.contains("json"));
    var button = document.createElement("button");
    button.type = "button";
    button.className = "copy press";
    button.textContent = "Copy";
    button.addEventListener("click", function () {
      var curText = code.textContent;
      var done = function () { button.textContent = "Copied!"; setTimeout(function () { button.textContent = "Copy"; }, 1300); };
      if (navigator.clipboard) navigator.clipboard.writeText(curText).then(done, function () {});
    });
    pre.appendChild(button);
  }
  document.querySelectorAll("pre").forEach(enhancePre);

  // search across all pages
  var q = document.getElementById("q");
  var results = document.getElementById("results");
  var index = pages.map(function (p) {
    var headings = Array.prototype.slice.call(p.querySelectorAll("h2, h3")).map(function (h) { return h.textContent.toLowerCase(); }).join(" · ");
    var trail = [p.dataset.group, p.dataset.sub, p.dataset.sub2].filter(Boolean).join(" / ");
    return {
      id: p.id,
      group: trail,
      title: p.dataset.title.replace(/&amp;/g, "&"),
      headings: headings,
      text: p.textContent.replace(/\s+/g, " ").toLowerCase(),
    };
  });
  var picked = 0;
  function search() {
    var term = q.value.trim().toLowerCase();
    if (!term) { results.classList.remove("open"); return; }
    var hits = index.map(function (e) {
      var inTitle = e.title.toLowerCase().indexOf(term) >= 0;
      var inHead = !inTitle && e.headings.indexOf(term) >= 0;
      var at = e.text.indexOf(term);
      if (!inTitle && !inHead && at < 0) return null;
      var snippet = at >= 0 ? "…" + e.text.slice(Math.max(0, at - 30), at + 64) + "…" : "";
      var score = inTitle ? 0 : (inHead ? 1 : 2);
      return { e: e, score: score, snippet: snippet };
    }).filter(Boolean).sort(function (a, b) { return a.score - b.score; }).slice(0, 10);
    picked = 0;
    results.innerHTML = hits.length ? "" : '<a><span>nothing found for that, try another word</span></a>';
    hits.forEach(function (h, i) {
      var a = document.createElement("a");
      a.href = "#" + h.e.id;
      if (i === 0) a.className = "sel";
      var b = document.createElement("b");
      b.textContent = h.e.title;
      if (h.e.group) {
        var em = document.createElement("em");
        em.textContent = h.e.group;
        b.appendChild(em);
      }
      var s = document.createElement("span");
      s.textContent = h.snippet;
      a.appendChild(b);
      a.appendChild(s);
      a.addEventListener("click", function () { results.classList.remove("open"); q.value = ""; });
      results.appendChild(a);
    });
    results.classList.add("open");
  }
  q.addEventListener("input", search);
  q.addEventListener("keydown", function (e) {
    var items = results.querySelectorAll("a[href]");
    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      e.preventDefault();
      picked = (picked + (e.key === "ArrowDown" ? 1 : -1) + items.length) % Math.max(items.length, 1);
      items.forEach(function (a, i) { a.classList.toggle("sel", i === picked); });
    } else if (e.key === "Enter" && items[picked]) {
      location.hash = items[picked].getAttribute("href");
      results.classList.remove("open");
      q.value = "";
      q.blur();
    } else if (e.key === "Escape") {
      results.classList.remove("open");
      q.blur();
    }
  });
  document.addEventListener("keydown", function (e) {
    if (e.key === "/" && document.activeElement !== q) { e.preventDefault(); q.focus(); }
  });
  document.addEventListener("click", function (e) { if (!e.target.closest(".search")) results.classList.remove("open"); });

  // generic option row & switch demos (data saver, settings preview, floating lyrics, bubble menu)
  document.querySelectorAll(".demo-row[data-group]").forEach(function (row) {
    row.addEventListener("click", function (e) {
      var b = e.target.closest(".opt");
      if (!b) return;
      row.querySelectorAll(".opt").forEach(function (o) { o.classList.toggle("on", o === b); });
      if (b.dataset.menuLayout) {
        var mock = document.getElementById("menuDemoMock");
        if (mock) mock.dataset.layout = b.dataset.menuLayout;
      }
      if (b.dataset.floatFill || b.dataset.floatCover) {
        var pill = document.getElementById("floatPill");
        if (pill) {
          if (b.dataset.floatFill) {
            pill.classList.toggle("solid", b.dataset.floatFill === "solid");
            pill.classList.toggle("sharp", b.dataset.floatFill === "sharp");
          }
          if (b.dataset.floatCover) {
            pill.classList.remove("cov-rounded", "cov-square");
            if (b.dataset.floatCover === "rounded") pill.classList.add("cov-rounded");
            if (b.dataset.floatCover === "square") pill.classList.add("cov-square");
          }
        }
      }
    });
  });

  document.querySelectorAll(".switch").forEach(function (s) {
    s.addEventListener("click", function () {
      s.classList.toggle("on");
      if (s.dataset.floatTail !== undefined) {
        var pill = document.getElementById("floatPill");
        if (pill) pill.classList.toggle("tail", s.classList.contains("on"));
      }
      saver();
    });
  });

  function saver() {
    var box = document.getElementById("saverDemo");
    if (!box) return;
    var on = box.querySelector('[data-k="on"]').classList.contains("on");
    var mobile = box.querySelector('[data-k="mobile"]').classList.contains("on");
    var mobileRow = box.querySelector('[data-k="mobile"]').parentNode;
    mobileRow.style.opacity = on ? "1" : "0.4";
    document.getElementById("saverText").textContent = !on
      ? "off : everything plays at the quality you picked."
      : (mobile ? "on mobile data : " : "always : ") + "youtube plays its lightest stream, modules play High insted of lossless, and canvas covers and video backgrounds stay off.";
  }
  saver();

  // =========================================================================
  // 1. INTERACTIVE APP ANATOMY EXPLORER (#anatomySim)
  // =========================================================================
  (function initAnatomy() {
    var rootEl = document.getElementById("anatomySim");
    if (!rootEl) return;

    var VIEWS = {
      shell: {
        zones: [
          { id: "theme", cls: "zone", label: "Whole app theme & font", key: "theme / font / look" },
          { id: "appbg", cls: "zone", label: "App background layer", key: "appBackground" },
          { id: "pages", cls: "zone zone-tall", label: "The screen youre on (home, library, artist, settings)", key: "pages + replaces" },
          { id: "mini", cls: "zone zone-pill", label: "Mini player pill", key: "mini" },
          { id: "bar", cls: "zone zone-bar", label: "Bottom nav bar + glass", key: "bar + glass", isBar: true },
        ],
      },
      player: {
        zones: [
          { id: "pbg", cls: "zone", label: "Player background & layers", key: "player.background" },
          { id: "phead", cls: "zone zone-pill", label: "Top row & chevron menu", key: "header / menuButton / menuStyle" },
          { id: "pcover", cls: "zone zone-cover", label: "Cover, video, canvas or live surface", key: "cover / surface" },
          { id: "plyrics", cls: "zone", label: "Title, artist, lyrics & live info", key: "title / lyrics / {placeholders}" },
          { id: "pctrls", cls: "zone", label: "Progress, volume & controls", key: "progress / controls / button" },
          { id: "psheets", cls: "zone zone-pill", label: "Bottom bar & your own sheets", key: "bottomBar / sheets / openSheet" },
        ],
      },
      overlays: {
        zones: [
          { id: "opening", cls: "zone", label: "Launch scene when app opens", key: "opening / theme.startup" },
          { id: "overlay", cls: "zone", label: "Rain, snow & particle overlays", key: "overlay" },
          { id: "floating", cls: "zone zone-pill", label: "Floating lyrics bubble", key: "floating" },
          { id: "lock", cls: "zone", label: "Lock screen player", key: "lockScreen / lockScreens" },
          { id: "sheet", cls: "zone zone-tall", label: "Native bottom sheets & menus", key: "sheet / menu / sheetPage" },
        ],
      },
      engine: {
        zones: [
          { id: "catalog", cls: "zone", label: "Search, home & whole catalog", key: ".mochypck (CatalogModule)" },
          { id: "streams", cls: "zone", label: "Song streaming servers", key: "GET /search + /stream/{id}" },
          { id: "lyricsmeta", cls: "zone", label: "Lyrics & song info servers", key: "GET /lyrics + /metadata" },
          { id: "audiofx", cls: "zone", label: "Mixer audio effects", key: "audio (.eel / mochy_fx.h)" },
          { id: "js", cls: "zone", label: "JS scripts & code zips", key: "JS Modules / code : module.apk" },
        ],
      },
    };

    var DETAILS = {
      theme: {
        title: "Whole app theme, look & font",
        keys: ["look", "font", "theme"],
        fmt: "zip (or a link if its just look)",
        desc: "changes mochy's own settings like accent color, pure black, cover corners and blur. you can also swap the font everywhere or restyle corners, switches, sliders, tap flicker, cover shaders and screen shaders across the whole app.",
        code: '{\n  "look": { "accentColor": "#f5e27a", "pureBlack": "true" },\n  "font": { "regular": "fonts/Mono.ttf", "scope": "app" },\n  "theme": { "corners": "square", "outline": 2 }\n}',
        href: "#modules-look",
        go: "check out look, fonts & theme",
      },
      appbg: {
        title: "App background",
        keys: ["appBackground", "background"],
        fmt: "zip for shaders, or a link",
        desc: "paints a live backdrop behind mochy's screens (playing cover blur, ambient colors, gradients, images or an agsl shader). mochy's nav bar and glass automaticaly blur whatever you draw back here.",
        code: '"appBackground": {\n  "type": "playingCover",\n  "blur": 48,\n  "dim": 0.5\n}',
        href: "#modules-floating",
        go: "check out floating, sheets & app bg",
      },
      pages: {
        title: "Your own pages & screen takeovers",
        keys: ["pages", "replaces", "inSettings"],
        fmt: "zip or link",
        desc: "add up to 20 pages of your own, or straight up replace home, search, library, artist, album, playlist and settings using real live blocks (songs, playlists, homeFeed, artistBanner, appSetting). mochy keeps escape buttons so nobody gets stuck.",
        code: '"pages": [{\n  "id": "my-album",\n  "replaces": ["album", "playlist"],\n  "blocks": [\n    { "type": "detailHeader" },\n    { "type": "songs", "source": "subject" }\n  ]\n}]',
        href: "#modules-pages",
        go: "check out pages & live blocks",
      },
      mini: {
        title: "Your own mini player",
        keys: ["mini"],
        fmt: "zip or link",
        desc: "swaps out the row inside the mini player pill right next to the cover on phones. it uses the exact same block system as a full player, plus you can tweak the pill height (44 to 72 dp) and side gap (8 to 40 dp).",
        code: '"mini": {\n  "height": 58,\n  "blocks": [\n    { "type": "title", "size": 14 },\n    { "type": "button", "action": "playPause", "size": 34 },\n    { "type": "button", "action": "next", "size": 32 }\n  ]\n}',
        href: "#modules-glass--custom-mini-player",
        go: "check out the mini player",
      },
      bar: {
        title: "Nav bar & glass shader",
        keys: ["bar", "glass"],
        fmt: "zip (shaders need a zip)",
        desc: "glass swaps the agsl shader behind the nav bar, wide bar and mini player (native on android 13+, gles 3.0 fallback on 10 to 12). bar lets you pick up to 7 tabs, custom icons, indicator style, scroll collapse and its own shader.",
        code: '"glass": { "shader": "glass.agsl", "blur": 7, "margin": 22 },\n"bar": {\n  "tabs": ["home", "search", "library", "settings"],\n  "indicator": { "type": "pill" }\n}',
        href: "#modules-glass",
        go: "check out glass, nav bar & mini",
      },
      pbg: {
        title: "Player background & layers",
        keys: ["player.background", "dim"],
        fmt: "zip for shaders or local pics",
        desc: "stack up to 4 background layers behind your player : ambient, blurredCover, coverBlur, liveCover, color, gradient, image or an agsl shader. frosted boxes inside your player blur whatever sits here.",
        code: '"background": [\n  { "type": "blurredCover" },\n  { "type": "gradient", "colors": ["#00000000", "#AA000000"] }\n]',
        href: "#modules-player-panels",
        go: "check out backgrounds & panels",
      },
      phead: {
        title: "Top row, chevron & bubble menu",
        keys: ["header", "menuButton", "menuStyle", "menu"],
        fmt: "zip or link",
        desc: "drop blocks level with the top corner chevron, swap the chevron icon, add up to 10 menu items of your own, and switch the popup menu between stack, pill, card or grid.",
        code: '"menuStyle": { "layout": "grid", "columns": 3, "glass": 20 },\n"menu": [\n  { "title": "Sleep timer", "sheet": "sleepTimer" },\n  { "title": "Output", "sheet": "output" }\n]',
        href: "#modules-player-sheets",
        go: "check out menus, sheets & editor",
      },
      pcover: {
        title: "Cover, video, canvas & live surface",
        keys: ["cover", "surface"],
        fmt: "zip (surface needs signed code)",
        desc: "put album art in any shape or size, play music videos or animated canvas loops over it, spin it like a vinyl, bounce it with the bass, or run a live interactive SurfaceModule canvas.",
        code: '{ "type": "cover", "corner": 24, "media": ["video", "animated"],\n  "states": { "@paused": { "scale": 0.9 } } }',
        href: "#modules-player",
        go: "check out player layout & blocks",
      },
      plyrics: {
        title: "Lyrics, queue & live text info",
        keys: ["lyrics", "queue", "text"],
        fmt: "zip or link",
        desc: "pick expressive lyrics, flowing lines (style flow), full custom keyframes and shaders (style custom) or mochy's own lyrics view (style mochy), plus inline queue lists and live placeholders like {line}, {codec}, {khz}, {next} and {about}.",
        code: '{ "type": "lyrics", "style": "flow", "height": 220,\n  "blur": 3, "sweep": true, "seek": true }',
        href: "#modules-player-lyrics",
        go: "check out lyrics, queue & info",
      },
      pctrls: {
        title: "Progress, controls & animations",
        keys: ["progress", "controls", "volume", "button"],
        fmt: "zip or link",
        desc: "hook any button or box up to 55+ playback controls, 23 native sheets, your own sheets, safe routes or setting toggles. drive keyframes from time, song progress, bass, mid, treble, lyric line or sung word.",
        code: '{ "type": "progress", "style": "thin" },\n{ "type": "controls", "size": 54 },\n{ "type": "button", "sheet": "output" }',
        href: "#modules-player-motion",
        go: "check out motion, keyframes & states",
      },
      psheets: {
        title: "Bottom bar, sheets & sub pages",
        keys: ["bottomBar", "sheets", "lyricsPage", "queuePage"],
        fmt: "zip or link",
        desc: "drop in mochy's cards/pills/volume bottom bar, build up to 12 modal sheets out of player blocks (open them with openSheet), or replace the full screen lyrics and queue pages.",
        code: '"sheets": {\n  "sound": { "look": "own", "height": 0.5, "blocks": [\n    { "type": "volume", "style": "pill" }\n  ] }\n}',
        href: "#modules-player-sheets",
        go: "check out menus, sheets & editor",
      },
      opening: {
        title: "Launch scene when app opens",
        keys: ["opening", "theme.startup"],
        fmt: "zip only",
        desc: "animate up to 14 layered pics around mochy's logo when the app launches (0.6 to 5 seconds, always/daily/off), or use theme.startup for a shader with typed boot lines.",
        code: '"opening": {\n  "seconds": 2.4,\n  "sky": ["#091224", "#1b2d4f"],\n  "layers": [ { "art": "art/sky.webp", "keys": [{ "at": 0, "alpha": 0 }, { "at": 0.4, "alpha": 1 }] } ]\n}',
        href: "#modules-opening",
        go: "check out overlays & openings",
      },
      overlay: {
        title: "Overlays (rain, snow, own pics)",
        keys: ["overlay"],
        fmt: "zip only",
        desc: "run a lil simulation over the whole app : rain, snow, leaves, petals, confetti, bubbles, fireflies or your own sprites. rain can splash on cards and bars, and snow can pile up so people can roll balls and stack a snowman.",
        code: '"overlay": {\n  "kind": "rain",\n  "amount": 0.6,\n  "wind": 60\n}',
        href: "#modules-overlay",
        go: "check out overlays & openings",
      },
      floating: {
        title: "Floating lyrics bubble",
        keys: ["floating"],
        fmt: "zip or link",
        desc: "restyle mochy's floating lyrics pill over other apps : solid or gradient fill, corner rounding, speech tail, cover shape, progress bar colors, text size and android 12+ window blur.",
        code: '"floating": {\n  "bubble": ["#CC161420", "#CC241830"],\n  "corner": 22,\n  "tail": false,\n  "coverShape": "rounded"\n}',
        href: "#modules-floating",
        go: "check out floating, sheets & app bg",
      },
      lock: {
        title: "Lock screen player",
        keys: ["lockScreen", "lockScreens"],
        fmt: "zip or link",
        desc: "uses the exact same player blocks and keyframes to build up to 6 lock screen layouts. mochy automaticaly strips chevron menus, drag handles and sub pages so your lock screen stays safe.",
        code: '"lockScreen": {\n  "id": "minimal-lock",\n  "name": "Minimal Lock",\n  "blocks": [\n    { "type": "cover", "size": 0.6 },\n    { "type": "title" }, { "type": "controls" }\n  ]\n}',
        href: "#modules-player--lock-screen-players",
        go: "check out lock screen players",
      },
      sheet: {
        title: "Native bottom sheets & menus",
        keys: ["sheet", "menu", "sheetPage"],
        fmt: "zip or link",
        desc: "sheet recolors mochy's built in bottom sheets everywhere (clamped to at least 86% opacity so text stays readable). sheetPage pops any of your custom pages inside a bottom sheet.",
        code: '"sheet": {\n  "surface": "#EB15151C",\n  "rowSurface": "#1CFFFFFF",\n  "corner": 28\n}',
        href: "#modules-floating--bubble-menu-and-native-sheets",
        go: "check out native sheets & menus",
      },
      catalog: {
        title: "Whole catalog & online stuff (.mochypck)",
        keys: ["CatalogModule", "CoverModule", "CanvasModule"],
        fmt: ".mochypck (compiled kotlin)",
        desc: "mochy ships offline by default (BYOS). a .mochypck pack bundles kotlin providers for search, home, artist/album/playlist pages, streams, lyrics, covers, animated canvas and account sync.",
        code: '{\n  "id": "example.pack",\n  "providers": [{\n    "id": "example.catalog",\n    "capabilities": ["catalog", "search", "audio"],\n    "entryClass": "com.example.MyCatalog"\n  }]\n}',
        href: "#packs",
        go: "check out module packs",
      },
      streams: {
        title: "HTTP song source (web module)",
        keys: ["resources : search, stream", "domains"],
        fmt: "https server (or local http)",
        desc: "answer three plain GET endpoints (/manifest.json, /search and /stream/{id}). mochy picks the exact studio recording with TrackMatcher and plays it thru audio lab.",
        code: '{\n  "id": "my-flac",\n  "resources": ["search", "stream"],\n  "domains": ["audio.example.org"]\n}',
        href: "#modules-web",
        go: "check out song sources",
      },
      lyricsmeta: {
        title: "Lyrics & song info servers",
        keys: ["resources : lyrics, metadata"],
        fmt: "https server, js script or .mochypck",
        desc: "answer /lyrics with LRC (line synced, word synced, duets, bg vocals) and /metadata with genres, release date, writers, producers, label, coverUrl and what the song is about.",
        code: '{\n  "id": "my-lyrics-info",\n  "resources": ["lyrics", "metadata"]\n}',
        href: "#modules-lyrics",
        go: "check out lyrics & song info",
      },
      audiofx: {
        title: "Mixer audio effects",
        keys: ["audio", ".eel", "mochy_fx.h"],
        fmt: "zip (.eel) or signed code zip (.so)",
        desc: "drop your own DSP effects straight into audio fx -> mixer. anyone can ship sandboxed LiveProg (.eel) scripts with auto sliders and presets. heavy multi channel C++ DSP uses mochy_fx.h.",
        code: '"audio": [{\n  "id": "tape",\n  "name": "Tape Warmth",\n  "script": "dsp/tape.eel"\n}]',
        href: "#modules-audio",
        go: "check out audio fx",
      },
      js: {
        title: "JS scripts & code zips",
        keys: ["searchTracks", "getTrackStreamUrl", "code : module.apk"],
        fmt: ".js file/zip or module.apk in zip",
        desc: "run sandboxed javascript (QuickJS) inside JS Modules with zero server hosting, or pack compiled kotlin against :modules:api inside a reviewed code zip.",
        code: 'module.exports = {\n  async searchTracks(query, limit, ctx) { ... },\n  async getTrackStreamUrl(id, quality, ctx) { ... }\n};',
        href: "#modules-js",
        go: "check out js scripts & code zips",
      },
    };

    var phoneEl = rootEl.querySelector("[data-anat-phone]");
    var inspEl = rootEl.querySelector("[data-anat-insp]");
    var tabBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-anat-view]"));
    var activeView = "shell";
    var activeZone = "bar";

    function renderInspector(zoneId) {
      activeZone = zoneId;
      var d = DETAILS[zoneId];
      if (!d) return;
      Array.prototype.slice.call(phoneEl.querySelectorAll(".zone")).forEach(function (z) {
        z.classList.toggle("on", z.dataset.zone === zoneId);
      });
      var keysHtml = d.keys.map(function (k) { return '<span class="insp-key">' + k + "</span>"; }).join("");
      inspEl.innerHTML =
        '<div class="insp-top"><h4>' + d.title + '</h4><span class="insp-fmt">' + d.fmt + "</span></div>" +
        '<div class="insp-keys">' + keysHtml + "</div>" +
        "<p>" + d.desc + "</p>" +
        '<pre><code class="json">' + d.code.replace(/&/g, "&amp;").replace(/</g, "&lt;") + "</code></pre>" +
        '<a class="insp-go press" href="' + d.href + '">' + d.go + " &rarr;</a>";
      enhancePre(inspEl.querySelector("pre"));
    }

    function renderView(viewKey) {
      activeView = viewKey;
      tabBtns.forEach(function (b) { b.classList.toggle("on", b.dataset.anatView === viewKey); });
      var list = VIEWS[viewKey].zones;
      phoneEl.innerHTML = '<div class="wire-notch"></div>';
      list.forEach(function (z) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = z.cls;
        btn.dataset.zone = z.id;
        if (z.isBar) {
          btn.innerHTML = "<span>Home</span><span>Search</span><span>Library</span><span>Settings</span>";
        } else {
          btn.innerHTML = "<span>" + z.label + "</span><small>" + z.key + "</small>";
        }
        btn.addEventListener("click", function () { renderInspector(z.id); });
        phoneEl.appendChild(btn);
      });
      renderInspector(list[0].id);
    }

    tabBtns.forEach(function (b) {
      b.addEventListener("click", function () { renderView(b.dataset.anatView); });
    });
    renderView("shell");
  })();

  // =========================================================================
  // 2. MODULE BLUEPRINT & FORMAT BUILDER (#builderSim)
  // =========================================================================
  (function initBuilder() {
    var rootEl = document.getElementById("builderSim");
    if (!rootEl) return;

    var picks = Array.prototype.slice.call(rootEl.querySelectorAll("[data-bp]"));
    var metaEl = rootEl.querySelector("[data-bp-meta]");
    var treeEl = rootEl.querySelector("[data-bp-tree]");
    var codeEl = rootEl.querySelector("[data-bp-code]");
    var linksEl = rootEl.querySelector("[data-bp-links]");

    var selected = { look: true };

    function render() {
      picks.forEach(function (p) { p.classList.toggle("on", !!selected[p.dataset.bp]); });
      var keys = Object.keys(selected).filter(function (k) { return selected[k]; });
      if (!keys.length) {
        selected.look = true;
        keys = ["look"];
        picks[0].classList.add("on");
      }

      var isPack = !!selected.pack;
      var isJs = !!selected.js && !isPack;
      var hasHttp = !!(selected.songs || selected.lyrics || selected.meta) && !isPack && !isJs;
      var hasZipAssets = !!(selected.font || selected.glass || selected.audio || selected.player || selected.pages || selected.bar || selected.overlay);

      var pkgTitle = "";
      var pkgDesc = "";
      var treeLines = [];
      var manifest = {};
      var docLinks = [];

      if (isPack) {
        pkgTitle = "Compiled .mochypck pack (kotlin + mochypck CLI)";
        pkgDesc = "go with a .mochypck when you need real kotlin code, a whole catalog, covers, canvas or bundled UI zips.";
        treeLines = [
          "my-pack/",
          "├── pack.json",
          "├── assets/",
          "│   └── icon.png",
          "└── app/ (android module -> app-release.apk)",
          "    └── src/main/",
          "        ├── assets/mochy-domains.txt",
          "        └── kotlin/.../MyProvider.kt",
          "",
          "output : my-pack.mochypck",
        ];
        manifest = {
          id: "you.my_pack",
          name: "My Source Pack",
          version: "1.0.0",
          versionCode: 1,
          author: "you",
          minAppVersion: "10.0.0",
          assetsDir: "assets",
          icon: "icon.png",
          providers: [{
            id: "you.catalog",
            name: "My Catalog",
            capabilities: ["catalog", "search", "audio", "lyrics"],
            entryClass: "com.example.MyProvider",
          }],
        };
        docLinks = [
          { href: "#packs", label: "how packs work" },
          { href: "#packs-make", label: "build a pack" },
        ];
      } else if (isJs) {
        pkgTitle = "JavaScript script for JS Modules (no server needed)";
        pkgDesc = "runs right inside JS Modules in a sandbox. ship one .js file or a .zip with index.json.";
        treeLines = [
          "my-scripts.zip",
          "├── index.json",
          "└── source.js",
        ];
        manifest = {
          "category:music": [{
            id: "my-source",
            name: "My Script Source",
            author: "you",
            version: "1.0",
            download: "source.js",
          }],
        };
        docLinks = [
          { href: "#modules-js", label: "js scripts & code zips" },
          { href: "#modules-test", label: "testing it" },
        ];
      } else {
        if (hasHttp && !hasZipAssets && !selected.look) {
          pkgTitle = "Web module (HTTPS server, people just paste your link)";
          pkgDesc = "serve /manifest.json plus the GET endpoints you picked. no zip needed unless you wanna hand it out as a file too.";
        } else if (hasHttp) {
          pkgTitle = "Hybrid zip + HTTPS server (.mochyymodule.zip)";
          pkgDesc = "your zip holds local stuff (fonts, shaders, layouts) and points to your server with \"url\".";
        } else {
          pkgTitle = "Local zip module (.mochyymodule.zip, 100% offline)";
          pkgDesc = "just plain json and assets unpacked on the phone. no server, no untrusted code.";
        }

        manifest = {
          id: "my-module",
          name: "My Module",
          version: "1.0",
          description: "what this module adds",
          author: "you",
          icon: "icon.png",
        };
        treeLines = [
          hasHttp && !hasZipAssets && !selected.look ? "https://your-server.example/" : "my-module.mochyymodule.zip",
          "├── manifest.json",
          "├── icon.png",
        ];

        if (hasHttp) {
          var res = [];
          if (selected.songs) { res.push("search", "stream"); treeLines.push("├── GET /search?q=...", "├── GET /stream/{id}"); docLinks.push({ href: "#modules-web", label: "song sources" }); }
          if (selected.lyrics) { res.push("lyrics"); treeLines.push("├── GET /lyrics?title=..."); docLinks.push({ href: "#modules-lyrics", label: "lyrics & song info" }); }
          if (selected.meta) { res.push("metadata"); treeLines.push("├── GET /metadata?title=..."); if (!selected.lyrics) docLinks.push({ href: "#modules-lyrics", label: "lyrics & song info" }); }
          if (hasZipAssets || selected.look) manifest.url = "https://your-server.example";
          manifest.resources = res;
          manifest.domains = ["cdn.your-server.example"];
        }
        if (selected.look) {
          manifest.look = { pureBlack: "true", accentColor: "#F5E27A", thumbnailCornerRadius: "12" };
          docLinks.push({ href: "#modules-look", label: "look, fonts & theme" });
        }
        if (selected.font) {
          manifest.font = { regular: "fonts/Main-Regular.ttf", bold: "fonts/Main-Bold.ttf", scope: "app" };
          treeLines.push("├── fonts/Main-Regular.ttf");
          if (!selected.look) docLinks.push({ href: "#modules-look--fonts", label: "fonts" });
        }
        if (selected.player) {
          manifest.player = {
            name: "Clean Player",
            background: { type: "blurredCover" },
            blocks: [
              { type: "space", grow: true },
              { type: "cover", corner: 20, size: 0.78 },
              { type: "title" },
              { type: "artist" },
              { type: "progress" },
              { type: "controls" },
              { type: "space", grow: true },
            ],
          };
          docLinks.push({ href: "#modules-player", label: "player layout & blocks" });
        }
        if (selected.glass) {
          manifest.glass = { shader: "shaders/glass.agsl", blur: 7, margin: 22 };
          treeLines.push("├── shaders/glass.agsl");
          docLinks.push({ href: "#modules-glass", label: "glass, nav bar & mini" });
        }
        if (selected.bar) {
          manifest.bar = { tabs: ["home", "search", "library", "settings"], labels: "selected" };
          if (!selected.glass) docLinks.push({ href: "#modules-glass--custom-nav-bar", label: "custom nav bar" });
        }
        if (selected.pages) {
          manifest.pages = [{
            id: "hub",
            title: "My Page",
            inSettings: true,
            blocks: [{ type: "heading", text: "Hello" }, { type: "songs", source: "recent", layout: "row" }],
          }];
          docLinks.push({ href: "#modules-pages", label: "custom pages" });
        }
        if (selected.overlay) {
          manifest.overlay = { kind: "rain", amount: 0.6 };
          docLinks.push({ href: "#modules-overlay", label: "overlays & openings" });
        }
        if (selected.audio) {
          manifest.audio = [{ id: "warmth", name: "Tape Warmth", script: "dsp/warmth.eel" }];
          treeLines.push("├── dsp/warmth.eel");
          docLinks.push({ href: "#modules-audio", label: "audio fx (.eel)" });
        }
        docLinks.push({ href: "#modules-manifest", label: "manifest.json guide" });
      }

      metaEl.innerHTML = "<b>" + pkgTitle + "</b><span>" + pkgDesc + "</span>";
      treeEl.textContent = treeLines.join("\n");
      var rawJson = JSON.stringify(manifest, null, 2);
      codeEl.innerHTML = formatCode(rawJson, true);
      linksEl.innerHTML = docLinks.map(function (l) {
        return '<a class="press" href="' + l.href + '">' + l.label + " &rarr;</a>";
      }).join("");
    }

    picks.forEach(function (p) {
      p.addEventListener("click", function () {
        var key = p.dataset.bp;
        if (key === "pack" || key === "js") {
          var wasOn = !!selected[key];
          selected = {};
          if (!wasOn) selected[key] = true;
          else selected.look = true;
        } else {
          delete selected.pack;
          delete selected.js;
          selected[key] = !selected[key];
        }
        render();
      });
    });
    render();
  })();

  // =========================================================================
  // 3. RUNTIME PIPELINE SIMULATOR (#pipeSim)
  // =========================================================================
  (function initPipeline() {
    var rootEl = document.getElementById("pipeSim");
    if (!rootEl) return;

    var tabBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-pipe-tab]"));
    var stageEl = rootEl.querySelector("[data-pipe-stage]");
    var activeTab = "songs";

    var songProviders = [
      { id: "custom", name: "My FLAC Server", on: true, outcome: "ok" },
      { id: "mono", name: "Monochrome", on: true, outcome: "ok" },
      { id: "yt", name: "Catalog (YouTube)", on: true, outcome: "ok" },
    ];

    var looks = [
      { id: "glass", name: "Liquid Glass", on: true, sets: { glass: "glass.agsl", bottomBar: "MODULE", accentColor: null, font: null, player: null } },
      { id: "font", name: "Mono Font", on: true, sets: { glass: null, bottomBar: null, accentColor: "#F5E27A", font: "Mono.ttf (app)", player: null } },
      { id: "player", name: "Minimal Player", on: true, sets: { glass: null, bottomBar: null, accentColor: "#FF6B9D", font: null, player: "Minimal" } },
    ];

    var fxState = { enabled: true, bypass: false, overload: false };

    function render() {
      tabBtns.forEach(function (b) { b.classList.toggle("on", b.dataset.pipeTab === activeTab); });
      if (activeTab === "songs") renderSongs();
      else if (activeTab === "looks") renderLooks();
      else renderFx();
    }

    function renderSongs() {
      var html = '<div class="pipe-list">';
      songProviders.forEach(function (p, idx) {
        html +=
          '<div class="pipe-row' + (p.on ? "" : " off") + '">' +
          "<b>" + (idx + 1) + ". " + p.name + "</b>" +
          '<button type="button" class="mini-btn" data-sp-toggle="' + idx + '">' + (p.on ? "on" : "off") + "</button>" +
          '<select data-sp-out="' + idx + '">' +
            '<option value="ok"' + (p.outcome === "ok" ? " selected" : "") + '>200 OK (FLAC 44.1 kHz)</option>' +
            '<option value="404"' + (p.outcome === "404" ? " selected" : "") + '>404 or no match</option>' +
            '<option value="timeout"' + (p.outcome === "timeout" ? " selected" : "") + '>timed out (&gt;12s, waits 10 min)</option>' +
            '<option value="enc"' + (p.outcome === "enc" ? " selected" : "") + '>encrypted stream (skipped)</option>' +
            '<option value="rate"' + (p.outcome === "rate" ? " selected" : "") + '>384 kHz (phone cant decode it)</option>' +
          "</select>" +
          (idx > 0 ? '<button type="button" class="mini-btn" data-sp-up="' + idx + '">move up</button>' : "") +
          "</div>";
      });
      html += '</div><div class="pipe-trace">';
      var won = false;
      songProviders.forEach(function (p) {
        if (won) return;
        if (!p.on) {
          html += '<div class="trace-line"><span class="trace-tag">SKIP</span><span>' + p.name + " is switched off so mochy skips right past it.</span></div>";
          return;
        }
        if (p.outcome === "ok") {
          won = true;
          html += '<div class="trace-line"><span class="trace-tag ok">PLAY</span><span>' + p.name + " -> /search -> TrackMatcher matched -> /stream/{id} -> decoder ok -> plays thru audio lab.</span></div>";
        } else if (p.outcome === "404") {
          html += '<div class="trace-line"><span class="trace-tag warn">NEXT</span><span>' + p.name + " -> didnt find the studio song. trying the next one...</span></div>";
        } else if (p.outcome === "timeout") {
          html += '<div class="trace-line"><span class="trace-tag err">WAIT</span><span>' + p.name + " -> took over 12s (paused for 10 min, or 15s for local http). falling back...</span></div>";
        } else if (p.outcome === "enc") {
          html += '<div class="trace-line"><span class="trace-tag warn">SKIP</span><span>' + p.name + ' -> sent "encrypted" : true (mochy has no keys). falling back...</span></div>';
        } else {
          html += '<div class="trace-line"><span class="trace-tag warn">SKIP</span><span>' + p.name + " -> phone decoder cant play that sample rate (tries lossless once, then falls back).</span></div>";
        }
      });
      if (!won) {
        html += '<div class="trace-line"><span class="trace-tag err">STOP</span><span>none of the active providers gave back a playable stream.</span></div>';
      }
      html += "</div>";
      stageEl.innerHTML = html;

      stageEl.querySelectorAll("[data-sp-toggle]").forEach(function (b) {
        b.addEventListener("click", function () {
          var i = Number(b.dataset.spToggle);
          songProviders[i].on = !songProviders[i].on;
          renderSongs();
        });
      });
      stageEl.querySelectorAll("[data-sp-out]").forEach(function (s) {
        s.addEventListener("change", function () {
          songProviders[Number(s.dataset.spOut)].outcome = s.value;
          renderSongs();
        });
      });
      stageEl.querySelectorAll("[data-sp-up]").forEach(function (b) {
        b.addEventListener("click", function () {
          var i = Number(b.dataset.spUp);
          var tmp = songProviders[i - 1];
          songProviders[i - 1] = songProviders[i];
          songProviders[i] = tmp;
          renderSongs();
        });
      });
    }

    function renderLooks() {
      var html = '<div class="pipe-list">';
      looks.forEach(function (l, idx) {
        var tags = Object.keys(l.sets).filter(function (k) { return l.sets[k]; }).map(function (k) { return k + "=" + l.sets[k]; }).join(", ");
        html +=
          '<div class="pipe-row' + (l.on ? "" : " off") + '">' +
          "<b>#" + (idx + 1) + " " + l.name + "</b>" +
          '<button type="button" class="mini-btn" data-lk-toggle="' + idx + '">' + (l.on ? "on" : "off") + "</button>" +
          (idx > 0 ? '<button type="button" class="mini-btn" data-lk-up="' + idx + '">put on top</button>' : "") +
          '<span style="font-size:12.5px;color:var(--soft)">' + tags + "</span>" +
          "</div>";
      });
      html += "</div>";

      var winners = { glass: "mochy frost", font: "Inter (default)", accentColor: "your own accent", players: [] };
      looks.forEach(function (l) {
        if (!l.on) return;
        if (l.sets.glass && winners.glass === "mochy frost") winners.glass = l.sets.glass + " (from " + l.name + ")";
        if (l.sets.font && winners.font === "Inter (default)") winners.font = l.sets.font + " (from " + l.name + ")";
        if (l.sets.accentColor && winners.accentColor === "your own accent") winners.accentColor = l.sets.accentColor + " (from " + l.name + ")";
        if (l.sets.player) winners.players.push(l.sets.player + " (" + l.name + ")");
      });

      html +=
        '<div class="pipe-trace">' +
        '<div class="trace-line"><span class="trace-tag win">GLASS</span><span>' + winners.glass + "</span></div>" +
        '<div class="trace-line"><span class="trace-tag win">FONT</span><span>' + winners.font + "</span></div>" +
        '<div class="trace-line"><span class="trace-tag win">ACCENT</span><span>' + winners.accentColor + " (if you change it by hand, yours still wins)</span></div>" +
        '<div class="trace-line"><span class="trace-tag ok">PLAYERS</span><span>' + (winners.players.length ? winners.players.join(" + ") + ", players never cover each other in the style picker." : "just built in styles.") + "</span></div>" +
        "</div>";
      stageEl.innerHTML = html;

      stageEl.querySelectorAll("[data-lk-toggle]").forEach(function (b) {
        b.addEventListener("click", function () {
          var i = Number(b.dataset.lkToggle);
          looks[i].on = !looks[i].on;
          if (looks[i].on) {
            var item = looks.splice(i, 1)[0];
            looks.unshift(item);
          }
          renderLooks();
        });
      });
      stageEl.querySelectorAll("[data-lk-up]").forEach(function (b) {
        b.addEventListener("click", function () {
          var i = Number(b.dataset.lkUp);
          var item = looks.splice(i, 1)[0];
          looks.unshift(item);
          renderLooks();
        });
      });
    }

    function renderFx() {
      var html =
        '<div class="pipe-list">' +
          '<div class="pipe-row">' +
            "<b>Audio FX module (.eel)</b>" +
            '<button type="button" class="mini-btn" data-fx="enabled">module : ' + (fxState.enabled ? "on" : "off") + "</button>" +
            '<button type="button" class="mini-btn" data-fx="bypass">bypass : ' + (fxState.bypass ? "bypassed" : "active") + "</button>" +
            '<button type="button" class="mini-btn" data-fx="overload">slow script : ' + (fxState.overload ? "too slow" : "keeping up") + "</button>" +
          "</div>" +
        "</div>" +
        '<div class="pipe-trace">' +
          '<div class="trace-line"><span class="trace-tag ok">INPUT</span><span>decoded audio goes into your mixer bus -> @block / @sample.</span></div>' +
          (!fxState.enabled
            ? '<div class="trace-line"><span class="trace-tag">DRY</span><span>module is off -> dry audio passes straight thru till you flip it back on.</span></div>'
            : fxState.bypass
              ? '<div class="trace-line"><span class="trace-tag">BYPASS</span><span>effect bypassed with a smooth fade so nothing clicks.</span></div>'
              : fxState.overload
                ? '<div class="trace-line"><span class="trace-tag warn">PAUSED</span><span>script couldnt keep up in real time -> mochy auto pauses it with a resume button on its card (no crash).</span></div>'
                : '<div class="trace-line"><span class="trace-tag win">DSP</span><span>LiveProg .eel runs sandboxed (NaN or Inf samples get muted) -> master bus -> output.</span></div>') +
        "</div>";
      stageEl.innerHTML = html;

      stageEl.querySelectorAll("[data-fx]").forEach(function (b) {
        b.addEventListener("click", function () {
          var k = b.dataset.fx;
          fxState[k] = !fxState[k];
          renderFx();
        });
      });
    }

    tabBtns.forEach(function (b) {
      b.addEventListener("click", function () {
        activeTab = b.dataset.pipeTab;
        render();
      });
    });
    render();
  })();

  // =========================================================================
  // 4. PLAYER LAYOUT & STATE SIMULATOR (#playerSim)
  // =========================================================================
  (function initPlayerSim() {
    var rootEl = document.getElementById("playerSim");
    if (!rootEl) return;

    var phoneEl = rootEl.querySelector("[data-pl-phone]");
    var codeEl = rootEl.querySelector("[data-pl-code]");
    var stateBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-pl-state]"));
    var blockBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-pl-block]"));

    var st = { paused: false, lyrics: false, liked: false };
    var bl = { header: true, bottomBar: true, lyricsBlock: true };

    function render() {
      stateBtns.forEach(function (b) { b.classList.toggle("on", !!st[b.dataset.plState]); });
      blockBtns.forEach(function (b) { b.classList.toggle("on", !!bl[b.dataset.plBlock]); });

      var showLyricsView = st.lyrics && bl.lyricsBlock;
      var html = '<div class="pl-handle"></div>';
      if (bl.header) {
        html += '<div class="pl-head"><span>FLAC · 44.1 kHz</span><span class="pl-dotbtn">v</span></div>';
      }
      if (!showLyricsView) {
        html += '<div style="flex:1"></div>';
        html += '<div class="pl-cov' + (st.paused ? " paused" : "") + (st.liked ? " liked" : "") + '">cover' + (st.paused ? " (@paused)" : st.liked ? " (@liked)" : "") + "</div>";
        html += '<div class="pl-meta"><b>Track Title</b><span>Artist Name</span></div>';
      } else {
        html += '<div class="pl-mini-row"><div class="pl-mini-cov"></div><div class="pl-meta"><b>Track Title</b><span>Artist Name</span></div></div>';
        html += '<div class="pl-lyr"><div>last line faded</div><b>line being sung rn</b><div>next line coming up</div></div>';
      }
      html += '<div class="pl-prog"><i></i></div>';
      html += '<div class="pl-ctrls"><span>&lt;&lt;</span><span class="play">' + (st.paused ? "&#9654;" : "||") + "</span><span>&gt;&gt;</span></div>";
      if (bl.bottomBar) {
        html += '<div class="pl-bbar"><div><b>Lyrics</b><span>sung line...</span></div><div><b>Up next</b><span>Next Track</span></div></div>';
      } else {
        html += '<div style="flex:1"></div>';
      }
      phoneEl.innerHTML = html;

      var blocks = [];
      if (!showLyricsView) {
        blocks.push({ type: "space", grow: true });
        blocks.push({
          type: "cover",
          size: 0.8,
          corner: 20,
          when: bl.lyricsBlock ? "!@lyrics" : undefined,
          states: { "@paused": { scale: 0.9, opacity: 0.55 } },
        });
        blocks.push({ type: "title", size: 22, weight: "bold" });
        blocks.push({ type: "artist", size: 15 });
      } else {
        blocks.push({
          type: "row",
          when: "@lyrics",
          gap: 12,
          blocks: [
            { type: "cover", size: 0.18, corner: 10 },
            { type: "column", blocks: [{ type: "title", size: 16 }, { type: "artist", size: 13 }] },
          ],
        });
        blocks.push({ type: "lyrics", style: "flow", height: 220, when: "@lyrics", blur: 3, sweep: true });
      }
      blocks.push({ type: "progress", style: "thin" });
      blocks.push({ type: "controls", size: 54 });
      if (bl.bottomBar) blocks.push({ type: "bottomBar", style: "cards", glass: 20 });

      var obj = {
        name: "Clean Player",
        background: { type: "blurredCover" },
        header: bl.header ? [{ type: "text", text: "{codec} · {khz} kHz", size: 12 }] : undefined,
        blocks: blocks,
      };
      codeEl.innerHTML = formatCode(JSON.stringify(obj, null, 2), true);
    }

    stateBtns.forEach(function (b) {
      b.addEventListener("click", function () {
        st[b.dataset.plState] = !st[b.dataset.plState];
        render();
      });
    });
    blockBtns.forEach(function (b) {
      b.addEventListener("click", function () {
        bl[b.dataset.plBlock] = !bl[b.dataset.plBlock];
        render();
      });
    });
    render();
  })();

  // =========================================================================
  // 5. BOTTOM CHROME & GLASS SIMULATOR (#chromeSim)
  // =========================================================================
  (function initChromeSim() {
    var rootEl = document.getElementById("chromeSim");
    if (!rootEl) return;

    var stageEl = rootEl.querySelector("[data-ch-stage]");
    var noteEl = rootEl.querySelector("[data-ch-note]");
    var matBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-ch-mat]"));
    var modeBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-ch-mode]"));
    var mat = "frost";
    var mode = "expanded";

    function render() {
      matBtns.forEach(function (b) { b.classList.toggle("on", b.dataset.chMat === mat); });
      modeBtns.forEach(function (b) { b.classList.toggle("on", b.dataset.chMode === mode); });
      var cls = mat === "glass" ? "chrome-mat-glass" : mat === "fb" ? "chrome-mat-fb" : "chrome-mat-frost";

      if (mode === "expanded") {
        stageEl.innerHTML =
          '<div class="chrome-bg-lines"><i></i><i></i><i></i></div>' +
          '<div class="chrome-pill ' + cls + '"><span>Cover · Song Title, Artist</span><span>&lt;&lt; &nbsp;||&nbsp; &gt;&gt;</span></div>' +
          '<div class="chrome-pill ' + cls + '"><span style="color:var(--yellow)">Home</span><span>Search</span><span>Library</span><span>Settings</span></div>';
      } else {
        stageEl.innerHTML =
          '<div class="chrome-bg-lines"><i></i><i></i><i></i></div>' +
          '<div class="chrome-row">' +
            '<div class="chrome-orb ' + cls + '" style="color:var(--yellow)">Home</div>' +
            '<div class="chrome-pill ' + cls + '" style="flex:1"><span>Inline mini capsule</span><span>||</span></div>' +
            '<div class="chrome-orb ' + cls + '">Find</div>' +
          "</div>";
      }

      var notes = {
        frost: "mochy's default frost (bottomBar : FROSTED). runs natively on android 12+.",
        glass: "your own agsl glass (glass.agsl). runs natively on android 13+, and automaticaly falls back to gles 3.0 + dual kawase on android 10 to 12.",
        fb: "android 7 to 9 fallback (glass.fallback tint, rim and sheen). zero backdrop capture overhead on older phones.",
      };
      noteEl.textContent = notes[mat] + (mode === "collapsed" ? " scroll collapse is on (bar.collapse.onScroll + mergeMini + standalone)." : "");
    }

    matBtns.forEach(function (b) { b.addEventListener("click", function () { mat = b.dataset.chMat; render(); }); });
    modeBtns.forEach(function (b) { b.addEventListener("click", function () { mode = b.dataset.chMode; render(); }); });
    render();
  })();

  // =========================================================================
  // 6. HTTP PROVIDER REQUEST / RESPONSE TRACER (#httpSim)
  // =========================================================================
  (function initHttpTracer() {
    var rootEl = document.getElementById("httpSim");
    if (!rootEl) return;

    var tabBtns = Array.prototype.slice.call(rootEl.querySelectorAll("[data-http-sc]"));
    var reqEl = rootEl.querySelector("[data-http-req]");
    var resEl = rootEl.querySelector("[data-http-res]");
    var stepsEl = rootEl.querySelector("[data-http-steps]");

    var SCENARIOS = {
      stream: {
        req: "GET /search?q=benny%20blanco%20eastside&title=Eastside&artist=benny%20blanco&quality=LOSSLESS\nAccept: application/json\nUser-Agent: Mochy",
        res: '{\n  "tracks": [{\n    "id": "123",\n    "title": "Eastside",\n    "artist": "benny blanco, Halsey, Khalid",\n    "duration": 173,\n    "isrc": "USUM71809132"\n  }]\n}\n\n// then GET /stream/123?quality=LOSSLESS ->\n{\n  "url": "https://audio.example.org/123.flac",\n  "codec": "flac",\n  "quality": "LOSSLESS",\n  "sampleRate": 44100,\n  "bitDepth": 16\n}',
        steps: [
          { tag: "ok", lbl: "HOST", text: "audio.example.org is listed in manifest.domains so mochy lets it thru over https." },
          { tag: "ok", lbl: "MATCH", text: "TrackMatcher checks title, main artist, isrc and length (173s) so remixes or live cuts dont sneak in." },
          { tag: "win", lbl: "PLAY", text: "phone can decode 44.1 kHz 16 bit flac -> streams with seeking and all your audio lab effects still on." },
        ],
      },
      atmos: {
        req: "GET /search?q=artist%20track&quality=LOSSLESS&atmos=auto\nAccept: application/json",
        res: '{\n  "tracks": [\n    { "id": "s1", "title": "Track", "artist": "Artist", "duration": 210 },\n    { "id": "a1", "title": "Track", "artist": "Artist", "duration": 210, "atmos": true, "audioMode": "DOLBY_ATMOS" }\n  ]\n}',
        steps: [
          { tag: "ok", lbl: "DECODER", text: "mochy only sends atmos=auto when the phone actualy has an E-AC-3 JOC or E-AC-3 decoder." },
          { tag: "win", lbl: "PICK", text: "with dolby atmos turned on, mochy picks row a1 (atmos : true) and badges it DOLBY ATMOS." },
          { tag: "warn", lbl: "STEREO", text: "with stereo picked, it goes with row s1 insted." },
        ],
      },
      lyrics: {
        req: "GET /lyrics?title=Eastside&artist=benny%20blanco%2C%20Halsey&album=Eastside&duration=173&isrc=USUM71809132",
        res: '{\n  "syncedLyrics": "[00:12.34]<00:12.34> When <00:12.60> I <00:12.82> was <00:13.05> young"\n}',
        steps: [
          { tag: "ok", lbl: "RACE", text: "mochy asks all your active lyrics sources at the same time." },
          { tag: "win", lbl: "GRADE", text: "word synced (<mm:ss.xx>) beats line synced ([mm:ss.xx]) beats plainLyrics." },
        ],
      },
      blocked: {
        req: "GET /stream/123 -> returns url : https://unlisted-cdn.example/123.flac",
        res: '{\n  "url": "https://unlisted-cdn.example/123.flac",\n  "codec": "flac"\n}',
        steps: [
          { tag: "err", lbl: "403", text: "unlisted-cdn.example isnt your server host and isnt in manifest.domains -> blocked by ModuleUrlGuard." },
          { tag: "warn", lbl: "FIX", text: 'add "unlisted-cdn.example" to "domains" in manifest.json (exact https hostnames, no wildcards).' },
        ],
      },
    };

    function render(key) {
      tabBtns.forEach(function (b) { b.classList.toggle("on", b.dataset.httpSc === key); });
      var sc = SCENARIOS[key];
      reqEl.textContent = sc.req;
      resEl.innerHTML = formatCode(sc.res, true);
      stepsEl.innerHTML = sc.steps.map(function (s) {
        return '<div class="trace-line"><span class="trace-tag ' + s.tag + '">' + s.lbl + "</span><span>" + s.text + "</span></div>";
      }).join("");
    }

    tabBtns.forEach(function (b) {
      b.addEventListener("click", function () { render(b.dataset.httpSc); });
    });
    render("stream");
  })();
})();
