(function () {
  "use strict";

  var params = new URLSearchParams(window.location.search);
  var initialTheme = params.get("theme") || "white_auto";
  var docFile = params.get("file") || "current.docx";
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (initialTheme === "dark" || initialTheme === "oled" || initialTheme === "white_auto") {
    document.documentElement.classList.add("dark");
  }

  var statusEl = document.getElementById("status");
  var stageEl = document.getElementById("docx-stage");
  var pageRecords = [];
  var pageCount = 1;
  var currentPage = 1;

  function notifyReady(pages) {
    pageCount = Math.max(1, pages || 1);
    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady(pageCount);
    }
  }

  function notifyError(msg) {
    statusEl.textContent = msg;
    statusEl.classList.remove("hidden");
    if (window.AndroidBridge && window.AndroidBridge.onError) {
      window.AndroidBridge.onError(String(msg || "Could not render Word document."));
    }
  }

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
    var css = String(cssText);
    css = css.replace(/\/\*[\s\S]*?\*\//g, "");
    css = css.replace(/\\([0-9a-fA-F]{1,6})\s?/g, function (_m, hex) {
      var code = parseInt(hex, 16);
      return (code >= 0x20 && code <= 0x7e) ? String.fromCharCode(code) : "";
    });
    css = css.replace(/\\([a-zA-Z])/g, "$1");
    css = css.replace(/@import\b[^;]*;?/gi, "");
    css = css.replace(/expression\s*\([^)]*\)/gi, "none");
    css = css.replace(/behavior\s*:[^;}]*/gi, "");
    css = css.replace(/-moz-binding\s*:[^;}]*/gi, "");
    css = css.replace(/url\s*\(([^)]*)\)/gi, function (_m, rawInner) {
      var inner = String(rawInner || "").trim().replace(/^['"]|['"]$/g, "").trim();
      if (/^#/.test(inner)) return "url(" + inner + ")";
      if (/^data:image\/(?:png|jpeg|jpg|gif|webp|bmp);base64,[a-z0-9+/=\s]+$/i.test(inner)) {
        return "url(\"" + inner.replace(/\s+/g, "") + "\")";
      }
      return "none";
    });
    css = css.replace(/position\s*:\s*fixed\b/gi, "position:relative");
    return css;
  }

  function sanitizeContainer(root) {
    // Sanitize inline <style> blocks instead of discarding docx-preview layout rules
    var styles = root.querySelectorAll("style");
    var safeCssBlocks = [];
    for (var i = 0; i < styles.length; i++) {
      safeCssBlocks.push(stripExternalCssUrls(styles[i].textContent || ""));
    }

    // Remove script/active elements and sanitize remaining HTML with DOMPurify
    var cleanHtml = DOMPurify.sanitize(root.innerHTML, {
      FORBID_TAGS: ["script", "iframe", "object", "embed", "form", "input", "textarea", "select", "button", "link", "meta", "base", "style"],
      FORBID_ATTR: ["srcset", "formaction", "xlink:href"],
      ALLOWED_URI_REGEXP: /^(?:data:image\/(?:png|jpeg|jpg|gif|webp|bmp|svg\+xml);|blob:|#)/i,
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

    // Neutralize links so nothing tries to navigate outside the offline sandbox
    var anchors = root.querySelectorAll("a[href]");
    for (var j = 0; j < anchors.length; j++) {
      var href = anchors[j].getAttribute("href") || "";
      if (!href.startsWith("#")) {
        anchors[j].removeAttribute("href");
      }
    }

    // Enforce Indic font fallbacks for Gujarati & Hindi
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

  function cssLengthToPx(raw) {
    if (!raw || typeof raw !== "string") return 0;
    var s = raw.trim().toLowerCase();
    var num = parseFloat(s);
    if (!isFinite(num) || num <= 0) return 0;
    if (s.endsWith("pt")) return num * (96 / 72);
    if (s.endsWith("in")) return num * 96;
    if (s.endsWith("cm")) return num * (96 / 2.54);
    if (s.endsWith("mm")) return num * (96 / 25.4);
    if (s.endsWith("pc")) return num * 16;
    return num; // px or unitless
  }

  function fitPagesToViewport() {
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (!wrapper) return;
    var recordsReady = pageRecords.length > 0;
    var vw = document.documentElement.clientWidth || window.innerWidth || 360;
    var availableWidth = Math.max(240, vw);

    if (!recordsReady) {
      var sections = wrapper.querySelectorAll("section.docx");
      pageRecords = [];
      for (var s = 0; s < sections.length; s++) {
        var secInit = sections[s];
        var scalerInit = secInit.parentElement;
        if (!scalerInit || !scalerInit.classList.contains("docx-page-scaler")) {
          scalerInit = document.createElement("div");
          scalerInit.className = "docx-page-scaler";
          secInit.parentNode.insertBefore(scalerInit, secInit);
          scalerInit.appendChild(secInit);
        }
        scalerInit.dataset.pageIdx = String(s);
        pageRecords.push({ scaler: scalerInit, sec: secInit, attached: true });
      }
    }

    for (var i = 0; i < pageRecords.length; i++) {
      var rec = pageRecords[i];
      var sec = rec.sec;
      var scaler = rec.scaler;
      var wasDetached = !rec.attached;
      if (wasDetached) {
        scaler.appendChild(sec);
      }

      // Reset transform and lock true Word page width BEFORE measuring so flexbox never crushes it
      sec.style.transform = "none";
      sec.style.transformOrigin = "top left";
      sec.style.position = "absolute";
      sec.style.top = "0";
      sec.style.left = "0";

      var declaredW = cssLengthToPx(sec.dataset.naturalW) ||
        cssLengthToPx(sec.style.width);
      var declaredMinH = cssLengthToPx(sec.dataset.naturalMinH) ||
        cssLengthToPx(sec.style.minHeight);

      var naturalW = (declaredW && declaredW >= 420) ? declaredW : 794;
      var padL = cssLengthToPx(sec.style.paddingLeft);
      var padR = cssLengthToPx(sec.style.paddingRight);
      if (padL + padR > naturalW * 0.55) {
        var scalePad = (naturalW * 0.25) / (padL + padR);
        padL = padL * scalePad;
        padR = padR * scalePad;
        sec.style.paddingLeft = Math.round(padL) + "px";
        sec.style.paddingRight = Math.round(padR) + "px";
      }

      if (!sec.dataset.naturalW) {
        sec.dataset.naturalW = naturalW + "px";
      }
      if (declaredMinH && !sec.dataset.naturalMinH) {
        sec.dataset.naturalMinH = declaredMinH + "px";
      }
      sec.style.width = naturalW + "px";

      var fallbackH = declaredMinH && declaredMinH >= 200
        ? declaredMinH
        : Math.round(naturalW * 1.4142);

      var measuredH = Math.max(sec.scrollHeight || 0, sec.offsetHeight || 0);
      var naturalH = Math.max(fallbackH, measuredH);

      var ratio = availableWidth / naturalW;
      var scaledW = Math.round(availableWidth);
      var scaledH = Math.round(naturalH * ratio);

      scaler.style.width = scaledW + "px";
      scaler.style.height = scaledH + "px";
      sec.style.transform = "scale(" + ratio.toFixed(5) + ")";

      if (wasDetached) {
        scaler.removeChild(sec);
      }
    }
  }

  function setupPageVirtualizer() {
    if (pageRecords.length <= 8 || typeof window.IntersectionObserver !== "function") {
      return;
    }
    var observer = new IntersectionObserver(function (entries) {
      for (var e = 0; e < entries.length; e++) {
        var entry = entries[e];
        var idx = parseInt(entry.target.dataset.pageIdx || "-1", 10);
        var rec = pageRecords[idx];
        if (!rec) continue;
        if (entry.isIntersecting) {
          if (!rec.attached) {
            rec.scaler.appendChild(rec.sec);
            rec.attached = true;
          }
        } else if (rec.attached) {
          if (rec.sec.parentNode === rec.scaler) {
            rec.scaler.removeChild(rec.sec);
          }
          rec.attached = false;
        }
      }
    }, { rootMargin: "1400px 0px" });
    for (var i = 0; i < pageRecords.length; i++) {
      observer.observe(pageRecords[i].scaler);
    }
  }

  function trackScroll() {
    if (pageRecords.length <= 1) {
      notifyPage(1);
      return;
    }
    var midY = window.innerHeight * 0.45;
    var bestIdx = 0;
    var bestDist = Infinity;
    for (var i = 0; i < pageRecords.length; i++) {
      var r = pageRecords[i].scaler.getBoundingClientRect();
      var center = (r.top + r.bottom) * 0.5;
      var dist = Math.abs(center - midY);
      if (dist < bestDist) {
        bestDist = dist;
        bestIdx = i;
      }
    }
    notifyPage(bestIdx + 1);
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
      await window.docx.renderAsync(buffer, staging, staging, {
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
      });

      sanitizeContainer(staging);
      stageEl.innerHTML = "";
      while (staging.firstChild) {
        stageEl.appendChild(staging.firstChild);
      }

      statusEl.classList.add("hidden");
      pageRecords = [];
      var pages = stageEl.querySelectorAll("section.docx").length || 1;
      fitPagesToViewport();
      setupPageVirtualizer();

      // Re-fit once embedded images or web fonts finish loading
      var imgs = stageEl.querySelectorAll("img");
      for (var imgIdx = 0; imgIdx < imgs.length; imgIdx++) {
        if (!imgs[imgIdx].complete) {
          imgs[imgIdx].addEventListener("load", fitPagesToViewport);
          imgs[imgIdx].addEventListener("error", fitPagesToViewport);
        }
      }
      if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(fitPagesToViewport).catch(function () {});
      }
      setTimeout(fitPagesToViewport, 180);
      setTimeout(fitPagesToViewport, 550);
      window.addEventListener("resize", function () {
        fitPagesToViewport();
      });
      window.addEventListener("orientationchange", function () {
        setTimeout(fitPagesToViewport, 120);
        setTimeout(fitPagesToViewport, 360);
      });
      window.addEventListener("scroll", trackScroll, { passive: true });

      notifyReady(pages);
      window.setReaderTheme(initialTheme);
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not render this DOCX file. It may be encrypted or damaged.";
      notifyError(msg);
    }
  }

  window.setReaderTheme = function (mode) {
    document.documentElement.classList.remove("dark", "sepia", "oled");
    var bg = "#E9EEF7";
    if (mode === "white_auto") {
      // Hybrid default: dark desk with crisp white paper matching Drive/Word/Acrobat
      document.documentElement.classList.add("dark");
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
    var wrapper = stageEl.querySelector(".docx-wrapper");
    if (wrapper) {
      wrapper.style.background = "transparent";
      for (var i = 0; i < pageRecords.length; i++) {
        var rec = pageRecords[i];
        rec.scaler.style.background = (mode === "dark" || mode === "oled") ? "#1A1A1A" : "#FFFFFF";
        if (mode === "sepia") {
          rec.sec.style.filter = "sepia(0.28) brightness(0.97)";
        } else if (mode === "dark" || mode === "oled") {
          rec.sec.style.filter = "invert(0.90) hue-rotate(180deg)";
        } else {
          rec.sec.style.filter = "";
        }
        var imgs = rec.sec.querySelectorAll("img");
        for (var m = 0; m < imgs.length; m++) {
          imgs[m].style.filter = (mode === "dark" || mode === "oled") ? "invert(1) hue-rotate(180deg)" : "";
        }
      }
    }
  };

  window.jumpToPage = function (page) {
    if (!pageRecords || pageRecords.length === 0) return;
    var targetIdx = Math.max(0, Math.min(pageRecords.length - 1, (parseInt(page, 10) || 1) - 1));
    var target = pageRecords[targetIdx];
    if (target) {
      if (!target.attached) {
        target.scaler.appendChild(target.sec);
        target.attached = true;
      }
      target.scaler.scrollIntoView({ behavior: "smooth", block: "start" });
      notifyPage(targetIdx + 1);
    }
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", run);
  } else {
    run();
  }
})();
