'use strict';

// アプリは、図の文と配色を 1 回だけ送る。ページは、図の「幅 高さ」か、描けなかったことだけを返す
addEventListener('message', async ({ data, ports: [port] }) => {
  try {
    const { source, theme } = JSON.parse(data);
    // Mermaid は文字の幅を測って箱の大きさを決めるため、先に書体を読む
    await Promise.all([400, 600].map((weight) => document.fonts.load(`${weight} 14px Plex`, source)));
    mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'strict',
      maxTextSize: 50000,
      maxEdges: 500,
      suppressErrorRendering: true,
      theme: 'base',
      fontFamily: 'Plex, sans-serif',
      themeVariables: theme,
    });
    const { svg } = await mermaid.render('diagram', source);
    document.body.innerHTML = svg;
    const { width, height } = document.querySelector('svg').viewBox.baseVal;
    port.postMessage(`${Math.ceil(width)} ${Math.ceil(height)}`);
  } catch {
    port.postMessage('failed');
  }
}, { once: true });
