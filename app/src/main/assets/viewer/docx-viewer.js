(function () {
  "use strict";

  var params = new URLSearchParams(window.location.search);
  var isDark = params.get("theme") === "dark";
  var docFile = params.get("file") || "current.docx";
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (isDark) document.documentElement.classList.add("dark");

  var statusEl = document.getElementById("status");
  var stageEl = document.getElementById("docx-stage");
  var pageCount = 1;
  var currentPage = 1;
  var didFinish = false;

  function notifyReady(pages) {
    didFinish = true;
    pageCount = Math.max(1, pages || 1);
    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady(pageCount);
    }
  }

  function notifyError(msg) {
    if (didFinish) return;
    didFinish = true;
    var text = String(msg || "Could not render Word document.");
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
      notifyError((ev && ev.message) ? ev.message : "Word viewer script error.");
    }
  });
  window.addEventListener("unhandledrejection", function (ev) {
    if (!didFinish) {
      var reason = ev && ev.reason;
      notifyError((reason && reason.message) ? reason.message : "Could not render Word document.");
    }
  });

  function notifyPage(p) {
    var clamped = Math.max(1, Math.min(pageCount, p));
    if (clamped !== currentPage) {
      currentPage = clamped;
      if (window.AndroidBridge && window.AndroidBridge.onPageChanged) {
        window.AndroidBridge.onPageChanged(clamped);
      }
    }
  }

  function stripExternalCssUrls(cssText) {
    if (!cssText) return "";
    return cssText.replace(/url\(\s*['"]?\s*(?:https?:|\/\/|file:|ftp:)[^)]*\)/gi, "none");
  }

  function sanitizeContainer(root) {
    var styles = root.querySelectorAll("style");
    var safeCssBlocks = [];
    for (var i = 0; i < styles.length; i++) {
      safeCssBlocks.push(stripExternalCssUrls(styles[i].textContent || ""));
    }

    var cleanHtml = DOMPurify.sanitize(root.innerHTML, {
      FORBID_TAGS: ["script", "iframe", "object", "embed", "form", "input", "textarea", "select", "button", "link", "meta", "base", "style"],
      FORBID_ATTR: ["srcset", "formaction", "xlink:href"],
      ALLOWED_URI_REGEXP: /^(?:data:image\/(?:png|jpeg|jpg|gif|webp|bmp|svg\+xml|tiff|x-icon|x-emf|x-wmf);|blob:|#)/i,
      ALLOW_DATA_ATTR: false
    });

    root.innerHTML = "";
    if (safeCssBlocks.length > 0) {
      var styleEl = document.createElement("style");
      styleEl.textContent = safeCssBlocks.join("\n");
      root.appendChild(styleEl);
    }
    var contentWrap = document.createElement("div");
    contentWrap.innerHTML = cleanHtml;
    while (contentWrap.firstChild) {
      root.appendChild(contentWrap.firstChild);
    }

    var anchors = root.querySelectorAll("a[href]");
    for (var j = 0; j < anchors.length; j++) {
      var href = anchors[j].getAttribute("href") || "";
      if (!href.startsWith("#")) {
        anchors[j].removeAttribute("href");
      }
    }

    var wrapper = root.querySelector(".docx-wrapper");
    if (wrapper) {
      var nodes = wrapper.querySelectorAll("span, p, td, th, li, h1, h2, h3, h4, h5, h6");
      for (var k = 0; k < nodes.length; k++) {
        var existing = nodes[k].style.fontFamily;
        if (existing && !/Gujarati|Devanagari/i.test(existing)) {
          nodes[k].style.fontFamily = existing + ", 'Noto Serif Gujarati', 'Noto Serif Devanagari', 'Noto Sans Gujarati', 'Noto Sans Devanagari', sans-serif";
        }
      }
    }
  }

  function fitPagesToViewport() {
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (!wrapper) return;
    var sections = wrapper.querySelectorAll("section.docx");
    var availableWidth = Math.max(260, document.documentElement.clientWidth - 16);

    for (var i = 0; i < sections.length; i++) {
      var sec = sections[i];
      sec.style.transform = "";
      sec.style.marginBottom = "";
      var naturalW = sec.offsetWidth || parseFloat(sec.style.width) || 794;
      var naturalH = sec.offsetHeight || parseFloat(sec.style.minHeight) || 1122;

      var scaler = sec.parentElement;
      if (!scaler || !scaler.classList.contains("docx-page-scaler")) {
        scaler = document.createElement("div");
        scaler.className = "docx-page-scaler";
        scaler.style.scrollMarginTop = "90px";
        sec.parentNode.insertBefore(scaler, sec);
        scaler.appendChild(sec);
      }

      if (naturalW > availableWidth) {
        var ratio = availableWidth / naturalW;
        sec.style.transformOrigin = "top center";
        sec.style.transform = "scale(" + ratio.toFixed(4) + ")";
        scaler.style.height = Math.ceil(naturalH * ratio + 4) + "px";
      } else {
        sec.style.transform = "";
        scaler.style.height = "auto";
      }
    }
  }

  function trackScroll() {
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (!wrapper) return;
    var scalers = wrapper.querySelectorAll(".docx-page-scaler");
    if (scalers.length <= 1) {
      notifyPage(1);
      return;
    }
    var midY = window.innerHeight * 0.45;
    var bestIdx = 0;
    var bestDist = Infinity;
    for (var i = 0; i < scalers.length; i++) {
      var r = scalers[i].getBoundingClientRect();
      var center = (r.top + r.bottom) * 0.5;
      var dist = Math.abs(center - midY);
      if (dist < bestDist) {
        bestDist = dist;
        bestIdx = i;
      }
    }
    notifyPage(bestIdx + 1);
  }

  async function renderBufferWithRetry(buffer, staging) {
    var baseOptions = {
      className: "docx",
      inWrapper: true,
      ignoreWidth: false,
      ignoreHeight: false,
      ignoreFonts: false,
      breakPages: true,
      ignoreLastRenderedPageBreak: false,
      experimental: false,
      trimXmlDeclaration: true,
      useBase64URL: true,
      renderHeaders: true,
      renderFooters: true,
      renderFootnotes: true,
      renderEndnotes: true
    };
    try {
      await window.docx.renderAsync(buffer, staging, staging, baseOptions);
    } catch (_firstErr) {
      // Retry with conservative layout options (handles non-standard fonts & complex headers)
      staging.innerHTML = "";
      await window.docx.renderAsync(buffer, staging, staging, {
        className: "docx",
        inWrapper: true,
        ignoreWidth: true,
        ignoreHeight: true,
        ignoreFonts: true,
        breakPages: false,
        ignoreLastRenderedPageBreak: true,
        experimental: false,
        trimXmlDeclaration: true,
        useBase64URL: true,
        renderHeaders: false,
        renderFooters: false,
        renderFootnotes: false,
        renderEndnotes: false
      });
    }
  }

  async function run() {
    try {
      if (typeof window.JSZip === "undefined" || typeof window.docx === "undefined" || typeof window.DOMPurify === "undefined") {
        throw new Error("Offline Word viewer libraries failed to load.");
      }

      var resp = await fetch(docUrl);
      if (!resp.ok) {
        throw new Error("Could not read Word file (HTTP " + resp.status + ").");
      }
      var buffer = await resp.arrayBuffer();
      if (!buffer || buffer.byteLength === 0) {
        throw new Error("This Word file is empty.");
      }

      var staging = document.createElement("div");
      await renderBufferWithRetry(buffer, staging);

      if (!staging.textContent.trim() && staging.querySelectorAll("img, table, svg").length === 0) {
        throw new Error("No readable content rendered from this DOCX file.");
      }

      sanitizeContainer(staging);
      stageEl.innerHTML = "";
      while (staging.firstChild) {
        stageEl.appendChild(staging.firstChild);
      }

      statusEl.classList.add("hidden");
      var pages = stageEl.querySelectorAll("section.docx").length || 1;
      fitPagesToViewport();

      requestAnimationFrame(fitPagesToViewport);
      setTimeout(fitPagesToViewport, 250);
      window.addEventListener("resize", fitPagesToViewport);
      window.addEventListener("scroll", trackScroll, { passive: true });

      notifyReady(pages);
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not render this DOCX file. It may be encrypted or damaged.";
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
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (wrapper) {
      wrapper.style.background = bg;
      var sections = wrapper.querySelectorAll("section.docx");
      for (var i = 0; i < sections.length; i++) {
        sections[i].style.filter = (mode === "sepia") ? "sepia(0.28) brightness(0.97)" : "";
      }
    }
  };

  window.jumpToPage = function (page) {
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (!wrapper) return;
    var scalers = wrapper.querySelectorAll(".docx-page-scaler");
    var targetIdx = Math.max(0, Math.min(scalers.length - 1, (parseInt(page, 10) || 1) - 1));
    if (scalers[targetIdx]) {
      scalers[targetIdx].scrollIntoView({ behavior: "smooth", block: "start" });
      notifyPage(targetIdx + 1);
    }
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", run);
  } else {
    run();
  }
})();
