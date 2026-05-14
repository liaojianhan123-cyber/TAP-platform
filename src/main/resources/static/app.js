/* ============================================================
 * TAP 平台前端控制台
 * Spring Boot context-path = /tap,所有 API 走 /tap/api/...
 * ============================================================ */

const API = '/tap/api';
let activeGovServiceId = null;
let activeMonServiceId = null;
let govTimer = null;
let monTimer = null;
const charts = {};

// ---------- 通用 ----------
async function get(path)  { const r = await fetch(API + path); return (await r.json()).data; }
async function post(path, body) {
    const r = await fetch(API + path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: body ? JSON.stringify(body) : null
    });
    return (await r.json()).data;
}
async function del(path)  { await fetch(API + path, { method: 'DELETE' }); }
function toast(msg, type='info') {
    const div = document.createElement('div');
    div.className = `alert alert-${type} position-fixed top-0 end-0 m-3`;
    div.style.zIndex = 9999;
    div.textContent = msg;
    document.body.appendChild(div);
    setTimeout(() => div.remove(), 2500);
}
function statusPill(s) {
    return `<span class="pill pill-${(s||'').toLowerCase()}">${s||'-'}</span>`;
}

// ============================================================
//  Tab 1: 规则管理
// ============================================================
async function loadRules() {
    const rules = await get('/rules');
    const tbody = document.getElementById('rulesTbody');
    tbody.innerHTML = rules.map(r => `
      <tr>
        <td>${r.id}</td>
        <td>${r.name}</td>
        <td><code>${r.triggerCondition||''}</code></td>
        <td><code>${r.action||''}</code></td>
        <td><span class="pill pill-running">${r.frequencyLevel||'-'}</span></td>
        <td>${r.enabled? '✅':'❌'}</td>
        <td>
          <button class="btn btn-sm btn-success" onclick="deployRule(${r.id})">部署</button>
          <button class="btn btn-sm btn-outline-danger" onclick="delRule(${r.id})">删除</button>
        </td>
      </tr>`).join('');
}

function openRuleModal() {
    document.getElementById('ruleForm').reset();
    new bootstrap.Modal(document.getElementById('ruleModal')).show();
}

async function submitRule() {
    const f = document.getElementById('ruleForm');
    const data = Object.fromEntries(new FormData(f).entries());
    data.enabled = 1;
    data.priority = Number(data.priority);
    await post('/rules', data);
    bootstrap.Modal.getInstance(document.getElementById('ruleModal')).hide();
    toast('规则已创建', 'success');
    await loadRules();
}

async function delRule(id) {
    if (!confirm('确认删除规则 ' + id + ' ?')) return;
    await del('/rules/' + id);
    await loadRules();
}

async function deployRule(id) {
    toast('正在部署:FreeMarker→编译→打包→Dubbo 注册...', 'info');
    try {
        const svc = await post('/rules/' + id + '/deploy');
        toast(`✅ 已生成微服务 #${svc.id} (${svc.interfaceName})`, 'success');
        await loadServices();
    } catch (e) {
        toast('部署失败: ' + e.message, 'danger');
    }
}

// ============================================================
//  Tab 2: 微服务
// ============================================================
async function loadServices() {
    const svcs = await get('/services');
    const tbody = document.getElementById('servicesTbody');
    tbody.innerHTML = svcs.map(s => `
      <tr>
        <td>${s.id}</td>
        <td>${s.serviceName}</td>
        <td><code style="font-size:.7rem">${s.interfaceName||'-'}</code></td>
        <td>${s.version||'-'}</td>
        <td>${s.weight||'-'}</td>
        <td>${statusPill(s.status)}</td>
        <td>
          <button class="btn btn-sm btn-outline-success" onclick="reg(${s.id})">注册</button>
          <button class="btn btn-sm btn-outline-warning" onclick="unreg(${s.id})">注销</button>
          <button class="btn btn-sm btn-primary" onclick="invokeFromTab(${s.id})">调用</button>
        </td>
      </tr>`).join('');

    // 同步刷新治理 / 监控选择框
    const opts = svcs.map(s => `<option value="${s.id}">#${s.id} ${s.serviceName}</option>`).join('');
    document.getElementById('govServiceSel').innerHTML = opts;
    document.getElementById('monServiceSel').innerHTML = opts;
    if (svcs.length && !activeGovServiceId) activeGovServiceId = svcs[0].id;
    if (svcs.length && !activeMonServiceId) activeMonServiceId = svcs[0].id;
}

async function reg(id) {
    try { await post('/services/' + id + '/register'); toast('已注册', 'success'); }
    catch (e) { toast('注册失败: ' + e.message, 'danger'); }
    await loadServices();
}
async function unreg(id) {
    try { await post('/services/' + id + '/unregister'); toast('已注销', 'success'); }
    catch (e) { toast('注销失败: ' + e.message, 'danger'); }
    await loadServices();
}
async function invokeFromTab(id) {
    const r = await post('/services/' + id + '/invoke');
    document.getElementById('invokeResult').innerHTML = `
      <div class="alert ${r.ok?'alert-success':'alert-danger'} mt-3">
        <b>调用 #${id} ${r.ok?'成功':'失败'}</b> · cost=${r.costMs}ms<br>
        <code>${r.result || r.error}</code>
      </div>`;
}

// ============================================================
//  Tab 3: 服务治理
// ============================================================
function govPickService() {
    activeGovServiceId = Number(document.getElementById('govServiceSel').value);
    govRefresh();
}
async function govRefresh() {
    if (!activeGovServiceId) return;
    // 状态
    const st = await get('/governor/' + activeGovServiceId + '/status');
    if (st) {
        if (st.circuitBreaker) {
            const cb = st.circuitBreaker;
            document.getElementById('cbState').textContent = cb.state;
            document.getElementById('cbState').className = 'pill pill-cb-' + cb.state;
            document.getElementById('cbFR').textContent = (cb.metrics.failureRate||0).toFixed(1) + '%';
            document.getElementById('cbCalls').textContent =
                cb.metrics.numberOfSuccessfulCalls + ' / ' + cb.metrics.numberOfFailedCalls;
            document.getElementById('cbReject').textContent = cb.metrics.numberOfNotPermittedCalls;
        }
        if (st.rateLimiter) {
            document.getElementById('rlAvail').textContent = st.rateLimiter.metrics.availablePermissions;
            document.getElementById('rlWait').textContent  = st.rateLimiter.metrics.numberOfWaitingThreads;
            document.getElementById('rlRate').textContent  = st.rateLimiter.config.limitForPeriod + '/s';
        }
        if (st.retry) {
            const m = st.retry.metrics;
            document.getElementById('rtS0').textContent = m.numberOfSuccessfulCallsWithoutRetryAttempt;
            document.getElementById('rtSR').textContent = m.numberOfSuccessfulCallsWithRetryAttempt;
            document.getElementById('rtF').textContent  =
                m.numberOfFailedCallsWithoutRetryAttempt + ' / ' + m.numberOfFailedCallsWithRetryAttempt;
        }
    }
    // 配置回填
    const cfg = await get('/governor/' + activeGovServiceId + '/config');
    if (cfg) {
        for (const [k,v] of Object.entries(cfg)) {
            const el = document.querySelector(`#govForm [name="${k}"]`);
            if (el) el.value = v;
        }
    }
}
async function govSaveConfig() {
    const f = document.getElementById('govForm');
    const data = Object.fromEntries(new FormData(f).entries());
    Object.keys(data).forEach(k => data[k] = data[k] === '' ? null : Number(data[k]) );
    data.serviceId = activeGovServiceId;
    await post('/governor/config', data);
    toast('治理配置已保存,新配置下次调用生效', 'success');
    govRefresh();
}
async function invokeOnce() {
    if (!activeGovServiceId) return;
    const r = await post('/services/' + activeGovServiceId + '/invoke');
    toast(`${r.ok?'✅':'❌'} ${r.result || r.error} (${r.costMs}ms)`,
          r.ok?'success':'danger');
    govRefresh();
}
async function invokeBatch(n) {
    if (!activeGovServiceId) return;
    const r = await post('/services/' + activeGovServiceId + '/invoke-batch?count=' + n);
    document.getElementById('invokeBatchResult').innerHTML = `
      <div class="card card-section"><div class="card-body row text-center">
        <div class="col"><div class="text-muted small">总计</div><div class="metric-num">${r.total}</div></div>
        <div class="col"><div class="text-muted small text-success">成功</div><div class="metric-num text-success">${r.success}</div></div>
        <div class="col"><div class="text-muted small text-warning">被限流/熔断</div><div class="metric-num text-warning">${r.rejected}</div></div>
        <div class="col"><div class="text-muted small text-danger">失败</div><div class="metric-num text-danger">${r.fail}</div></div>
        <div class="col"><div class="text-muted small">平均耗时</div><div class="metric-num">${r.avgMs.toFixed(1)}ms</div></div>
      </div></div>`;
    govRefresh();
}

// ============================================================
//  Tab 4: 监控
// ============================================================
function ensureChart(id, label, color) {
    if (charts[id]) return charts[id];
    const ctx = document.getElementById(id).getContext('2d');
    charts[id] = new Chart(ctx, {
        type: 'line',
        data: { labels: [], datasets: [{ label, data: [], borderColor: color, tension: .3, fill: false }] },
        options: { animation: false, scales: { y: { beginAtZero: true } }, plugins: { legend: { display:false } } }
    });
    return charts[id];
}
function pushChart(chart, ts, value) {
    chart.data.labels.push(ts);
    chart.data.datasets[0].data.push(value);
    if (chart.data.labels.length > 60) {
        chart.data.labels.shift();
        chart.data.datasets[0].data.shift();
    }
    chart.update('none');
}

function monPickService() {
    activeMonServiceId = Number(document.getElementById('monServiceSel').value);
    Object.values(charts).forEach(c => { c.data.labels = []; c.data.datasets[0].data = []; c.update('none'); });
    monRefresh();
}

async function monRefresh() {
    if (!activeMonServiceId) return;
    const metrics = await get('/monitor/' + activeMonServiceId + '/metrics?limit=30');
    const cpu = ensureChart('chartCpu', 'CPU', '#3b82f6');
    const mem = ensureChart('chartMem', 'Mem', '#10b981');
    const qps = ensureChart('chartQps', 'QPS', '#f59e0b');
    const rt  = ensureChart('chartRt',  'RT',  '#ef4444');
    [cpu, mem, qps, rt].forEach(c => { c.data.labels = []; c.data.datasets[0].data = []; });
    metrics.slice().reverse().forEach(m => {
        const t = new Date(m.timestamp).toLocaleTimeString().slice(3);
        pushChart(cpu, t, +(m.cpuUsage*100).toFixed(1));
        pushChart(mem, t, +(m.memoryUsage*100).toFixed(1));
        pushChart(qps, t, +m.requestsPerSecond.toFixed(0));
        pushChart(rt,  t, +m.avgResponseTime.toFixed(0));
    });
    const logs = await get('/monitor/' + activeMonServiceId + '/logs?limit=40');
    document.getElementById('logBox').textContent = logs.map(l =>
        `[${new Date(l.timestamp).toLocaleTimeString()}] ${l.level.padEnd(5)} ${l.message}`
    ).join('\n');
}

// ============================================================
//  启动
// ============================================================
async function bootstrap_app() {
    await loadRules();
    await loadServices();

    // 自动刷新:治理面板每 3 秒,监控每 10 秒
    govTimer = setInterval(() => {
        if (document.querySelector('a[href="#tab-governor"]').classList.contains('active'))
            govRefresh();
    }, 3000);
    monTimer = setInterval(() => {
        if (document.querySelector('a[href="#tab-monitor"]').classList.contains('active'))
            monRefresh();
    }, 10000);

    // 监听 tab 切换
    document.querySelectorAll('#mainTab a').forEach(a => a.addEventListener('shown.bs.tab', e => {
        if (e.target.hash === '#tab-rules') loadRules();
        if (e.target.hash === '#tab-services') loadServices();
        if (e.target.hash === '#tab-governor') govRefresh();
        if (e.target.hash === '#tab-monitor') monRefresh();
    }));
}
bootstrap_app();
