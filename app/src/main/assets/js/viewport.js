(function(){
  if (window.__sbViewport) return;
  window.__sbViewport = true;
  var apply = function(){
    var head = document.head;
    if (!head) return;
    var meta = document.querySelector('meta[name=viewport]');
    if (!meta) {
      meta = document.createElement('meta');
      meta.name = 'viewport';
      head.appendChild(meta);
    }
    meta.setAttribute('content', '{{viewport}}');
  };
  if (document.head) apply();
  else document.addEventListener('DOMContentLoaded', apply, { once: true });
})();
