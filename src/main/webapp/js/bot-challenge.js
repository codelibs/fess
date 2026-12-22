// Bot challenge (experimental): solves a proof-of-work, reports it with navigator.webdriver, and reloads the page
// once the server has set the pass cookie. See org.codelibs.fess.filter.BotChallengeFilter.
//
// SHA-256 is computed here rather than with crypto.subtle, which a page served over plain http (an intranet) does
// not have.
(function() {
  "use strict";

  var K = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
  ];

  // SHA-256 of a string of single-byte characters (the challenge and the nonce are ASCII). Returns the 32 bytes.
  function sha256(text) {
    var len = text.length;
    var total = ((len + 9 + 63) >> 6) << 6;
    var bytes = new Uint8Array(total);
    for (var i = 0; i < len; i++) {
      bytes[i] = text.charCodeAt(i) & 0xff;
    }
    bytes[len] = 0x80;
    var bitLen = len * 8;
    bytes[total - 4] = (bitLen >>> 24) & 0xff;
    bytes[total - 3] = (bitLen >>> 16) & 0xff;
    bytes[total - 2] = (bitLen >>> 8) & 0xff;
    bytes[total - 1] = bitLen & 0xff;

    var h0 = 0x6a09e667, h1 = 0xbb67ae85, h2 = 0x3c6ef372, h3 = 0xa54ff53a;
    var h4 = 0x510e527f, h5 = 0x9b05688c, h6 = 0x1f83d9ab, h7 = 0x5be0cd19;
    var w = new Int32Array(64);
    for (var off = 0; off < total; off += 64) {
      for (var t = 0; t < 16; t++) {
        var j = off + t * 4;
        w[t] = (bytes[j] << 24) | (bytes[j + 1] << 16) | (bytes[j + 2] << 8) | bytes[j + 3];
      }
      for (t = 16; t < 64; t++) {
        var x = w[t - 15], y = w[t - 2];
        var s0 = ((x >>> 7) | (x << 25)) ^ ((x >>> 18) | (x << 14)) ^ (x >>> 3);
        var s1 = ((y >>> 17) | (y << 15)) ^ ((y >>> 19) | (y << 13)) ^ (y >>> 10);
        w[t] = (w[t - 16] + s0 + w[t - 7] + s1) | 0;
      }
      var a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, h = h7;
      for (t = 0; t < 64; t++) {
        var S1 = ((e >>> 6) | (e << 26)) ^ ((e >>> 11) | (e << 21)) ^ ((e >>> 25) | (e << 7));
        var ch = (e & f) ^ (~e & g);
        var t1 = (h + S1 + ch + K[t] + w[t]) | 0;
        var S0 = ((a >>> 2) | (a << 30)) ^ ((a >>> 13) | (a << 19)) ^ ((a >>> 22) | (a << 10));
        var maj = (a & b) ^ (a & c) ^ (b & c);
        var t2 = (S0 + maj) | 0;
        h = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      h0 = (h0 + a) | 0; h1 = (h1 + b) | 0; h2 = (h2 + c) | 0; h3 = (h3 + d) | 0;
      h4 = (h4 + e) | 0; h5 = (h5 + f) | 0; h6 = (h6 + g) | 0; h7 = (h7 + h) | 0;
    }
    var out = new Uint8Array(32);
    var hs = [h0, h1, h2, h3, h4, h5, h6, h7];
    for (var k = 0; k < 8; k++) {
      out[k * 4] = (hs[k] >>> 24) & 0xff;
      out[k * 4 + 1] = (hs[k] >>> 16) & 0xff;
      out[k * 4 + 2] = (hs[k] >>> 8) & 0xff;
      out[k * 4 + 3] = hs[k] & 0xff;
    }
    return out;
  }

  function leadingZeroBits(bytes) {
    var n = 0;
    for (var i = 0; i < bytes.length; i++) {
      if (bytes[i] === 0) {
        n += 8;
        continue;
      }
      return n + Math.clz32(bytes[i]) - 24;
    }
    return n;
  }

  // Finds a nonce for which SHA-256(challenge + ":" + nonce) starts with `bits` zero bits. It works in slices so the
  // page stays responsive.
  function solve(challenge, bits, done) {
    var nonce = 0;
    function slice() {
      var end = nonce + 4000;
      for (; nonce < end; nonce++) {
        if (leadingZeroBits(sha256(challenge + ":" + nonce)) >= bits) {
          done(nonce);
          return;
        }
      }
      setTimeout(slice, 0);
    }
    slice();
  }

  function report(data, nonce) {
    var body = "challenge=" + encodeURIComponent(data.challenge) + "&nonce=" + nonce + "&webdriver="
        + (navigator.webdriver === true ? "true" : "false");
    return fetch(data.verify, {
      method: "POST",
      credentials: "same-origin",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body
    });
  }

  // The page's own texts come from the server in the language of the browser (data-checking, data-failed); the English
  // ones are for a page that does not carry them.
  function main() {
    var data = document.body.dataset;
    var bits = parseInt(data.bits, 10) || 0;
    var failed = function() {
      document.body.textContent = data.failed || "Verification failed.";
    };
    var status = document.createElement("p");
    status.setAttribute("role", "status");
    status.textContent = data.checking || "Checking your browser...";
    document.body.appendChild(status);
    solve(data.challenge, bits, function(nonce) {
      report(data, nonce).then(function(res) {
        if (res.ok) {
          location.reload();
        } else {
          failed();
        }
      }).catch(failed);
    });
  }

  if (typeof module !== "undefined" && module.exports) {
    module.exports = { sha256: sha256, leadingZeroBits: leadingZeroBits };
  } else {
    main();
  }
})();
