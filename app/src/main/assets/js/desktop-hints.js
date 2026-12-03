(function(){
  if (window.__sbDesktopHints) return;
  window.__sbDesktopHints = true;
  try {
    var meta = { mobile: false, platform: 'macOS', platformVersion: '14.0.0' };
    if (navigator.userAgentData) {
      Object.defineProperty(navigator, 'userAgentData', {
        configurable: true,
        get: function(){
          return {
            mobile: false,
            platform: 'macOS',
            brands: navigator.userAgentData.brands,
            getHighEntropyValues: function(){ return Promise.resolve(meta); },
            toJSON: function(){ return meta; }
          };
        }
      });
    }
    Object.defineProperty(navigator, 'platform', { configurable: true, get: function(){ return 'MacIntel'; } });
    Object.defineProperty(navigator, 'maxTouchPoints', { configurable: true, get: function(){ return 0; } });
  } catch (e) {}
})();
