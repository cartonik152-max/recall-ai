# Paywall coins (three.js)

Source of `android/app/src/main/assets/coins/coins.js`. Adapted from the "coin plan picker" component
(procedural three.js coins: lathe rim, satin face, extruded sparkle emblem, studio lighting).
Changes for Recall: no React, Android bridge (`window.Android.onPick/onStep/onReady/onFail`),
page sized by width (WebView viewport height can read as 0), glow moved back so coins turning
behind it are not cut in half, pauses when hidden.

Build:

    npm i three esbuild
    npx esbuild src/coins.ts --bundle --minify --format=iife --target=chrome90 --legal-comments=none --outfile=../../android/app/src/main/assets/coins/coins.js
