'use strict';

// アプリは、図の文と配色を 1 回だけ送る。ページは、図の「幅 高さ」か、描けなかったことだけを返す
addEventListener('message', async ({ data, ports: [port] }) => {
  try {
    const { source, theme, isZoomable } = JSON.parse(data);
    mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'strict',
      maxTextSize: 50000,
      maxEdges: 500,
      suppressErrorRendering: true,
      theme: 'base',
      fontFamily: 'sans-serif',
      themeVariables: theme,
    });
    const { svg } = await mermaid.render('diagram', source);
    document.body.innerHTML = svg;
    const drawn = document.querySelector('svg');
    const width = Math.ceil(drawn.viewBox.baseVal.width);
    const height = Math.ceil(drawn.viewBox.baseVal.height);
    if (!isZoomable) showWhenFitting(drawn, width, height);
    port.postMessage(`${width} ${height}`);
  } catch {
    port.postMessage('failed');
  }
}, { once: true });

// アプリは、図の大きさを受け取ってから、枠を図と同じ縦横の比にする。その前に描くと、縮んだ図が見えてから動く
function showWhenFitting(drawn, width, height) {
  // 枠の大きさは、画素の数に合わせて丸めてある
  const fits = () => Math.abs(innerWidth * height - innerHeight * width) <= 2 * (width + height);
  const show = () => { drawn.style.visibility = 'visible'; };
  if (fits()) return;
  drawn.style.visibility = 'hidden';
  addEventListener('resize', () => { if (fits()) show(); });
  // 枠が図の比にならなくても、見えないままにはしない
  setTimeout(show, 3000);
}
