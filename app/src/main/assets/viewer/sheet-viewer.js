(function () {
  "use strict";

  var FIRST_ROW_CHUNK = 150;
  var ROW_CHUNK = 250;
  var MAX_COLS = 120;

  var params = new URLSearchParams(window.location.search);
  var isDark = params.get("theme") === "dark";
  var docFile = params.get("file") || "current.xlsx";
  var ext = docFile.split(".").pop().toLowerCase();
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (isDark) document.documentElement.classList.add("dark");

  var statusEl = document.getElementById("status");
  var tabsBarEl = document.getElementById("tabs-bar");
  var metaEl = document.getElementById("sheet-meta");
  var titleEl = document.getElementById("sheet-title");
  var countEl = document.getElementById("sheet-count");
  var cardEl = document.getElementById("table-card");
  var theadEl = document.getElementById("sheet-thead");
  var tbodyEl = document.getElementById("sheet-tbody");
  var loadMoreWrap = document.getElementById("load-more-wrap");
  var loadMoreBtn = document.getElementById("load-more-btn");

  var workbook = null;
  var sheetNames = [];
  var activeSheetIdx = 0;
  var activeRows = [];
  var activeColCount = 0;
  var activeMerges = [];
  var renderedRowCount = 0;
  var skipMap = Object.create(null);
  var spanMap = Object.create(null);
  var didFinish = false;

  function notifyReady(count) {
    didFinish = true;
    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady(Math.max(1, count || 1));
    }
  }

  function notifyError(msg) {
    if (didFinish) return;
    didFinish = true;
    var text = String(msg || "Could not render spreadsheet.");
    if (statusEl) {
      statusEl.textContent = text;
      statusEl.classList.remove("hidden");
    }
    if (window.AndroidBridge && window.AndroidBridge.onError) {
      window.AndroidBridge.onError(text);
    }
  }

  window.addEventListener("error", function (ev) {
    if (!didFinish) {
      notifyError((ev && ev.message) ? ev.message : "Spreadsheet viewer script error.");
    }
  });
  window.addEventListener("unhandledrejection", function (ev) {
    if (!didFinish) {
      var reason = ev && ev.reason;
      notifyError((reason && reason.message) ? reason.message : "Could not render spreadsheet.");
    }
  });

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
    var u8 = new Uint8Array(buf);
    if (u8.length >= 3 && u8[0] === 0xEF && u8[1] === 0xBB && u8[2] === 0xBF) {
      return new TextDecoder("utf-8").decode(u8.subarray(3));
    }
    if (u8.length >= 2 && u8[0] === 0xFF && u8[1] === 0xFE) {
      return new TextDecoder("utf-16le").decode(u8.subarray(2));
    }
    if (u8.length >= 2 && u8[0] === 0xFE && u8[1] === 0xFF) {
      return new TextDecoder("utf-16be").decode(u8.subarray(2));
    }
    // Heuristic for BOM-less UTF-16LE/BE
    var sampleLen = Math.min(u8.length, 200);
    if (sampleLen >= 8) {
      var evenZero = 0, oddZero = 0;
      for (var i = 0; i < sampleLen; i++) {
        if (u8[i] === 0) {
          if (i % 2 === 0) evenZero++; else oddZero++;
        }
      }
      var pairs = sampleLen / 2;
      if (oddZero > pairs * 0.35 && evenZero < pairs * 0.1) {
        return new TextDecoder("utf-16le").decode(u8);
      }
      if (evenZero > pairs * 0.35 && oddZero < pairs * 0.1) {
        return new TextDecoder("utf-16be").decode(u8);
      }
    }
    return new TextDecoder("utf-8").decode(u8);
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

  function updateMeta() {
    var name = sheetNames[activeSheetIdx] || "Sheet";
    titleEl.textContent = name;
    var total = activeRows.length;
    var colNote = activeColCount > MAX_COLS ? (" (first " + MAX_COLS + " cols)") : "";
    if (total === 0) {
      countEl.textContent = "Empty sheet";
    } else if (renderedRowCount < total) {
      countEl.textContent = "Showing " + renderedRowCount + " of " + total + " rows" + colNote;
    } else {
      countEl.textContent = total + " row" + (total === 1 ? "" : "s") + " × " + Math.min(activeColCount, MAX_COLS) + " col" + (Math.min(activeColCount, MAX_COLS) === 1 ? "" : "s") + colNote;
    }
  }

  function appendNextChunk() {
    var total = activeRows.length;
    if (renderedRowCount >= total) {
      loadMoreWrap.classList.add("hidden");
      return;
    }
    var chunkSize = (renderedRowCount === 0) ? FIRST_ROW_CHUNK : ROW_CHUNK;
    var end = Math.min(total, renderedRowCount + chunkSize);
    var colsToShow = Math.min(activeColCount, MAX_COLS);
    var html = [];

    for (var r = renderedRowCount; r < end; r++) {
      var row = activeRows[r] || [];
      var rowClass = (r === 0) ? " class=\"header-row\"" : "";
      html.push("<tr" + rowClass + "><td class=\"row-idx\">" + (r + 1) + "</td>");
      for (var c = 0; c < colsToShow; c++) {
        var key = r + "," + c;
        if (skipMap[key]) continue;
        var val = (c < row.length && row[c] !== null && row[c] !== undefined) ? row[c] : "";
        var text = String(val);
        var isNum = typeof val === "number" || (/^-?[\d,]+(\.\d+)?%?$/.test(text.trim()) && text.trim().length > 0 && text.trim().length <= 18);
        var attrs = isNum ? " class=\"num\"" : "";
        var sp = spanMap[key];
        if (sp) {
          if (sp.rs > 1) attrs += " rowspan=\"" + sp.rs + "\"";
          if (sp.cs > 1) attrs += " colspan=\"" + sp.cs + "\"";
        }
        html.push("<td" + attrs + ">" + escapeHtml(text) + "</td>");
      }
      html.push("</tr>");
    }

    var safeChunk = DOMPurify.sanitize("<table><tbody>" + html.join("") + "</tbody></table>", {
      ALLOWED_TAGS: ["table", "tbody", "tr", "td"],
      ALLOWED_ATTR: ["class", "rowspan", "colspan"]
    });
    var tmp = document.createElement("div");
    tmp.innerHTML = safeChunk;
    var trs = tmp.querySelectorAll("tr");
    var frag = document.createDocumentFragment();
    for (var i = 0; i < trs.length; i++) {
      frag.appendChild(trs[i]);
    }
    tbodyEl.appendChild(frag);
    renderedRowCount = end;

    if (renderedRowCount < total) {
      var remaining = total - renderedRowCount;
      loadMoreBtn.textContent = "Load more rows (" + remaining + " remaining)";
      loadMoreWrap.classList.remove("hidden");
    } else {
      loadMoreWrap.classList.add("hidden");
    }
    updateMeta();
  }

  function renderSheet(index) {
    activeSheetIdx = index;
    var buttons = tabsBarEl.querySelectorAll(".sheet-tab");
    for (var i = 0; i < buttons.length; i++) {
      buttons[i].classList.toggle("active", i === index);
    }

    var name = sheetNames[index];
    var sheet = workbook.Sheets[name];
    activeRows = XLSX.utils.sheet_to_json(sheet, { header: 1, raw: false, defval: "" }) || [];
    activeColCount = 0;
    for (var r = 0; r < activeRows.length; r++) {
      if (activeRows[r] && activeRows[r].length > activeColCount) {
        activeColCount = activeRows[r].length;
      }
    }
    if (activeColCount === 0 && activeRows.length > 0) activeColCount = 1;
    activeMerges = sheet["!merges"] || [];
    buildMergeMaps(activeMerges);

    // Build column header row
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

    tbodyEl.innerHTML = "";
    renderedRowCount = 0;
    if (activeRows.length === 0) {
      tbodyEl.innerHTML = "<tr><td colspan=\"" + (Math.max(1, colsToShow) + 1) + "\">(This sheet is empty.)</td></tr>";
      loadMoreWrap.classList.add("hidden");
      updateMeta();
    } else {
      appendNextChunk();
    }

    document.getElementById("table-scroll").scrollLeft = 0;
    window.scrollTo(0, 0);
    notifyPage(index + 1);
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
          renderSheet(idx);
        });
        tabsBarEl.appendChild(btn);
      })(i);
    }
    tabsBarEl.classList.remove("hidden");
  }

  loadMoreBtn.addEventListener("click", function () {
    appendNextChunk();
  });

  // Automatically load the next chunk when the user scrolls near the bottom
  window.addEventListener("scroll", function () {
    if (renderedRowCount < activeRows.length) {
      var distFromBottom = document.documentElement.scrollHeight - (window.scrollY + window.innerHeight);
      if (distFromBottom < 420) {
        appendNextChunk();
      }
    }
  }, { passive: true });

  async function run() {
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
        workbook = XLSX.read(text, { type: "string", FS: fsSep, raw: false });
      } else {
        workbook = XLSX.read(new Uint8Array(buffer), { type: "array", cellDates: true });
      }

      sheetNames = workbook.SheetNames || [];
      if (sheetNames.length === 0) {
        throw new Error("No sheets found in this file.");
      }

      statusEl.classList.add("hidden");
      metaEl.classList.remove("hidden");
      cardEl.classList.remove("hidden");
      buildTabs();
      renderSheet(0);
      notifyReady(sheetNames.length);
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not open this spreadsheet. It may be encrypted or damaged.";
      notifyError(msg);
    }
  }

  window.setReaderTheme = function (mode) {
    document.documentElement.classList.remove("dark", "sepia", "oled");
    var bg = "#E9EEF7";
    if (mode === "dark") {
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
      renderSheet(targetIdx);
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
