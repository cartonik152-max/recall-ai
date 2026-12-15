// Reports whether the avatar's video actually renders (frames + size), a few seconds after connecting.
(function () {
  function send(t, d) { try { if (window.Android) window.Android.onEvent(t, String(d)); } catch (e) {} }
  var v = document.getElementById("v");
  var checks = 0;
  var timer = setInterval(function () {
    checks++;
    var s = v && v.srcObject;
    var tracks = s && s.getVideoTracks ? s.getVideoTracks().length : 0;
    if (v && v.videoWidth > 0) { send("videoinfo", v.videoWidth + "x" + v.videoHeight); clearInterval(timer); return; }
    if (tracks > 0 && v.paused) { v.play().catch(function () {}); }
    if (checks === 12) send("videoinfo", tracks > 0 ? "none" : "none");
  }, 1000);
  document.addEventListener("visibilitychange", function () { if (!document.hidden && v && v.paused) v.play().catch(function () {}); });
})();
