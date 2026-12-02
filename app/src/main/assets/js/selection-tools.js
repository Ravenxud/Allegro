/**
 * 3.1：**划词工具**（selection tools）。
 *
 * 监听页面文本选区，把选中文本和位置发给原生，由原生弹出工具条。
 *
 * 设计要点：
 * - 幂等：重复注入不重复监听（标记 `__sbSelectionBound`）
 * - 只在**非折叠**选区（真选中了一段文字）时上报
 * - 位置用选区最后一个 Range 的 rect（`getBoundingClientRect`）
 * - 选区清空（点空白/滚出）时发空串通知原生收起
 * - 不上报任何 URL、不上报整页文本——只有**用户选中的那一小段**
 */
(function () {
  if (window.__sbSelectionBound) return;
  window.__sbSelectionBound = true;

  var lastSent = '';

  function current() {
    var sel = window.getSelection ? window.getSelection() : null;
    if (!sel || sel.isCollapsed || sel.rangeCount === 0) return null;
    var text = String(sel.toString() || '').trim();
    if (!text) return null;
    var range = sel.getRangeAt(0);
    var rect = range.getBoundingClientRect();
    return {
      text: text,
      left: rect.left + (window.scrollX || 0),
      top: rect.top + (window.scrollY || 0),
      right: rect.right + (window.scrollX || 0),
      bottom: rect.bottom + (window.scrollY || 0)
    };
  }

  function send() {
    var info = current();
    if (!info) {
      if (lastSent !== '') {
        lastSent = '';
        if (window.__sbSelection) {
          window.__sbSelection(window.__sbBridgeSecret || '', '', 0, 0, 0, 0);
        }
      }
      return;
    }
    // 避免同一选区重复上报（鼠标拖动过程中 mousemove 会频繁触发）
    var key = info.text + '|' + info.left + '|' + info.top;
    if (key === lastSent) return;
    lastSent = key;
    if (window.__sbSelection) {
      window.__sbSelection(
        window.__sbBridgeSecret || '',
        info.text,
        info.left,
        info.top,
        info.right,
        info.bottom
      );
    }
  }

  // selectionchange 覆盖键盘/长按；mouseup 覆盖鼠标拖动结束
  document.addEventListener('selectionchange', function () {
    // 用 rAF 合并同一帧内的多次事件
    if (window.__sbSelScheduled) return;
    window.__sbSelScheduled = true;
    requestAnimationFrame(function () {
      window.__sbSelScheduled = false;
      send();
    });
  }, true);

  document.addEventListener('mouseup', function () {
    setTimeout(send, 0);
  }, true);

  // 页面失焦/切后台时收起
  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      lastSent = '';
      if (window.__sbSelection) {
        window.__sbSelection(window.__sbBridgeSecret || '', '', 0, 0, 0, 0);
      }
    }
  });
})();
