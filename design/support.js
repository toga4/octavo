// 画面のファイル (*.dc.html) を、キャンバスの外で描くための小さな代用品。
// テンプレートを 1 回だけ展開する。ボタンを押しても動かない

class DCLogic {
  constructor(props) {
    this.props = props;
    this.state = {};
  }

  setState(changes) {
    this.state = { ...this.state, ...changes };
  }
}

const HOLE = /^\{\{([^}]+)\}\}$/;

function lookUp(path, scope) {
  const name = path.trim();
  if (name === 'true') return true;
  if (name === 'false') return false;
  return name.split('.').reduce((value, key) => value?.[key], scope);
}

const fill = (text, scope) => text.replace(/\{\{([^}]+)\}\}/g, (_, path) => lookUp(path, scope) ?? '');

function read(node, attribute, scope) {
  const text = node.getAttribute(attribute) ?? '';
  const hole = text.match(HOLE);
  return hole ? lookUp(hole[1], scope) : fill(text, scope);
}

async function renderChildren(node, scope, parent) {
  for (const child of [...node.childNodes]) await render(child, scope, parent);
}

async function render(node, scope, parent) {
  if (node.nodeType === Node.TEXT_NODE) {
    parent.append(fill(node.data, scope));
  } else if (node.nodeType === Node.ELEMENT_NODE) {
    await (TAGS[node.localName] ?? renderElement)(node, scope, parent);
  }
}

const TAGS = {
  async 'sc-if'(node, scope, parent) {
    if (read(node, 'value', scope)) await renderChildren(node, scope, parent);
  },
  async 'sc-for'(node, scope, parent) {
    for (const [index, item] of (read(node, 'list', scope) ?? []).entries()) {
      await renderChildren(node, { ...scope, [node.getAttribute('as')]: item, $index: index }, parent);
    }
  },
  async 'dc-import'(node, scope, parent) {
    const props = {};
    for (const { name } of node.attributes) {
      props[name.replace(/-(\w)/g, (_, letter) => letter.toUpperCase())] = read(node, name, scope);
    }
    const source = await (await fetch(`${props.name}.dc.html`)).text();
    parent.append(await mount(new DOMParser().parseFromString(source, 'text/html'), props));
  },
};

async function renderElement(node, scope, parent) {
  const element = node.cloneNode(false);
  for (const { name, value } of [...node.attributes]) {
    const filled = HOLE.test(value) ? read(node, name, scope) : fill(value, scope);
    const isAria = name.startsWith('aria');
    if (name.startsWith('on') || filled === undefined || (filled === false && !isAria)) {
      element.removeAttribute(name);
    } else {
      element.setAttribute(name, filled === true && !isAria ? '' : filled);
    }
  }
  if (node.localName === 'textarea' && node.hasAttribute('value')) {
    element.textContent = read(node, 'value', scope);
  } else {
    await renderChildren(node, scope, element);
  }
  parent.append(element);
}

async function mount(source, props) {
  const root = source.querySelector('x-dc');
  const helmet = root.querySelector('helmet');
  for (const child of [...helmet.children]) document.head.append(document.importNode(child, true));
  helmet.remove();
  const script = source.querySelector('[data-dc-script]').textContent;
  const Component = new Function('DCLogic', `${script};return Component`)(DCLogic);
  const fragment = document.createDocumentFragment();
  await renderChildren(root, new Component(props).renderVals(), fragment);
  return fragment;
}

addEventListener('DOMContentLoaded', async () => {
  const source = new DOMParser().parseFromString(document.documentElement.outerHTML, 'text/html');
  // キャンバスと同じく、data-props の既定値を渡す。読み込んだ部品には渡さない
  const settings = JSON.parse(source.querySelector('[data-dc-script]').dataset.props ?? '{}');
  const defaults = Object.entries(settings).filter(([, value]) => value.default !== undefined);
  document.body.replaceChildren(await mount(source, Object.fromEntries(defaults.map(([name, value]) => [name, value.default]))));
});
