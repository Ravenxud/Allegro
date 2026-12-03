(function(){
  var FLAG = '__sbRoomInstalled';
  if (window[FLAG]) return;
  window[FLAG] = true;
  var GAP = 0;               // 由原生通过 __sbRoomGap 设置
  var applied = [];
  var style = null;

  function ensureStyle(){
    if (style) return style;
    style = document.createElement('style');
    style.id = '__sb_room_style';
    style.textContent =
      'body.__sb-room-pad{padding-top:var(--sb-room-top,0px)!important;}' +
      'html.__sb-room-pad{scroll-padding-top:var(--sb-room-top,0px)!important;}';
    (document.head || document.documentElement).appendChild(style);
    return style;
  }

  function fixedTopElements(){
    var out = [];
    var all = document.querySelectorAll('header,nav,[class*=header],[class*=topbar],[class*=navbar],[style*=fixed]');
    for (var i = 0; i < all.length && out.length < 6; i++){
      var el = all[i];
      try {
        var st = getComputedStyle(el);
        if (st.position !== 'fixed' && st.position !== 'sticky') continue;
        var r = el.getBoundingClientRect();
        if (r.height <= 0 || r.height > 160) continue;
        if (r.top > 24) continue;
        out.push({el: el, h: Math.round(r.height)});
      } catch (e) {}
    }
    return out;
  }

  window.__sbRoom = function(gap){
    if (typeof gap === 'number') GAP = gap;
    try {
      if (window.top !== window) return;
      var list = fixedTopElements();
      // 站点自带固定头 → 给 body 加与之一致的 padding，避免遮住正文
      if (list.length){
        var h = 0;
        for (var i = 0; i < list.length; i++) h = Math.max(h, list[i].h);
        ensureStyle();
        document.documentElement.style.setProperty('--sb-room-top', (h + GAP) + 'px');
        document.documentElement.classList.add('__sb-room-pad');
      } else {
        document.documentElement.classList.remove('__sb-room-pad');
      }
    } catch (e) {}
  };

  window.__sbRoom(0);
})();
