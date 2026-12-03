(function(){
  if (window.__sbPrelude) return;
  window.__sbPrelude = true;
  var B = window.SimpleBrowserBridge;
  if (!B) return;

  function forward(name, argCount){
    return function(){
      try {
        var args = Array.prototype.slice.call(arguments, 0, argCount);
        B[name].apply(B, args);
      } catch (e) {}
    };
  }

  if (!window.__sbReader) window.__sbReader = forward('onReaderResult', 2);
  if (!window.__sbPageText) window.__sbPageText = forward('onPageText', 2);
  if (!window.__sbScrollY) window.__sbScrollY = forward('onScrollY', 4);
  if (!window.__sbMediaFound) window.__sbMediaFound = forward('onMediaFound', 2);
  if (!window.__sbBlobDownload) window.__sbBlobDownload = forward('onBlobDownload', 4);
  if (!window.__sbBlobTooLarge) window.__sbBlobTooLarge = forward('onBlobTooLarge', 2);
  if (!window.__sbSelection) window.__sbSelection = forward('onSelection', 6);
})();
