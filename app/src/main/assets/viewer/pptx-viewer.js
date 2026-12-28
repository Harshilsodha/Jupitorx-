(function () {
  "use strict";

  var params = new URLSearchParams(window.location.search);
  var isDark = params.get("theme") === "dark";
  var docFile = params.get("file") || "current.pptx";
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (isDark) document.documentElement.classList.add("dark");

  var statusEl = document.getElementById("status");
  var stageEl = document.getElementById("pptx-stage");
  var slideRecords = [];
  var currentSlide = 1;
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
    var text = String(msg || "Could not render presentation.");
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
      notifyError((ev && ev.message) ? ev.message : "Presentation viewer script error.");
    }
  });
  window.addEventListener("unhandledrejection", function (ev) {
    if (!didFinish) {
      var reason = ev && ev.reason;
      notifyError((reason && reason.message) ? reason.message : "Could not render presentation.");
    }
  });

  function notifyPage(p) {
    var total = Math.max(1, slideRecords.length);
    var clamped = Math.max(1, Math.min(total, p));
    if (clamped !== currentSlide) {
      currentSlide = clamped;
      if (window.AndroidBridge && window.AndroidBridge.onPageChanged) {
        window.AndroidBridge.onPageChanged(clamped);
      }
    }
  }

  function stripExternalCssUrls(cssText) {
    if (!cssText) return "";
    return cssText.replace(/url\(\s*['"]?\s*(?:https?:|\/\/|file:|ftp:)[^)]*\)/gi, "none");
  }

  function sanitizeSlideNode(node) {
    var canvases = node.querySelectorAll("canvas");
    for (var c = 0; c < canvases.length; c++) {
      var cv = canvases[c];
      try {
        if (cv.width > 0 && cv.height > 0 && cv.parentNode) {
          var img = document.createElement("img");
          img.src = cv.toDataURL("image/png");
          img.style.cssText = cv.style.cssText;
          if (!img.style.width) img.style.width = cv.width + "px";
          if (!img.style.height) img.style.height = cv.height + "px";
          img.setAttribute("alt", "Slide graphic");
          cv.parentNode.replaceChild(img, cv);
        }
      } catch (_e) {
        // Ignore unreadable tainted canvas
      }
    }

    var styles = node.querySelectorAll("style");
    var cssBlocks = [];
    for (var i = 0; i < styles.length; i++) {
      cssBlocks.push(stripExternalCssUrls(styles[i].textContent || ""));
    }

    var cleanHtml = DOMPurify.sanitize(node.outerHTML, {
      FORBID_TAGS: ["script", "iframe", "object", "embed", "form", "input", "textarea", "select", "button", "link", "meta", "base", "style"],
      FORBID_ATTR: ["srcset", "formaction"],
      ALLOWED_URI_REGEXP: /^(?:data:image\/(?:png|jpeg|jpg|gif|webp|bmp|svg\+xml|tiff|x-icon);|blob:|#)/i,
      ALLOW_DATA_ATTR: false
    });

    var holder = document.createElement("div");
    holder.innerHTML = cleanHtml;
    if (cssBlocks.length > 0) {
      var st = document.createElement("style");
      st.textContent = cssBlocks.join("\n");
      holder.insertBefore(st, holder.firstChild);
    }

    var anchors = holder.querySelectorAll("a[href]");
    for (var j = 0; j < anchors.length; j++) {
      anchors[j].removeAttribute("href");
    }

    var textEls = holder.querySelectorAll("span, p, div, td, th");
    for (var k = 0; k < textEls.length; k++) {
      var ff = textEls[k].style.fontFamily;
      if (ff && !/Gujarati|Devanagari/i.test(ff)) {
        textEls[k].style.fontFamily = ff + ", 'Noto Sans Gujarati', 'Noto Sans Devanagari', sans-serif";
      }
    }
    return holder;
  }

  function fitSlidesToWidth() {
    var availableW = Math.max(260, document.documentElement.clientWidth - 20);
    for (var i = 0; i < slideRecords.length; i++) {
      var rec = slideRecords[i];
      var scale = availableW / rec.naturalW;
      rec.viewport.style.width = availableW + "px";
      rec.viewport.style.height = Math.round(rec.naturalH * scale) + "px";
      rec.inner.style.width = rec.naturalW + "px";
      rec.inner.style.height = rec.naturalH + "px";
      rec.inner.style.transform = "scale(" + scale.toFixed(4) + ")";
    }
  }

  function trackScroll() {
    if (slideRecords.length <= 1) {
      notifyPage(1);
      return;
    }
    var midY = window.innerHeight * 0.45;
    var bestIdx = 0;
    var bestDist = Infinity;
    for (var i = 0; i < slideRecords.length; i++) {
      var r = slideRecords[i].viewport.getBoundingClientRect();
      var dist = Math.abs((r.top + r.bottom) * 0.5 - midY);
      if (dist < bestDist) {
        bestDist = dist;
        bestIdx = i;
      }
    }
    notifyPage(bestIdx + 1);
  }

  function extractRawSlides(scratch) {
    var rawSlides = [];
    var wrapper = scratch.querySelector(".pptx-preview-wrapper");
    var candidateParent = wrapper || scratch;
    var children = candidateParent.children;
    for (var i = 0; i < children.length; i++) {
      var el = children[i];
      if (el.tagName && el.tagName.toLowerCase() !== "style") {
        rawSlides.push(el);
      }
    }
    if (rawSlides.length === 0 && scratch.children.length > 0) {
      for (var j = 0; j < scratch.children.length; j++) {
        if (scratch.children[j].tagName && scratch.children[j].tagName.toLowerCase() !== "style") {
          rawSlides.push(scratch.children[j]);
        }
      }
    }
    return rawSlides;
  }

  async function run() {
    var scratch = null;
    try {
      if (typeof window.pptxPreview === "undefined" || typeof window.DOMPurify === "undefined") {
        throw new Error("Offline presentation libraries failed to load.");
      }

      var resp = await fetch(docUrl);
      if (!resp.ok) {
        throw new Error("Could not read presentation (HTTP " + resp.status + ").");
      }
      var buffer = await resp.arrayBuffer();
      if (!buffer || buffer.byteLength === 0) {
        throw new Error("This presentation file is empty.");
      }

      var baseW = 960;
      var baseH = 540;
      scratch = document.createElement("div");
      scratch.style.position = "fixed";
      scratch.style.left = "-99999px";
      scratch.style.top = "0";
      scratch.style.width = baseW + "px";
      document.body.appendChild(scratch);

      var viewer = window.pptxPreview.init(scratch, {
        width: baseW,
        height: baseH,
        mode: "list"
      });

      var pptxObj = await viewer.preview(buffer);
      var rawSlides = extractRawSlides(scratch);

      var topStyles = scratch.querySelectorAll("style");
      var combinedCss = "";
      for (var s = 0; s < topStyles.length; s++) {
        combinedCss += stripExternalCssUrls(topStyles[s].textContent || "") + "\n";
      }

      stageEl.innerHTML = "";
      if (combinedCss.trim().length > 0) {
        var globalStyle = document.createElement("style");
        globalStyle.textContent = combinedCss;
        document.head.appendChild(globalStyle);
      }

      slideRecords = [];
      var total = rawSlides.length;
      if (total === 0) {
        throw new Error("No slides could be rendered from this PPTX file.");
      }

      var deckW = (pptxObj && pptxObj.size && pptxObj.size.width) ? pptxObj.size.width : 0;
      var deckH = (pptxObj && pptxObj.size && pptxObj.size.height) ? pptxObj.size.height : 0;

      for (var k = 0; k < total; k++) {
        var slideEl = rawSlides[k];
        var rect = slideEl.getBoundingClientRect();
        var natW = Math.max(200, Math.round(rect.width || parseFloat(slideEl.style.width) || baseW));
        var natH = Math.max(120, Math.round(rect.height || parseFloat(slideEl.style.height) || (deckW > 0 && deckH > 0 ? natW * (deckH / deckW) : baseH)));

        var card = document.createElement("div");
        card.className = "slide-card";
        card.style.scrollMarginTop = "90px";

        var viewport = document.createElement("div");
        viewport.className = "slide-viewport";
        viewport.style.boxShadow = isDark ? "none" : "0 2px 10px rgba(12, 22, 54, 0.08)";

        var inner = document.createElement("div");
        inner.className = "slide-inner";

        var sanitized = sanitizeSlideNode(slideEl);
        while (sanitized.firstChild) {
          inner.appendChild(sanitized.firstChild);
        }

        viewport.appendChild(inner);
        card.appendChild(viewport);

        if (total > 1) {
          var lbl = document.createElement("div");
          lbl.className = "slide-label";
          lbl.textContent = "Slide " + (k + 1) + " of " + total;
          card.appendChild(lbl);
        }

        stageEl.appendChild(card);
        slideRecords.push({
          card: card,
          viewport: viewport,
          inner: inner,
          naturalW: natW,
          naturalH: natH
        });
      }

      if (scratch && scratch.parentNode) {
        scratch.parentNode.removeChild(scratch);
        scratch = null;
      }
      statusEl.classList.add("hidden");
      fitSlidesToWidth();

      window.addEventListener("resize", fitSlidesToWidth);
      window.addEventListener("scroll", trackScroll, { passive: true });
      notifyReady(total);
    } catch (err) {
      if (scratch && scratch.parentNode) {
        scratch.parentNode.removeChild(scratch);
      }
      var msg = (err && err.message) ? err.message : "Could not render this PPTX file. It may be encrypted or damaged.";
      notifyError(msg);
    }
  }

  window.setReaderTheme = function (mode) {
    document.documentElement.classList.remove("dark", "sepia", "oled");
    var bg = "#E9EEF7";
    var dark = false;
    if (mode === "dark") {
      document.documentElement.classList.add("dark");
      bg = "#0A0F22";
      dark = true;
    } else if (mode === "oled") {
      document.documentElement.classList.add("dark", "oled");
      bg = "#000000";
      dark = true;
    } else if (mode === "sepia") {
      document.documentElement.classList.add("sepia");
      bg = "#EFE5D3";
    }
    document.documentElement.style.background = bg;
    document.body.style.background = bg;
    for (var i = 0; i < slideRecords.length; i++) {
      slideRecords[i].viewport.style.filter = (mode === "sepia") ? "sepia(0.20) brightness(0.97)" : "";
      slideRecords[i].viewport.style.boxShadow = dark ? "none" : "0 2px 10px rgba(12, 22, 54, 0.08)";
    }
  };

  window.jumpToPage = function (page) {
    if (!slideRecords || slideRecords.length === 0) return;
    var targetIdx = Math.max(0, Math.min(slideRecords.length - 1, (parseInt(page, 10) || 1) - 1));
    var target = slideRecords[targetIdx];
    if (target && target.card) {
      target.card.scrollIntoView({ behavior: "smooth", block: "start" });
      notifyPage(targetIdx + 1);
    }
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", run);
  } else {
    run();
  }
})();
