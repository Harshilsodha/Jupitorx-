(function (root) {
  "use strict";

  root.decodeCsvBuffer = function (buf) {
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
  };
})(typeof self !== "undefined" ? self : window);
