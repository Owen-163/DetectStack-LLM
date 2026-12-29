// Run with node tests/web_history.cjs. Exercise the same JS shipped by the web app.
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');
const page = fs.readFileSync(path.join(__dirname, '../apps/web/index.html'), 'utf8');
for (const [, code] of page.matchAll(/<script>([\s\S]*?)<\/script>/g)) new vm.Script(code);

const storage = new Map();
const context = vm.createContext({
  window: {},
  localStorage: {getItem: key => storage.get(key) ?? null, setItem: (key, data) => storage.set(key, data)},
  renderHistory() {},
  fetch: async () => ({ok: true, json: async () => ({
    profile: 'generic_coco', normal_classes: ['person'], classes: {person: '人员'}
  })})
});
function section(from, to) {
  const start = page.indexOf(from);
  const end = page.indexOf(to, start);
  assert.ok(start >= 0 && end > start);
  vm.runInContext(page.slice(start, end), context);
}
section('let ACTIVE_PROFILE_ID=', "document.addEventListener('DOMContentLoaded', async");
section('let HISTORY_KEY=', 'function computeDiseaseCounts(');
async function verify() {
  const key = 'detectstack_llm_history';
  storage.set(key, JSON.stringify([{topDisease: '健康', isHealthy: true, detections: []}]));
  assert.equal(context.loadHistory()[0].topDisease, '未知');
  context.addToHistory({detections: []});
  assert.equal(context.loadHistory()[0].isHealthy, false);
  context.addToHistory({detections: [{class:'Healthy', confidence:0.99}, {class:'Esca', confidence:0.7}]});
  assert.equal(context.loadHistory()[0].topDisease, '褐斑病');
  context.window.DETECTSTACK_API_BASE = 'http://127.0.0.1:7860';
  let seenUrl = '';
  context.fetch = async (url) => {
    seenUrl = url;
    return {ok: true, json: async () => ({
      profile: 'generic_coco', normal_classes: ['person'], classes: {person: '人员'}
    })};
  };
  await context.hydrateProfileFromServer();
  assert.equal(seenUrl, 'http://127.0.0.1:7860/api/health');
  assert.equal(context.loadHistory().length, 0);
  context.addToHistory({detections: [{class:'person', confidence:0.9}]});
  assert.equal(context.loadHistory()[0].isHealthy, true);
  assert.equal(JSON.parse(storage.get(key))[0].topDisease, '褐斑病');

  function makeEl(id) {
    const classes = new Set();
    return {
      id,
      _textContent: '',
      _innerHTML: '',
      style: {},
      dataset: {},
      children: [],
      listeners: {},
      classList: {
        add: c => classes.add(c),
        remove: c => classes.delete(c),
        toggle: (c, force) => { if (force === undefined ? !classes.has(c) : force) classes.add(c); else classes.delete(c); },
        contains: c => classes.has(c)
      },
      set textContent(v) {
        this._textContent = String(v);
        this._innerHTML = String(v).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
      },
      get textContent() { return this._textContent; },
      set innerHTML(v) { this._innerHTML = v; this.children = []; },
      get innerHTML() { return this._innerHTML; },
      appendChild(child) { this.children.push(child); },
      addEventListener(ev, fn) { this.listeners[ev] = fn; }
    };
  }
  const elements = new Map([
    'runtimeStatusBar', 'statusModeBadge', 'statusProfileChip', 'statusDetectorChip', 'statusProviderChip',
    'envMonitorCard', 'diseaseClimateCard', 'trendChartTitle', 'heroClassCount', 'heroClassLabel',
    'domainClassesTitle', 'domainClassesList',
    'results', 'singleResultView', 'batchResultView', 'backToBatchBtn',
    'resultImg', 'inferTime', 'detCount', 'severityBadges', 'thinkText', 'adviceBlocks'
  ].map(id => {
    const el = makeEl(id);
    el.src = '';
    el.scrollIntoView = () => {};
    return [id, el];
  }));
  let batchGridEl = null;
  context.document = {
    getElementById: id => (id === 'batchGrid' ? batchGridEl : (elements.get(id) || null)),
    createElement: tag => makeEl(tag)
  };
  context.MODEL_PROFILES = {'后端配置 LLM': {badge:'可配置', title:'LLM', think:'', loading:'加载中'}};
  context.CURRENT_MODEL = '后端配置 LLM';
  context.lucide = {createIcons() {}};
  context.fetch = async () => ({ok: true, json: async () => ({
    profile: 'generic_coco', profile_name: 'Generic COCO', normal_classes: ['person'],
    classes: {person:'人员', bicycle:'自行车', car:'汽车', motorcycle:'摩托车', airplane:'飞机', bus:'公交车', train:'火车', truck:'卡车'},
    detector_backend: 'onnx', detector_loaded: false, llm_configured: true, provider_name: 'openai_compatible', ai_model: 'demo', mock_mode: false
  })});
  await context.hydrateProfileFromServer();
  assert.equal(elements.get('envMonitorCard').classList.contains('hidden'), true);
  assert.equal(elements.get('diseaseClimateCard').classList.contains('hidden'), true);
  assert.equal(elements.get('heroClassLabel').textContent, '检测类别');
  assert.equal(elements.get('heroClassCount').textContent, '8');
  assert.equal(elements.get('statusModeBadge').textContent, '已配置真实模型（待推理验证）');
  const listEl = elements.get('domainClassesList');
  assert.equal(listEl.children.length, 7); // 6 cards + expand button
  const toggleBtn = listEl.children[6];
  assert.match(toggleBtn.textContent, /展开全部 8 个类别/);
  toggleBtn.listeners.click();
  assert.equal(listEl.children.length, 9); // 8 cards + collapse button
  listEl.children[8].listeners.click();
  assert.equal(listEl.children.length, 7);

  // Batch -> click detail -> back to batch -> single diagnosis regression check
  section('function showLoadingState(){', '// ===== STREAM HANDLER =====');
  section('function markInferenceVerified(){', 'function handleStreamEvent(data){');
  section('const MODULE_NAMES=[', 'function parseAdvice(text){');
  context.parseAdvice = text => [String(text || '')];
  const origSetInner = Object.getOwnPropertyDescriptor(elements.get('batchResultView'), 'innerHTML').set;
  Object.defineProperty(elements.get('batchResultView'), 'innerHTML', {
    set(v) { origSetInner.call(this, v); batchGridEl = makeEl('batchGrid'); },
    get() { return this._innerHTML; }
  });
  const sampleA = {filename: 'a.jpg', image: 'IMG_A', detections: [{class:'scratch', confidence:0.9}], time_ms: 5.0, thinking: '', advice: '1. 缺陷概览：划痕'};
  const sampleB = {filename: 'b.jpg', image: 'IMG_B', detections: [{class:'ok', confidence:0.95}], time_ms: 4.0, thinking: '', advice: '1. 缺陷概览：合格'};
  const sampleErr = {filename: '<bad>.jpg', error: '无法读取图片'};

  // Mixed batch [valid, error] must preserve earlier card onclick handlers
  context.showBatchResults([sampleA, sampleErr]);
  assert.equal(elements.get('singleResultView').classList.contains('hidden'), true);
  assert.equal(elements.get('batchResultView').classList.contains('hidden'), false);
  assert.equal(batchGridEl.children.length, 2);
  assert.equal(typeof batchGridEl.children[0].onclick, 'function');
  assert.match(batchGridEl.children[1].innerHTML, /&lt;bad&gt;\.jpg/);

  // Clicking a batch item must not fail with null resultImg and must not duplicate history
  const histLenBefore = context.loadHistory().length;
  batchGridEl.children[0].onclick();
  assert.equal(context.loadHistory().length, histLenBefore);
  assert.equal(elements.get('singleResultView').classList.contains('hidden'), false);
  assert.equal(elements.get('batchResultView').classList.contains('hidden'), true);
  assert.equal(elements.get('resultImg').src, 'data:image/jpeg;base64,IMG_A');
  assert.equal(elements.get('backToBatchBtn').classList.contains('hidden'), false);

  context.backToBatchResults();
  assert.equal(elements.get('singleResultView').classList.contains('hidden'), true);
  assert.equal(elements.get('batchResultView').classList.contains('hidden'), false);

  // Subsequent single diagnosis flow must keep resultImg intact
  context.showLoadingState();
  assert.equal(elements.get('singleResultView').classList.contains('hidden'), false);
  assert.equal(elements.get('batchResultView').classList.contains('hidden'), true);
  context.showResults(sampleB);
  assert.equal(elements.get('resultImg').src, 'data:image/jpeg;base64,IMG_B');

  // User-facing "clear examples" must leave real observations intact even in a mixed history.
  const historyKey = 'detectstack_llm_history:generic_coco';
  const real = {time:'2026-12-29 12:00',topDisease:'person',conf:.8,isHealthy:true,detections:[{class:'person',confidence:.8}]};
  storage.set(historyKey, JSON.stringify([real, {...real,isDemo:true}]));
  context.clearDemoData();
  assert.deepEqual(JSON.parse(storage.get(historyKey)), [real]);
  // Starting a new single diagnosis or receiving upstream failure must invalidate the old PDF.
  elements.set('exportBtn',makeEl('exportBtn'));
  context.showResults(sampleB,false);
  assert.equal(elements.get('exportBtn').disabled,false);
  context.showLoadingState();
  assert.equal(elements.get('exportBtn').disabled,true);
  assert.equal(vm.runInContext('lastDiagData', context),null);
  section('function failSingleResult(message){','function renderAdviceBlocks(text){');
  context.failSingleResult('unavailable');
  assert.equal(elements.get('adviceBlocks').textContent,'unavailable');
  // Runtime labels reflect the backend, not a local-storage pretend model selector.
  assert.doesNotMatch(page,/onclick="selectModel\(/);
  elements.set('modelBtnText',makeEl('modelBtnText'));
  section('function showBackendEngine(data){','// ===== DISEASE MODAL =====');
  context.showBackendEngine(null);
  assert.match(elements.get('modelBtnText').textContent,/待确认/);
  context.showBackendEngine({llm_configured:false,provider_name:'mock'});
  assert.match(elements.get('modelBtnText').textContent,/Mock/);
  context.showBackendEngine({llm_configured:true,provider_name:'local'});
  assert.match(elements.get('modelBtnText').textContent,/local/);

  console.log('Web syntax and profile history checks passed');
}
verify().catch(error => { console.error(error); process.exitCode = 1; });
