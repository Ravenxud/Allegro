(function(){
  var STYLE_ID = '__sb_dark_canvas';
  var CLASS = '__sb-dark-canvas';

  function pageSupportsDark(){
    try {
      return !!(window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches);
    } catch (e) { return false; }
  }

  function apply(enabled){
    var root = document.documentElement;
    var style = document.getElementById(STYLE_ID);

    if (!enabled || pageSupportsDark()) {
      if (style) style.remove();
      if (root) root.classList.remove(CLASS);
      return false;
    }

    if (!style) {
      style = document.createElement('style');
      style.id = STYLE_ID;
      style.textContent = [
        'html.' + CLASS + '{color-scheme:dark;background-color:#000 !important}',
        'html.' + CLASS + ' body{background-color:#000 !important}'
      ].join('');
      (document.head || root).appendChild(style);
    }
    if (root) root.classList.add(CLASS);
    return true;
  }

  window.__sbDarkPage = function(enabled){ return apply(!!enabled); };
})();
