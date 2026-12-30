(function () {
  "use strict";

  importScripts("xlsx.full.min.js", "csv-decode.js");

  var workbook = null;
  var sheetNames = [];

  function extractSheetPayload(index) {
    var name = sheetNames[index];
    var sheet = workbook.Sheets[name];
    var rows = XLSX.utils.sheet_to_json(sheet, { header: 1, raw: false, defval: "" }) || [];
    var colCount = 0;
    for (var r = 0; r < rows.length; r++) {
      if (rows[r] && rows[r].length > colCount) {
        colCount = rows[r].length;
      }
    }
    if (colCount === 0 && rows.length > 0) colCount = 1;
    var merges = sheet["!merges"] || [];
    return {
      index: index,
      rows: rows,
      colCount: colCount,
      merges: merges
    };
  }

  self.onmessage = async function (event) {
    var data = event.data || {};
    try {
      if (data.type === "open") {
        var resp = await fetch(data.docUrl);
        if (!resp.ok) {
          throw new Error("Could not read spreadsheet (HTTP " + resp.status + ").");
        }
        var buffer = await resp.arrayBuffer();
        if (!buffer || buffer.byteLength === 0) {
          throw new Error("This spreadsheet file is empty.");
        }
        var ext = (data.ext || "").toLowerCase();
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
        var first = extractSheetPayload(0);
        self.postMessage({
          type: "opened",
          sheetNames: sheetNames,
          index: first.index,
          rows: first.rows,
          colCount: first.colCount,
          merges: first.merges
        });
      } else if (data.type === "loadSheet") {
        if (!workbook) return;
        var idx = Math.max(0, Math.min(sheetNames.length - 1, data.index || 0));
        var payload = extractSheetPayload(idx);
        self.postMessage({
          type: "sheetLoaded",
          index: payload.index,
          rows: payload.rows,
          colCount: payload.colCount,
          merges: payload.merges
        });
      }
    } catch (err) {
      var msg = (err && err.message) ? err.message : "Could not open this spreadsheet. It may be encrypted or damaged.";
      self.postMessage({ type: "error", message: msg });
    }
  };
})();
