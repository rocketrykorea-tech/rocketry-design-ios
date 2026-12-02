// SPDX-License-Identifier: GPL-3.0-or-later
// Checks the screens by using them (not part of the app). ServeWeb.java serves it next to the app's
// files; in the page's console: load it as a script, then await uiCheck(). It replaces the design.
'use strict';

async function uiCheck() {
  const done = [];
  // Also draws, because a hidden browser pane does not report new sizes.
  const wait = ms => new Promise(resolve => setTimeout(() => { for (const r of Sketch.all) { const s = r.deref(); if (s) s.draw(); } resolve(); }, ms));
  const check = (condition, what) => { if (!condition) throw new Error(`${what} (after: ${done[done.length - 1]})`); };
  const until = async (condition, what, ms = 20000) => {
    for (let t = 0; t < ms; t += 50) { if (condition()) return; await wait(50); }
    check(false, 'Timed out: ' + what);
  };
  const $ = selector => document.querySelector(selector);
  const click = (target, what) => {
    const element = typeof target === 'string' ? $(target) : target;
    check(element && !element.disabled && element.getClientRects().length, 'Cannot press ' + (what || target));
    element.click();
  };
  const named = (text, root = document) => [...root.querySelectorAll('button')].filter(b => b.getClientRects().length && b.textContent.trim() === text).pop();
  const idle = () => until(() => !busy, 'idle');
  const mouse = (canvas, type, x, y) => {
    const box = canvas.getBoundingClientRect();
    (type === 'mousedown' ? canvas : window).dispatchEvent(new MouseEvent(type, { clientX: box.left + x, clientY: box.top + y, bubbles: true, cancelable: true, button: 0 }));
  };
  const tap = (canvas, p) => { mouse(canvas, 'mousedown', p.x, p.y); mouse(canvas, 'mouseup', p.x, p.y); };
  const type = (input, text) => {
    input.focus();
    input.value = text;
    input.dispatchEvent(new Event('input', { bubbles: true }));
    input.dispatchEvent(new Event('change', { bubbles: true }));
  };
  const field = (panel, key) => panel.box.querySelector(`[data-field="${key}"]`);
  const errors = [], log = console.error;
  console.error = (...a) => { errors.push(a.map(String).join(' ')); log(...a); };

  try {
    // ---- Building, as a person does it
    dirty = false;
    click(ui.create);
    await idle();
    check(S.rows.length === 3 && !ui.examplesCard.hidden && ui.chosenCard.hidden, 'first screen');
    check(ui.calculate.disabled, 'a nose cone can be flown');
    click('[data-step=fins]');
    check($('#status').classList.contains('bad') && S.rows.length === 3, 'fins without a body');
    click('[data-step=body]');
    check(S.built.body && !ui.examplesButton.hidden && !ui.chosenCard.hidden, 'body');
    click('[data-step=fins]');
    click('.sheet [data-key=Trapezoidal]');
    check(S.built.fins && !$('.sheet'), 'fins');
    click('[data-step=motor]');
    check($('.screen h2').textContent && $('.screen .item[aria-selected=true]').dataset.digest === info.defaultMotor, 'default motor');
    click('.screen > .row .icon');
    check(!S.mounts.length && !$('.screen'), 'closing the motors added one');
    click('[data-step=motor]');
    const searching = $('.screen input[type=search]');
    type(searching, 'estes a3-4t');
    check(document.querySelectorAll('.screen [data-digest]').length >= 1 && $('.screen [data-digest]').dataset.digest === info.defaultMotor, 'search');
    click(named(tr('Use this motor', '이 모터 사용')));
    check(S.mounts.length === 1 && S.mounts[0].motor.name === 'Estes A3-4T' && S.mounts[0].motor.delay === '4.0', 'motor ' + JSON.stringify(S.mounts));
    click('[data-step=recovery]');
    click('.sheet [data-key=Parachute]');
    check(S.built.recovery && ui.quick.textContent.endsWith('2.09 cal'), 'built ' + ui.quick.textContent);
    done.push('build');

    // ---- Simulation and plot
    click(named(tr('Ready: go to Launch', '조립 완료! 발사 탭으로')));
    check(tab === 'launch' && ui.missing.hidden, 'launch tab');
    click(ui.calculate);
    check(busy && ui.calculate.disabled, 'busy');
    await idle();
    check(Math.abs(flight.stats[0].value - 134.288379) < 0.002 && Math.abs(flight.stats[6].value - 3.105908) < 0.002, 'flight ' + JSON.stringify(flight.stats));
    check(ui.headline.textContent.includes('134.29 m') && !ui.results.hidden, 'result ' + ui.headline.textContent);
    check(ui.variables.querySelectorAll('input').length === 6 && ui.plot.panels.length === 2, 'variables');
    for (const input of ui.variables.querySelectorAll('input')) if (!input.checked) input.click();
    await wait(100);
    check(ui.plot.panels.length === 5, 'panels ' + ui.plot.panels.length); // m, m/s, m/s², N (two lines), cal
    const marks = ui.plot.marks;
    check(marks.length >= 3 && marks.every((a, i) => marks.every((b, k) => i >= k || a.row !== b.row || a.right < b.left || b.right < a.left)), 'event names overlap');
    const w = ui.plot.canvas.clientWidth;
    tap(ui.plot.canvas, { x: w / 2, y: 60 });
    check(ui.plot.cursor > 0, 'reading values');
    ui.plot.canvas.scrollIntoView();
    const box = ui.plot.canvas.getBoundingClientRect();
    ui.plot.canvas.dispatchEvent(new WheelEvent('wheel', { deltaY: -300, ctrlKey: true, clientX: box.left + w / 2, clientY: box.top + 60, cancelable: true }));
    check(ui.plot.zoomed(), 'zoom');
    const from = ui.plot.from;
    mouse(ui.plot.canvas, 'mousedown', w / 2, 80);
    for (let i = 1; i <= 6; i++) mouse(ui.plot.canvas, 'mousemove', w / 2 - 10 * i, 80);
    mouse(ui.plot.canvas, 'mouseup', w / 2 - 60, 80);
    check(ui.plot.from > from, 'moving the plot');
    tap(ui.plot.canvas, { x: ui.plot.button.x + 10, y: ui.plot.button.y + 10 });
    check(!ui.plot.zoomed(), 'show all');
    click(ui.enlarge);
    await wait(100);
    check($('.screen canvas.plot').clientHeight > 400, 'full plot');
    click('.screen > .row .icon');
    done.push('flight');

    // ---- Parts: picking in the drawing, settings, refused values, undo
    showTab('design');
    await wait(100);
    for (const kind of ['nosecone', 'bodytube', 'trapezoidfin', 'innertube', 'parachute']) {
      const row = S.rows.find(r => r.icon === kind), point = ui.rocket.pointOf(row.id);
      check(point, 'no place to tap ' + kind);
      tap(ui.rocket.canvas, point);
      check(S.selected === row.id && ui.chosenName.textContent === row.name, 'picked ' + kind);
    }
    click('[data-step=fins]');
    check(tab === 'parts' && detail && S.rows[selectedRow()].icon === 'trapezoidfin' && !ui.detail.hidden, 'part page');
    const revision = JSON.stringify(S.fields);
    type(field(ui.settings, 'Height'), '-5');
    check(JSON.stringify(S.fields) === revision && field(ui.settings, 'Height').getAttribute('aria-invalid') === 'true'
      && $('#status').classList.contains('bad'), 'refused value');
    const height = field(ui.settings, 'Height'), before = height.value;
    type(height, '35,5');
    check(height === field(ui.settings, 'Height') && Number(height.value) === 35.5 && !height.hasAttribute('aria-invalid'), 'height ' + height.value);
    check(stale && !ui.staleNote.hidden, 'old result not marked');
    click(named(tr('Undo', '실행 취소'), ui.detail));
    check(field(ui.settings, 'Height').value === before, 'undo');
    check(field(ui.settings, 'Height').inputMode === 'decimal' && field(ui.settings, 'AxialOffset').inputMode === 'text', 'keyboard for a position');
    const basic = ui.settings.box.querySelectorAll('[data-field]').length;
    ui.settings.switch.click();
    check(ui.settings.box.querySelectorAll('[data-field]').length > basic, 'advanced settings');
    ui.settings.switch.click();
    const select = field(ui.settings, 'Material') || ui.settings.box.querySelector('select');
    select.value = select.value === '0' ? '1' : '0';
    select.dispatchEvent(new Event('change', { bubbles: true }));
    check(S.canUndo, 'choice');
    edit('undo');
    const name = field(ui.settings, ui.settings.all.find(f => f.kind === 'TEXT').key);
    type(name, '날개 <img src=x onerror=alert(1)> 日本 🚀');
    check(S.rows[selectedRow()].name === '날개 <img src=x onerror=alert(1)> 日本 🚀' && !document.querySelector('#app img'), 'name is shown as text');
    edit('undo');
    showList();
    check(!ui.list.hidden && ui.tree.children.length === S.rows.length, 'list');
    click(ui.tree.children[1]);
    check(selectedRow() === 1 && !ui.addHere.disabled, 'stage page');
    click(ui.addHere);
    check($('.sheet [data-key=Bodytube]') && !$('.sheet [data-key=Parachute]'), 'desktop placement rules');
    click('.sheet .actions button');
    check(!$('.sheet'), 'sheet closed');
    done.push('parts');

    // ---- Launch conditions and a typed value that is not applied yet
    showTab('launch');
    ui.pages.launch.querySelector('.card .check input[type=checkbox]:not([data-series])').click();
    const wind = field(ui.conditions, 'Average');
    check(wind && wind.getClientRects().length, 'conditions');
    // The iPhone's number keyboard has no minus sign.
    check(wind.inputMode === 'decimal' && field(ui.conditions, 'LaunchRodAngle').inputMode === 'text', 'keyboard');
    type(wind, 'abc');
    check($('#status').classList.contains('bad'), 'bad wind');
    type(wind, '3');
    check(Number(field(ui.conditions, 'Average').value) === 3 && stale, 'wind');
    const kept = flight;
    click(ui.calculate);
    await idle();
    check(flight !== kept && previous === kept && !ui.beforeNote.hidden && !stale && ui.headline.textContent.includes(tr('Before ', '이전 ').trim()), 'second run');
    done.push('conditions');

    // ---- Freeform fins
    showTab('design');
    click('#app .page:not([hidden]) .tile[data-key=Freeform]');
    await wait(150);
    const canvas = $('.screen canvas.fin');
    check(canvas && S.fin, 'fin editor');
    const buttons = () => [...document.querySelectorAll('.screen .button')], apply = () => buttons().pop();
    const inputs = () => [...document.querySelectorAll('.screen input')];
    const count = S.fin.points.length, shape = JSON.stringify(S.fin.points), x = Number(inputs()[0].value);
    const sketch = [...Sketch.all].map(r => r.deref()).find(s => s && s.canvas === canvas), p = { x: sketch.sx(sketch.points[1][0]), y: sketch.sy(sketch.points[1][1]) };
    mouse(canvas, 'mousedown', p.x, p.y);
    for (let i = 1; i <= 5; i++) mouse(canvas, 'mousemove', p.x + 4 * i, p.y);
    mouse(canvas, 'mouseup', p.x + 20, p.y);
    const moved = Number(inputs()[0].value);
    check(moved > x && Number.isInteger(moved * 2) && !apply().disabled, `dragged ${x} to ${moved}`);
    type(inputs()[0], '500');
    check(apply().disabled, 'a crossing shape can be applied');
    click('.screen > .row .icon');
    check($('.sheet'), 'closing a changed shape without asking');
    click('.sheet .actions button');
    type(inputs()[0], '12');
    click(named(tr('Add point', '점 추가')));
    click(apply());
    check(!$('.screen') && S.fin.points.length === count + 1 && S.fin.points[1][0] === 12, 'applied ' + JSON.stringify(S.fin));
    edit('undo');
    check(JSON.stringify(S.fin.points) === shape, 'undo of the shape');
    edit('undo');
    check(!S.fin, 'undo of the fins');
    done.push('fins');

    // ---- Files
    const rows = S.rows.map(r => r.name).join();
    click(ui.save);
    await until(() => browser.saved && !busy && !dirty, 'saved');
    check(browser.saved.name === 'rocketry-design.ork' && atob(browser.saved.data).includes('<openrocket'), 'saved file');
    click(ui.create);
    check(!$('.sheet'), 'asked although everything is saved');
    await idle();
    check(S.rows.length === 3 && !flight && ui.results.hidden, 'new design');
    browser.nextFile = { data: browser.saved.data };
    click(ui.open);
    await until(() => S.rows.length > 3 && !busy, 'opened');
    check(S.rows.map(r => r.name).join() === rows && !dirty, 'opened design');
    browser.nextFile = { data: btoa('not a rocket') };
    click(ui.open);
    await until(() => $('#status').classList.contains('bad'), 'broken file');
    check(S.rows.map(r => r.name).join() === rows, 'a broken file replaced the design');
    browser.nextFile = { error: 'large' };
    say('');
    click(ui.open);
    await until(() => $('#status').textContent.includes('8'), 'large file');
    edit('build', ['Streamer']);
    click(ui.create);
    check($('.sheet') && S.rows.length > 3, 'unsaved changes are not asked about');
    click('.sheet .actions button');
    await wait(1200);
    const stored = JSON.parse(sessionStorage.getItem('kept'));
    check(stored.dirty && stored.language === info.language && atob(stored.ork).includes('streamer'), 'kept design');
    rocketryOpenFile({ data: browser.saved.data }); // from Files or another app
    check($('.sheet'), 'a file from outside replaced unsaved changes');
    click(named(tr('Discard', '버리기')));
    await idle();
    check(S.rows.map(r => r.name).join() === rows, 'file from outside');
    done.push('files');

    // ---- Examples
    click(ui.examplesButton);
    await until(() => [...document.querySelectorAll('.gallery canvas')].length === 12, 'gallery');
    await until(() => exampleCache.size === 12, 'all examples');
    click(document.querySelectorAll('.gallery .example')[0]);
    await until(() => exampleCache.get('simple').flight, 'example flight');
    check(exampleCache.get('simple').flight.apogee > 300 && document.querySelectorAll('.screen').length === 2, 'example page');
    click(named(tr('Open this rocket', '이 로켓 열기')));
    await idle();
    check(!$('.screen') && S.figure.summary.name === info.examples[0].name, 'opened example');
    done.push('examples');

    // ---- ROCKETRY
    click(ui.tabs.company);
    const links = [...document.querySelectorAll('[data-url]')];
    check(links.length >= (info.language === 'ko' ? 10 : 9), 'links ' + links.length);
    for (const link of links) {
      browser.opened = null;
      click(link, link.dataset.url);
      await wait(20);
      check(browser.opened === link.dataset.url && /^(https:|tel:\+?\d+$)/.test(browser.opened), 'link ' + link.dataset.url);
    }
    const mail = [...ui.pages.company.querySelectorAll('.item')].find(b => b.textContent.includes(LINKS.EMAIL));
    for (let i = 0; i < 4; i++) {
      click(mail);
      click(document.querySelectorAll('.sheet .option')[i]);
      await wait(20);
      const url = decodeURIComponent(browser.opened);
      check(url.startsWith(`mailto:${LINKS.EMAIL}?subject=[Rocketry Design] `) && (i === 3) === url.includes('&body='), 'mail ' + url);
    }
    browser.noApps = true;
    click(links[0]);
    await wait(20);
    check($('#status').classList.contains('bad'), 'no app for a link');
    browser.noApps = false;
    click(named(tr('Engine & license', '엔진 및 라이선스')));
    click(named(tr('Read the license', '라이선스 전문')));
    check($('.sheet pre').textContent.includes('GNU GENERAL PUBLIC LICENSE') && $('.sheet pre').textContent.includes('TeaVM'), 'license');
    click('.sheet .actions button');
    click(named(tr('Privacy', '개인정보 안내')));
    check($('.sheet').textContent.includes(LINKS.PRIVACY), 'privacy');
    click('.sheet .actions button');
    done.push('company');

    // ---- Languages
    click(ui.language);
    check([...document.querySelectorAll('.sheet .option')].map(o => o.lang).join() === 'ko,en,ja,zh-Hans,es,fr,de'
      && $('.sheet .option[aria-selected=true]').lang === info.language, 'languages');
    click('.sheet .actions button');
    done.push('languages');

    // ---- Nothing is wider than the screen
    for (const name of TABS) {
      showTab(name);
      const page = ui.pages[name];
      check(page.scrollWidth <= page.clientWidth, `${name} is ${page.scrollWidth - page.clientWidth} px too wide`);
    }
    check(document.documentElement.scrollWidth <= innerWidth, 'the frame is too wide');
    // One error is expected: the broken file above.
    const unexpected = errors.filter(e => !/^Error: Unsupported or corrupt file/.test(e));
    check(!unexpected.length, 'console: ' + unexpected.join('; '));
    done.push('layout');
    return `PASS ${info.language} ${innerWidth}x${innerHeight}: ${done.join(', ')}` + (errors.length ? ` | logged: ${errors.join('; ').slice(0, 200)}` : '');
  } catch (error) {
    return `FAIL ${info.language}: ${error.message}\nlogged: ${errors.join('; ').slice(0, 400)}\n${(error.stack || '').slice(0, 500)}`;
  } finally {
    console.error = log;
    document.querySelectorAll('.shade, .screen').forEach(e => e.remove());
    dirty = false;
    newDesign();
    await wait(1500);
  }
}
