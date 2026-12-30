(function () {
  "use strict";

  var MAX_COLS = 120;
  var EST_ROW_HEIGHT_PX = 31;
  var VIRT_OVERSCAN = 20;

  var params = new URLSearchParams(window.location.search);
  var initialTheme = params.get("theme") || "white_auto";
  var docFile = params.get("file") || "current.xlsx";
  var ext = docFile.split(".").pop().toLowerCase();
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (initialTheme === "dark" || initialTheme === "oled") {
    document.documentElement.classList.add("dark");
  } else if (initialTheme === "white_auto") {
    document.documentElement.classList.add("white-desk");
  }

  var statusEl = document.getElementById("status");
  var tabsBarEl = document.getElementById("tabs-bar");
  var metaEl = document.getElementById("sheet-meta");
  var titleEl = document.getElementById("sheet-title");
  var countEl = document.getElementById("sheet-count");
  var cardEl = document.getElementById("table-card");
  var theadEl = document.getElementById("sheet-thead");
  var tbodyEl = document.getElementById("sheet-tbody");

  var worker = null;
  var fallbackWorkbook = null;
  var sheetNames = [];
  var activeSheetIdx = 0;
  var activeRows = [];
  var activeColCount = 0;
  var activeMerges = [];
  var lastWindowStart = -1;
  var lastWindowEnd = -1;
  var skipMap = Object.create(null);
  var spanMap = Object.create(null);
  var pendingScrollRaf = 0;

  function notifyReady(count) {
    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady(Math.max(1, count || 1));
    }
  }

  function notifyError(msg) {
    statusEl.textContent = msg;
    statusEl.classList.remove("hidden");
    if (window.AndroidBridge && window.AndroidBridge.onError) {
      window.AndroidBridge.onError(String(msg || "Could not render spreadsheet."));
    }
  }

  function notifyPage(p) {
    if (window.AndroidBridge && window.AndroidBridge.onPageChanged) {
      window.AndroidBridge.onPageChanged(Math.max(1, p));
    }
  }

  function escapeHtml(s) {
    return String(s)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function colLabel(idx) {
    var n = idx;
    var out = "";
    do {
      out = String.fromCharCode(65 + (n % 26)) + out;
      n = Math.floor(n / 26) - 1;
    } while (n >= 0);
    return out;
  }

  function decodeCsvBuffer(buf) {
    return window.decodeCsvBuffer(buf);
  }

  function buildMergeMaps(merges) {
    skipMap = Object.create(null);
    spanMap = Object.create(null);
    if (!merges) return;
    for (var i = 0; i < merges.length; i++) {
      var m = merges[i];
      var r0 = m.s.r, c0 = m.s.c;
      var rs = Math.max(1, m.e.r - m.s.r + 1);
      var cs = Math.max(1, m.e.c - m.s.c + 1);
      if (rs === 1 && cs === 1) continue;
      spanMap[r0 + "," + c0] = { rs: rs, cs: cs };
      for (var r = r0; r < r0 + rs; r++) {
        for (var c = c0; c < c0 + cs; c++) {
          if (r !== r0 || c !== c0) {
            skipMap[r + "," + c] = true;
          }
        }
      }
    }
  }

  function updateMeta(visStart, visEnd) {
    var name = sheetNames[activeSheetIdx] || "Sheet";
    titleEl.textContent = name;
    var total = activeRows.length;
    var colNote = activeColCount > MAX_COLS ? (" (first " + MAX_COLS + " cols)") : "";
    if (total === 0) {
      countEl.textContent = "Empty sheet";
    } else if (total > 80) {
      countEl.textContent = "Rows " + (visStart + 1) + "–" + visEnd + " of " + total + " × " + Math.min(activeColCount, MAX_COLS) + " cols" + colNote;
    } else {
      countEl.textContent = total + " row" + (total === 1 ? "" : "s") + " × " + Math.min(activeColCount, MAX_COLS) + " col" + (Math.min(activeColCount, MAX_COLS) === 1 ? "" : "s") + colNote;
    }
  }

  function computeVisibleRowRange() {
    var total = activeRows.length;
    if (total <= 90) {
      return { start: 0, end: total };
    }
    var cardRect = cardEl.getBoundingClientRect();
    var viewTop = Math.max(0, -cardRect.top);
    var viewBottom = Math.max(viewTop + window.innerHeight, window.innerHeight - cardRect.top);
    var firstVis = Math.max(0, Math.floor(viewTop / EST_ROW_HEIGHT_PX) - VIRT_OVERSCAN);
    var lastVis = Math.min(total, Math.ceil(viewBottom / EST_ROW_HEIGHT_PX) + VIRT_OVERSCAN);
    if (lastVis <= firstVis) {
      lastVis = Math.min(total, firstVis + 45);
    }
    return { start: firstVis, end: lastVis };
  }

  function renderVirtualRows(forceRedraw) {
    var total = activeRows.length;
    var colsToShow = Math.max(1, Math.min(activeColCount, MAX_COLS));
    if (total === 0) {
      tbodyEl.innerHTML = "<tr><td colspan=\"" + (colsToShow + 1) + "\">(This sheet is empty.)</td></tr>";
      lastWindowStart = 0;
      lastWindowEnd = 0;
      updateMeta(0, 0);
      return;
    }

    var range = computeVisibleRowRange();
    if (!forceRedraw && range.start === lastWindowStart && range.end === lastWindowEnd) {
      return;
    }
    lastWindowStart = range.start;
    lastWindowEnd = range.end;

    var topSpacerPx = range.start * EST_ROW_HEIGHT_PX;
    var bottomSpacerPx = Math.max(0, (total - range.end) * EST_ROW_HEIGHT_PX);
    var colSpanAll = colsToShow + 1;
    var html = [];

    if (topSpacerPx > 0) {
      html.push("<tr class=\"virt-spacer\"><td colspan=\"" + colSpanAll + "\" style=\"height:" + topSpacerPx + "px\"></td></tr>");
    }

    for (var r = range.start; r < range.end; r++) {
      var row = activeRows[r] || [];
      var rowClass = (r === 0) ? " class=\"header-row\"" : "";
      html.push("<tr" + rowClass + "><td class=\"row-idx\">" + (r + 1) + "</td>");
      for (var c = 0; c < colsToShow; c++) {
        var key = r + "," + c;
        if (skipMap[key]) continue;
        var val = (c < row.length && row[c] !== null && row[c] !== undefined) ? row[c] : "";
        var text = String(val);
        var trimmed = text.trim();
        var isNum = typeof val === "number" || (/^-?[\d,]+(\.\d+)?%?$/.test(trimmed) && trimmed.length > 0 && trimmed.length <= 18);
        var attrs = isNum ? " class=\"num\"" : "";
        var sp = spanMap[key];
        if (sp) {
          var clippedRs = Math.min(sp.rs, Math.max(1, range.end - r));
          if (clippedRs > 1) attrs += " rowspan=\"" + clippedRs + "\"";
          if (sp.cs > 1) attrs += " colspan=\"" + sp.cs + "\"";
        }
        html.push("<td" + attrs + ">" + escapeHtml(text) + "</td>");
      }
      html.push("</tr>");
    }

    if (bottomSpacerPx > 0) {
      html.push("<tr class=\"virt-spacer\"><td colspan=\"" + colSpanAll + "\" style=\"height:" + bottomSpacerPx + "px\"></td></tr>");
    }

    var safeChunk = DOMPurify.sanitize("<table><tbody>" + html.join("") + "</tbody></table>", {
      ALLOWED_TAGS: ["table", "tbody", "tr", "td"],
      ALLOWED_ATTR: ["class", "rowspan", "colspan", "style"]
    });
    var tmp = document.createElement("div");
    tmp.innerHTML = safeChunk;
    var parsedTbody = tmp.querySelector("tbody");
    tbodyEl.innerHTML = parsedTbody ? parsedTbody.innerHTML : "";
    updateMeta(range.start, range.end);
  }

  function applySheetData(index, rows, colCount, merges) {
    activeSheetIdx = index;
    var buttons = tabsBarEl.querySelectorAll(".sheet-tab");
    for (var i = 0; i < buttons.length; i++) {
      buttons[i].classList.toggle("active", i === index);
    }

    activeRows = rows || [];
    activeColCount = colCount || 0;
    if (activeColCount === 0 && activeRows.length > 0) activeColCount = 1;
    activeMerges = merges || [];
    buildMergeMaps(activeMerges);

    var colsToShow = Math.min(activeColCount, MAX_COLS);
    var headParts = ["<tr><th class=\"row-idx\">#</th>"];
    for (var c = 0; c < colsToShow; c++) {
      headParts.push("<th>" + colLabel(c) + "</th>");
    }
    headParts.push("</tr>");
    theadEl.innerHTML = DOMPurify.sanitize("<table><thead>" + headParts.join("") + "</thead></table>", {
      ALLOWED_TAGS: ["table", "thead", "tr", "th"],
      ALLOWED_ATTR: ["class"]
    }).replace(/^.*<thead>|<\/thead>.*$/g, "");

    lastWindowStart = -1;
    lastWindowEnd = -1;
    document.getElementById("table-scroll").scrollLeft = 0;
    window.scrollTo(0, 0);
    renderVirtualRows(true);
    notifyPage(index + 1);
  }

  function requestSheet(index) {
    var safeIdx = Math.max(0, Math.min(sheetNames.length - 1, index));
    if (worker) {
      countEl.textContent = "Loading sheet…";
      worker.postMessage({ type: "loadSheet", index: safeIdx });
    } else if (fallbackWorkbook) {
      var name = sheetNames[safeIdx];
      var sheet = fallbackWorkbook.Sheets[name];
      var rows = XLSX.utils.sheet_to_json(sheet, { header: 1, raw: false, defval: "" }) || [];
      var colCount = 0;
      for (var r = 0; r < rows.length; r++) {
        if (rows[r] && rows[r].length > colCount) colCount = rows[r].length;
      }
      applySheetData(safeIdx, rows, colCount, sheet["!merges"] || []);
    }
  }

  function buildTabs() {
    tabsBarEl.innerHTML = "";
    if (sheetNames.length <= 1) {
      tabsBarEl.classList.add("hidden");
      return;
    }
    for (var i = 0; i < sheetNames.length; i++) {
      (function (idx) {
        var btn = document.createElement("button");
        btn.type = "button";
        btn.className = "sheet-tab" + (idx === 0 ? " active" : "");
        btn.setAttribute("role", "tab");
        btn.textContent = sheetNames[idx];
        btn.addEventListener("click", function () {
          requestSheet(idx);
        });
        tabsBarEl.appendChild(btn);
      })(i);
    }
    tabsBarEl.classList.remove("hidden");
  }

  window.addEventListener("scroll", function () {
    if (activeRows.length <= 90) return;
    if (!pendingScrollRaf) {
      pendingScrollRaf = window.requestAnimationFrame(function () {
        pendingScrollRaf = 0;
        renderVirtualRows(false);
      });
    }
  }, { passive: true });

  window.addEventListener("resize", function () {
    renderVirtualRows(true);
  });

  async function runFallbackMainThread() {
    try {
      if (typeof window.XLSX === "undefined" || typeof window.DOMPurify === "undefined") {
        throw new Error("Offline spreadsheet libraries failed to load.");
      }
      var resp = await fetch(docUrl);
      if (!resp.ok) {
        throw new Error("Could not read spreadsheet (HTTP " + resp.status + ").");
      }
      var buffer = await resp.arrayBuffer();
      if (!buffer || buffer.byteLength === 0) {
        throw new Error("This spreadsheet file is empty.");
      }

      if (ext === "csv" || ext === "tsv") {
        var text = decodeCsvBuffer(buffer);
        var fsSep = ext === "tsv" ? "\t" : undefined;
        fallbackWorkbook = XLSX.read(text, { type: "string", FS: fsSep, raw: false });
      } else {
        fallbackWorkbook = XLSX.read(new Uint8Array(buffer), { type: "array", cellDates: true });
      }

      sheetNames = fallbackWorkbook.SheetNames || [];
      if (sheetNames.length === 0) {
        throw new Error("No sheets found in this file.");
      }

      statusEl.classList.add("hidden");
      metaEl.classList.remove("hidden");
      cardEl.classList.remove("hidden");
      buildTabs();
      requestSheet(0);
      notifyReady(sheetNames.length);
      window.setReaderTheme(initialTheme);
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not open this spreadsheet. It may be encrypted or damaged.";
      notifyError(msg);
    }
  }

  function run() {
    if (typeof window.DOMPurify === "undefined") {
      notifyError("Offline spreadsheet purifier failed to load.");
      return;
    }

    if (typeof window.Worker === "function") {
      try {
        var w = new Worker("https://appassets.androidplatform.net/assets/viewer/sheet-worker.js");
        var workerFailedBeforeOpen = true;
        w.onmessage = function (ev) {
          var msg = ev.data || {};
          if (msg.type === "opened") {
            workerFailedBeforeOpen = false;
            sheetNames = msg.sheetNames || [];
            statusEl.classList.add("hidden");
            metaEl.classList.remove("hidden");
            cardEl.classList.remove("hidden");
            buildTabs();
            applySheetData(msg.index || 0, msg.rows || [], msg.colCount || 0, msg.merges || []);
            notifyReady(sheetNames.length);
            window.setReaderTheme(initialTheme);
          } else if (msg.type === "sheetLoaded") {
            applySheetData(msg.index || 0, msg.rows || [], msg.colCount || 0, msg.merges || []);
          } else if (msg.type === "error") {
            notifyError(msg.message || "Could not open this spreadsheet.");
          }
        };
        w.onerror = function () {
          try { w.terminate(); } catch (_e) {}
          worker = null;
          if (workerFailedBeforeOpen) {
            runFallbackMainThread();
          } else {
            notifyError("Spreadsheet worker stopped unexpectedly.");
          }
        };
        worker = w;
        w.postMessage({ type: "open", docUrl: docUrl, ext: ext });
        return;
      } catch (_workerInitErr) {
        worker = null;
      }
    }

    runFallbackMainThread();
  }

  window.setReaderTheme = function (mode) {
    document.documentElement.classList.remove("dark", "sepia", "oled", "white-desk");
    var bg = "#E9EEF7";
    if (mode === "white_auto") {
      document.documentElement.classList.add("white-desk");
      bg = "#0A0F22";
    } else if (mode === "dark") {
      document.documentElement.classList.add("dark");
      bg = "#0A0F22";
    } else if (mode === "oled") {
      document.documentElement.classList.add("dark", "oled");
      bg = "#000000";
    } else if (mode === "sepia") {
      document.documentElement.classList.add("sepia");
      bg = "#EFE5D3";
    }
    document.documentElement.style.background = bg;
    document.body.style.background = bg;
    if (cardEl) {
      cardEl.style.filter = (mode === "sepia") ? "sepia(0.24) brightness(0.97)" : "";
    }
  };

  window.jumpToPage = function (page) {
    if (!sheetNames || sheetNames.length === 0) return;
    var targetIdx = Math.max(0, Math.min(sheetNames.length - 1, (parseInt(page, 10) || 1) - 1));
    if (targetIdx !== activeSheetIdx) {
      requestSheet(targetIdx);
    } else {
      window.scrollTo({ top: 0, behavior: "smooth" });
    }
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", run);
  } else {
    run();
  }
})();
