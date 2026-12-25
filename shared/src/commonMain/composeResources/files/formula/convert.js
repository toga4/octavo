// MathJax を読み込んだ後に動かし、TeX を SVG にする関数を作る。画面も通信も無い、JavaScript だけの環境で動く
'use strict';

globalThis.MathJax ??= {};

globalThis.convert = (() => {
  const {
    mathjax: { mathjax },
    adaptors: { liteAdaptor: { liteAdaptor } },
    handlers: { html_ts: { RegisterHTMLHandler } },
    input: { tex_ts: { TeX } },
    output: { svg_ts: { SVG }, fonts },
  } = MathJax._;

  // 文字ごとの書体は、すべて先に読み込んである。ここに無いものは、端末の書体に任せる
  mathjax.asyncLoad = () => {};
  mathjax.asyncIsSynchronous = true;

  /** SVG の中での、文字の大きさと、周りに足す余白 */
  const EM = 1000;
  const MARGIN = 60;

  const adaptor = liteAdaptor();
  RegisterHTMLHandler(adaptor);
  const output = new SVG({
    fontCache: 'none',
    fontData: fonts['mathjax-newcm'].svg_ts.MathJaxNewcmFont,
    linebreaks: { inline: false },
  });
  const page = mathjax.document('', {
    // 数式が別の数式の書き方を変えたり、リンクを開いたりする命令は入れない
    InputJax: new TeX({ packages: ['base', 'ams', 'boldsymbol', 'braket', 'cancel', 'color', 'mathtools', 'textmacros'] }),
    OutputJax: output,
  });
  output.font.loadDynamicFilesSync();

  // MathJax は、線の太さと種類を CSS で決め、文字には太さ 0 の線を付ける。
  // アプリの SVG の部品は、CSS を読まず、太さ 0 の線を細い線として描くため、線の要素にだけ書き込む
  const drawLines = (node, color) => {
    if (adaptor.kind(node).startsWith('#')) return;
    const get = (name) => adaptor.getAttribute(node, name);
    const set = (name, value) => adaptor.setAttribute(node, name, value);
    const fill = get('fill') && get('fill') !== 'none' ? get('fill') : color;
    const isRule = adaptor.kind(node) === 'line' || get('data-frame');
    const width = get('stroke-width') || (isRule ? '70' : '0');
    if (width === '0') {
      adaptor.removeAttribute(node, 'stroke');
      adaptor.removeAttribute(node, 'stroke-width');
    } else {
      set('stroke', fill);
      set('stroke-width', width);
    }
    if (isRule) {
      set('fill', 'none');
      if (adaptor.hasClass(node, 'mjx-dashed')) set('stroke-dasharray', '140');
      if (adaptor.hasClass(node, 'mjx-dotted')) set('stroke-dasharray', '70');
    }
    adaptor.childNodes(node).forEach((child) => drawLines(child, fill));
  };

  // MathJax は、伸びる括弧や矢印の中ほどを長めに描き、入れ子の svg の枠で切り取る。
  // 枠で切り取らない部品があるため、切り取る範囲を clipPath で書く
  const clipPieces = (svg) => {
    const pieces = adaptor.tags(svg, 'svg').filter((node) => node !== svg);
    pieces.forEach((piece, index) => {
      const get = (name) => Number(adaptor.getAttribute(piece, name));
      const [x, y, width, height] = adaptor.getAttribute(piece, 'viewBox').split(' ').map(Number);
      const id = `piece-${index}`;
      const clip = adaptor.node('clipPath', { id }, [adaptor.node('rect', { x, y, width, height })]);
      const move = `translate(${get('x') - x},${get('y') - y})`;
      const group = adaptor.node('g', { transform: move, 'clip-path': `url(#${id})` }, adaptor.childNodes(piece));
      adaptor.replace(group, piece);
      adaptor.insert(clip, group);
    });
  };

  // 長さは、文字の大きさに対する倍率で返す。描けなければ、空の文字列を返す
  return ({ source, isBlock }) => {
    const svg = adaptor.firstChild(page.convert(source, { display: isBlock }));
    const html = () => adaptor.outerHTML(svg);
    const viewBox = adaptor.getAttribute(svg, 'viewBox');
    // 書き方に誤りがあるか、行の右端に番号を付ける式のように、大きさが決まらない
    if (html().includes('data-mjx-error') || !viewBox) return '';
    drawLines(svg, 'currentColor');
    clipPieces(svg);
    const [left, top, width, height] = viewBox.split(' ').map(Number);
    // 斜めの文字は、枠から少しはみ出す
    const box = [left - MARGIN, top - MARGIN, width + 2 * MARGIN, height + 2 * MARGIN];
    adaptor.setAttribute(svg, 'viewBox', box.join(' '));
    return JSON.stringify({ svg: html(), width: box[2] / EM, ascent: -box[1] / EM, descent: (box[3] + box[1]) / EM });
  };
})();
