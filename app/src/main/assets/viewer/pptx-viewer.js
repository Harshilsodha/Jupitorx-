(function () {
  "use strict";

  var params = new URLSearchParams(window.location.search);
  var initialTheme = params.get("theme") || "white_auto";
  var docFile = params.get("file") || "current.pptx";
  var docUrl = "https://appassets.androidplatform.net/doc/" + encodeURIComponent(docFile);
  if (initialTheme === "dark" || initialTheme === "oled" || initialTheme === "white_auto") {
    document.documentElement.classList.add("dark");
  }

  var statusEl = document.getElementById("status");
  var stageEl = document.getElementById("pptx-stage");
  var slideRecords = [];
  var currentSlide = 1;

  function notifyReady(count) {
    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady(Math.max(1, count || 1));
    }
  }

  function notifyError(msg) {
    statusEl.textContent = msg;
    statusEl.classList.remove("hidden");
    if (window.AndroidBridge && window.AndroidBridge.onError) {
      window.AndroidBridge.onError(String(msg || "Could not render presentation."));
    }
  }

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

  function sanitizeSlideNode(node) {
    // Convert any drawn <canvas> elements (charts/gradients) to safe static PNG images
    // before DOMPurify re-parses the markup, since outerHTML drops canvas pixel buffers.
    var canvases = node.querySelectorAll("canvas");
    for (var c = 0; c < canvases.length; c++) {
      var cv = canvases[c];
      try {
        if (cv.width > 0 && cv.height > 0) {
          var img = document.createElement("img");
          img.src = cv.toDataURL("image/png");
          img.style.cssText = cv.style.cssText;
          if (!img.style.width) img.style.width = cv.width + "px";
          if (!img.style.height) img.style.height = cv.height + "px";
          img.setAttribute("alt", "Slide graphic");
          cv.parentNode.replaceChild(img, cv);
        }
      } catch (_e) {
        // Leave out unreadable tainted canvas
      }
    }

    // Capture safe internal <style> rules inside the rendered node if any
    var styles = node.querySelectorAll("style");
    var cssBlocks = [];
    for (var i = 0; i < styles.length; i++) {
      cssBlocks.push(stripExternalCssUrls(styles[i].textContent || ""));
    }

    var cleanHtml = DOMPurify.sanitize(node.outerHTML, {
      FORBID_TAGS: ["script", "iframe", "object", "embed", "form", "input", "textarea", "select", "button", "link", "meta", "base", "style"],
      FORBID_ATTR: ["srcset", "formaction"],
      ALLOWED_URI_REGEXP: /^(?:data:image\/(?:png|jpeg|jpg|gif|webp|bmp|svg\+xml);|blob:|#)/i,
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

    // Add Indic font fallbacks for Gujarati & Hindi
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
    var availableW = Math.max(240, document.documentElement.clientWidth || window.innerWidth || 360);
    for (var i = 0; i < slideRecords.length; i++) {
      var rec = slideRecords[i];
      var scale = availableW / rec.naturalW;
      rec.viewport.style.width = availableW + "px";
      rec.viewport.style.height = Math.round(rec.naturalH * scale) + "px";
      rec.inner.style.width = rec.naturalW + "px";
      rec.inner.style.height = rec.naturalH + "px";
      rec.inner.style.transform = "scale(" + scale.toFixed(5) + ")";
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

  async function run() {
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
      var scratch = document.createElement("div");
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

      // Extract real rendered slide elements and aspect ratios (skip prev/next arrow buttons)
      var rawSlides = [];
      var directSlides = scratch.querySelectorAll(".pptx-preview-slide-wrapper");
      if (directSlides && directSlides.length > 0) {
        for (var d = 0; d < directSlides.length; d++) {
          rawSlides.push(directSlides[d]);
        }
      } else {
        var wrapper = scratch.querySelector(".pptx-preview-wrapper");
        var candidateParent = wrapper || scratch;
        var children = candidateParent.children;
        for (var i = 0; i < children.length; i++) {
          var el = children[i];
          var cls = (el.className || "").toString();
          if (
            el.tagName &&
            el.tagName.toLowerCase() !== "style" &&
            cls.indexOf("pptx-preview-wrapper-next") === -1 &&
            cls.indexOf("pptx-preview-wrapper-prev") === -1
          ) {
            rawSlides.push(el);
          }
        }
      }

      // Copy any top-level <style> tags generated by pptx-preview (sanitized against external URLs)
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
        document.body.removeChild(scratch);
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

        var viewport = document.createElement("div");
        viewport.className = "slide-viewport";

        var inner = document.createElement("div");
        inner.className = "slide-inner";

        var sanitized = sanitizeSlideNode(slideEl);
        while (sanitized.firstChild) {
          inner.appendChild(sanitized.firstChild);
        }

        viewport.appendChild(inner);
        card.appendChild(viewport);

        stageEl.appendChild(card);
        viewport.dataset.slideIdx = String(k);
        slideRecords.push({
          viewport: viewport,
          inner: inner,
          naturalW: natW,
          naturalH: natH,
          attached: true
        });
      }

      document.body.removeChild(scratch);
      statusEl.classList.add("hidden");
      fitSlidesToWidth();

      // Virtualize off-screen slide DOM on decks > 8 slides while preserving exact placeholder height
      if (slideRecords.length > 8 && typeof window.IntersectionObserver === "function") {
        var slideObserver = new IntersectionObserver(function (entries) {
          for (var e = 0; e < entries.length; e++) {
            var entry = entries[e];
            var idx = parseInt(entry.target.dataset.slideIdx || "-1", 10);
            var rec = slideRecords[idx];
            if (!rec) continue;
            if (entry.isIntersecting) {
              if (!rec.attached) {
                rec.viewport.appendChild(rec.inner);
                rec.attached = true;
              }
            } else if (rec.attached) {
              if (rec.inner.parentNode === rec.viewport) {
                rec.viewport.removeChild(rec.inner);
              }
              rec.attached = false;
            }
          }
        }, { rootMargin: "1200px 0px" });
        for (var o = 0; o < slideRecords.length; o++) {
          slideObserver.observe(slideRecords[o].viewport);
        }
      }

      window.addEventListener("resize", fitSlidesToWidth);
      window.addEventListener("orientationchange", function () {
        setTimeout(fitSlidesToWidth, 120);
        setTimeout(fitSlidesToWidth, 360);
      });
      window.addEventListener("scroll", trackScroll, { passive: true });
      notifyReady(total);
      window.setReaderTheme(initialTheme);
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not render this PPTX file. It may be encrypted or damaged.";
      notifyError(msg);
    }
  }

  window.setReaderTheme = function (mode) {
    document.documentElement.classList.remove("dark", "sepia", "oled");
    var bg = "#E9EEF7";
    if (mode === "white_auto" || mode === "dark") {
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
    for (var i = 0; i < slideRecords.length; i++) {
      if (mode === "sepia") {
        slideRecords[i].viewport.style.filter = "sepia(0.22) brightness(0.96)";
      } else if (mode === "dark") {
        slideRecords[i].viewport.style.filter = "brightness(0.84) contrast(1.05)";
      } else if (mode === "oled") {
        slideRecords[i].viewport.style.filter = "brightness(0.76) contrast(1.08)";
      } else {
        slideRecords[i].viewport.style.filter = "";
      }
    }
  };

  window.jumpToPage = function (page) {
    if (!slideRecords || slideRecords.length === 0) return;
    var targetIdx = Math.max(0, Math.min(slideRecords.length - 1, (parseInt(page, 10) || 1) - 1));
    var target = slideRecords[targetIdx];
    if (target && target.viewport) {
      if (!target.attached) {
        target.viewport.appendChild(target.inner);
        target.attached = true;
      }
      target.viewport.scrollIntoView({ behavior: "smooth", block: "start" });
      notifyPage(targetIdx + 1);
    }
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", run);
  } else {
    run();
  }
})();
