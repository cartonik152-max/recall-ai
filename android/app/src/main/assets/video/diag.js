// Paints the avatar video onto a canvas (always visible inside Android apps, unlike <video> layers),
// and reports whether frames arrive so problems can be told apart.
(function () {
  function send(t, d) { try { if (window.Android) window.Android.onEvent(t, String(d)); } catch (e) {} }
  var v = document.getElementById("v");
  var c = document.getElementById("c");
  var g = c.getContext("2d");
  var reported = false, checks = 0;

  function fit() {
    var dpr = window.devicePixelRatio || 1;
    var w = Math.round(c.clientWidth * dpr), h = Math.round(c.clientHeight * dpr);
    if (c.width !== w || c.height !== h) { c.width = w; c.height = h; }
  }
  function draw() {
    if (v.videoWidth > 0 && v.readyState >= 2) {
      fit();
      var s = Math.max(c.width / v.videoWidth, c.height / v.videoHeight); // object-fit: cover
      var w = v.videoWidth * s, h = v.videoHeight * s;
      g.drawImage(v, (c.width - w) / 2, (c.height - h) / 2, w, h);
      if (!reported) { reported = true; send("videoinfo", v.videoWidth + "x" + v.videoHeight); }
    }
    if (v.requestVideoFrameCallback) v.requestVideoFrameCallback(draw); else requestAnimationFrame(draw);
  }
  if (v.requestVideoFrameCallback) v.requestVideoFrameCallback(draw); else requestAnimationFrame(draw);
  // requestVideoFrameCallback only fires while frames arrive; a slow timer keeps an eye on the stream too.
  setInterval(function () {
    checks++;
    if (v.paused && v.srcObject) v.play().catch(function () {});
    if (!reported && v.videoWidth > 0) requestAnimationFrame(draw);
    if (!reported && checks === 12) send("videoinfo", "none");
  }, 1000);
  document.addEventListener("visibilitychange", function () { if (!document.hidden && v.paused) v.play().catch(function () {}); });
})();
