<script setup>
import { ref, computed, nextTick, onMounted } from "vue";
import QRCode from "qrcode";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  pages,
  forms,
  defaults,
  name,
  money,
  numeric,
  show,
  actions,
  roles,
} from "./model";
import { download, template, readSheet } from "./excel";
const me = ref(null),
  login = ref(""),
  password = ref(""),
  busy = ref(false),
  restoring = ref(true),
  error = ref(""),
  message = ref(""),
  failure = ref(""),
  menu = ref(false),
  kind = ref("items"),
  rows = ref([]),
  page = ref(1),
  total = ref(0),
  loading = ref(false),
  detail = ref(null),
  qr = ref(""),
  task = ref(0),
  draft = ref({}),
  applied = ref({}),
  editor = ref(),
  op = ref(""),
  form = ref({}),
  choices = ref({}),
  rights = ref([]),
  scan = ref("");
let epoch = 0,
  turn = 0;
const admin = computed(() => me.value?.kind === "admin");
const can = (k) => admin.value || me.value?.rights.split(",").includes(k);
const allowed = computed(() =>
  Object.keys(pages).filter(
    (k) =>
      (!pages[k][1] || can(pages[k][1])) &&
      (me.value?.kind !== "主管" ||
        ["mine", "forms", "usage", "notices"].includes(k)) &&
      k !== "tally",
  ),
);
const photo = ref(""),
  camera = "BarcodeDetector" in window;
async function readImage(event, mode) {
  const file = event.target.files[0];
  event.target.value = "";
  if (!file) return;
  const session = epoch;
  try {
    if (file.size > 8 * 1024 * 1024) throw Error("图片不能超过 8 MB");
    const bitmap = await createImageBitmap(file);
    try {
      if (mode === "photo") {
        const canvas = document.createElement("canvas"),
          factor = Math.min(1, 480 / Math.max(bitmap.width, bitmap.height));
        canvas.width = bitmap.width * factor;
        canvas.height = bitmap.height * factor;
        canvas
          .getContext("2d")
          .drawImage(bitmap, 0, 0, canvas.width, canvas.height);
        if (session === epoch && op.value === "物料")
          form.value.photo = canvas.toDataURL("image/jpeg", 0.76);
      } else {
        const results = await new window.BarcodeDetector().detect(bitmap);
        if (session !== epoch) return;
        if (!results.length) throw Error("未识别条码，请手动输入");
        if (mode === "lookup") {
          draft.value.q = results[0].rawValue;
          query();
        } else {
          scan.value = results[0].rawValue;
          match();
        }
      }
    } finally {
      bitmap.close();
    }
  } catch (e) {
    error.value = e.message;
  }
}
const pending = ref(null),
  subject = ref(null);
async function sheet(e) {
  try {
    pending.value = await readSheet(e.target.files[0]);
    await edit("导入");
  } catch (err) {
    error.value = "表格读取失败，" + err.message;
  } finally {
    e.target.value = "";
  }
}
function points(k) {
  const max = Math.max(
    1,
    ...rows.value.flatMap((r) => [r.inbound, r.outbound]),
  );
  return [...rows.value]
    .reverse()
    .map((r, i) => [
      rows.value.length === 1 ? 300 : 8 + (584 * i) / (rows.value.length - 1),
      136 - (r[k] * 128) / max,
    ]);
}
const config = computed(() => pages[kind.value]),
  cols = computed(() =>
    config.value[2]
      .split(" ")
      .filter(
        (k) =>
          !(
            kind.value === "tally" &&
            rows.value[0]?.mode === "盲盘" &&
            !admin.value &&
            ["book", "gap"].includes(k)
          ) && !(kind.value === "tasks" && !admin.value && k === "gaps"),
      ),
  ),
  title = computed(() => config.value[0]),
  fields = computed(() =>
    (forms[op.value]?.split(" ").filter(Boolean) || [])
      .filter(
        (k) =>
          !(
            form.value.id &&
            { 员工: "login", 部门: "dept", 供应商: "vendor" }[op.value] === k
          ),
      )
      .map((k) => (k === "password" && form.value.id ? "password?" : k)),
  );
const wh = computed(() =>
  "items orders suggest receipts dispatch forms mine tasks lots warnings ledger snapshots"
    .split(" ")
    .includes(kind.value),
);
const dated = computed(
  () =>
    !"items suggest vendors departments accounts tally warnings snapshots"
      .split(" ")
      .includes(kind.value),
);
const period = computed(() =>
  "usage summary flow group byvendor abc slow trend bills"
    .split(" ")
    .includes(kind.value),
);
const exportable = computed(
  () => !["mine", "accounts", "audit", "notices", "tally"].includes(kind.value),
);
const permitted = (r) => actions(kind.value, r, me.value, can);
const human = (k) => name(k, kind.value);
function clear() {
  epoch++;
  turn++;
  me.value = null;
  menu.value = false;
  detail.value = null;
  rows.value = [];
  choices.value = {};
  password.value = "";
  op.value = "";
  form.value = {};
  loading.value = false;
  failure.value = "";
  message.value = "";
  error.value = "";
  editor.value?.close();
}
async function api(path, data) {
  const session = epoch;
  let r;
  try {
    r = await fetch("/api/" + path, {
      method: data ? "POST" : "GET",
      headers: {
        "Content-Type": "application/json",
        "X-MaterialDesk": "1",
        ...(me.value ? { "X-Account": me.value.login } : {}),
      },
      body: data ? JSON.stringify(data) : null,
    });
  } catch {
    throw Error(data ? "网络中断，请先核对记录" : "网络中断");
  }
  const body = await r.json().catch(() => null);
  if (session !== epoch) throw Error("会话已切换");
  if (r.status === 401 && me.value) clear();
  if (!r.ok || !body)
    throw Error(
      body?.message ||
        (r.status === 429
          ? "请求过于频繁，请稍后重试"
          : "服务暂不可用，请核对后重试"),
    );
  return body;
}
async function enter(auto = false) {
  busy.value = true;
  error.value = "";
  try {
    if (!auto)
      await api("login", { login: login.value, password: password.value });
    const s = await api("session");
    me.value = s.user;
    password.value = "";
    await go(allowed.value[0]);
  } catch (e) {
    if (!auto || !e.message.includes("登录")) error.value = e.message;
  } finally {
    busy.value = false;
    restoring.value = false;
  }
}
onMounted(() => enter(true));
async function exit() {
  try {
    await api("logout", {});
    clear();
  } catch (e) {
    error.value = e.message;
  }
}
function go(k, id = 0) {
  menu.value = false;
  kind.value = k;
  task.value = id;
  detail.value = null;
  message.value = "";
  error.value = "";
  window.scrollTo(0, 0);
  return reset();
}
function reset() {
  draft.value =
    wh.value && ["items", "suggest"].includes(kind.value)
      ? { warehouse: "主仓" }
      : {};
  if (period.value) {
    const day = new Date(Date.now() + 28800000).toISOString().slice(0, 10);
    draft.value = { start: day.slice(0, 8) + "01", end: day };
  }
  return query();
}
function query() {
  message.value = "";
  error.value = "";
  applied.value = Object.fromEntries(
    Object.entries(draft.value).filter(([, v]) => v != null),
  );
  return load(1);
}
const url = (p, exp = false) =>
  "page?" +
  new URLSearchParams({
    ...applied.value,
    kind: kind.value,
    task: task.value,
    page: p,
    export: exp,
  });
async function load(p = page.value) {
  let seq = ++turn;
  loading.value = true;
  failure.value = "";
  rows.value = [];
  try {
    const result = await api(url(p));
    if (seq === turn) {
      rows.value = result.rows;
      total.value = result.total;
      page.value = result.page;
    }
  } catch (e) {
    if (seq === turn) failure.value = e.message;
  } finally {
    if (seq === turn) loading.value = false;
  }
}
async function saveExcel() {
  const k = kind.value;
  try {
    const data = await api(url(1, true));
    if (kind.value === k) download(k, title.value, data.rows);
  } catch (e) {
    error.value = e.message;
  }
}
async function view(r) {
  detail.value = r;
  photo.value = "";
  if (kind.value === "items")
    api("photo?item=" + r.id)
      .then((data) => {
        if (detail.value?.id === r.id) photo.value = data.photo;
      })
      .catch((e) => (error.value = e.message));
  qr.value = "";
  if (can("打印") && ["lots", "items"].includes(kind.value)) {
    const data = await QRCode.toDataURL(r.barcode);
    if (detail.value?.id === r.id) qr.value = data;
  }
}
function print() {
  window.print();
}
function options(k) {
  if (
    (op.value === "供应商" && k === "vendor") ||
    (op.value === "部门" && k === "dept")
  )
    return null;
  const c = choices.value;
  return {
    vendor: c.vendors?.map((v) => v.vendor),
    dept: c.departments?.map((v) => v.dept),
    warehouse: ["主仓", "分仓"],
    dest: ["主仓", "分仓"],
    mode: ["盲盘", "明盘"],
    kind: Object.keys(roles),
    enabled: ["1", "0"],
    levels: ["1", "2"],
  }[k];
}
function inputType(k) {
  return ["made", "expiry"].includes(k)
    ? "date"
    : ["old", "password"].includes(k)
      ? "password"
      : k === "period"
        ? "month"
        : "text";
}
function fieldKey(f) {
  return f.replace("?", "");
}
function assignRole() {
  rights.value = [...(roles[form.value.kind] || [])];
}
function match() {
  const i = choices.value.items.find((i) => i.barcode === scan.value.trim());
  if (i) {
    form.value.item = i.id;
    error.value = "";
    scan.value = "";
  } else error.value = "条码未匹配物料";
}
async function edit(action, r = {}) {
  if (action === "明细") {
    go("tally", r.id);
    return;
  }
  error.value = "";
  message.value = "";
  busy.value = true;
  try {
    const current = turn;
    const c = await api("choices");
    if (current !== turn) return;
    choices.value = c;
    subject.value = r;
    const editing = action === "编辑";
    op.value = editing ? config.value[3] : action;
    const f = { ...defaults, token: crypto.randomUUID(), levels: c.levels };
    if (r.id && action !== "采购") {
      f.id = r.id;
      f.revision = r.revision;
    }
    if (editing)
      for (const key of Object.keys(r))
        if (r[key] != null)
          f[key] = money.includes(key) ? show(r, key) : r[key];
    if (action === "采购" && r.id)
      Object.assign(f, {
        item: r.id,
        warehouse: r.warehouse,
        vendor: r.vendor,
        qty: r.suggested,
      });
    if (action === "录入") f.actual = r.actual ?? "";
    if (action === "到货") f.qty = r.qty - r.received;
    if (action === "退货") f.qty = r.qty - r.returned;
    form.value = f;
    scan.value = "";
    rights.value = f.rights_list?.split(",") || roles[f.kind]?.slice() || [];
    await nextTick();
    editor.value.showModal();
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  try {
    const data = { op: op.value, token: form.value.token };
    for (const k of ["id", "revision", ...fields.value.map(fieldKey)])
      if (form.value[k] != null && form.value[k] !== "")
        data[k] = String(form.value[k]);
    if (data.op === "物料" && form.value.photo != null)
      data.photo = form.value.photo;
    if (data.op === "导入") data.lines = JSON.stringify(pending.value);
    if (data.op === "员工") data.rights = rights.value.join(",");
    const result = await api("command", data);
    editor.value.close();
    detail.value = null;
    if (data.op === "改密") {
      clear();
      return;
    }
    message.value =
      data.op +
      "已完成 · " +
      (data.op === "导入" ? result.id + " 行" : "#" + result.id);
    await load();
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="me"
      class="menu-toggle"
      aria-label="菜单"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-menu next-medium"></i>
    </button>
    <div class="brand">知华科技<span>库存物料领用</span></div>
    <small>MaterialDesk</small>
    <div class="spacer"></div>
    <template v-if="me"
      ><button class="link" title="修改密码" @click="edit('改密')">
        {{ me.label }}</button
      ><button class="link" @click="exit">退出</button></template
    >
  </header>
  <div v-if="!me" class="login-page">
    <form v-if="!restoring" class="login-content" @submit.prevent="enter()">
      <h1>物料领用管理系统</h1>
      <label
        >账号<input
          v-model.trim="login"
          required
          autocomplete="username" /></label
      ><label
        >密码<input
          v-model="password"
          required
          type="password"
          autocomplete="current-password"
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button>
    </form>
  </div>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false"></div>
    <nav class="sidebar" :class="{ open: menu }">
      <h2>物料管理</h2>
      <template v-for="k in allowed" :key="k"
        ><h2 v-if="pages[k][5]">{{ pages[k][5] }}</h2>
        <button
          :class="{ active: kind === k || (kind === 'tally' && k === 'tasks') }"
          @click="go(k)"
        >
          {{ pages[k][0] }}
        </button></template
      >
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(allowed[0])">工作台</button> /
        <template v-if="task"
          ><button class="link" @click="go('tasks')">盘点任务</button>
          / </template
        >{{ title }}
      </div>
      <div class="heading">
        <h1>{{ title }}{{ task ? " #" + task : "" }}</h1>
        <div class="action-bar">
          <template v-if="kind === 'items'"
            ><button @click="template">下载模板</button
            ><label class="button"
              >导入 Excel<input
                type="file"
                hidden
                accept=".xlsx"
                @change="sheet" /></label
          ></template>
          <button v-if="admin && kind === 'tasks'" @click="edit('直接盘点')">
            直接盘点
          </button>
          <template v-if="kind === 'dispatch'"
            ><button @click="edit('报废')">报废</button
            ><button @click="edit('调拨')">调拨</button></template
          >
          <button v-if="admin && kind === 'forms'" @click="edit('审批设置')">
            审批设置</button
          ><button
            v-if="
              config[3] &&
              (!['tasks', 'snapshots'].includes(kind) || admin) &&
              !(kind === 'payments' && me.kind === '财务')
            "
            class="primary"
            @click="edit(config[3])"
          >
            新建{{ config[3] }}
          </button>
        </div>
      </div>
      <form class="filters" @submit.prevent="query">
        <input
          v-model="draft.q"
          aria-label="关键词"
          :placeholder="
            cols.includes('title') ? '输入关键词或扫描条码' : '输入关键词'
          "
          maxlength="80"
        /><select v-if="wh" v-model="draft.warehouse" aria-label="仓库">
          <option :value="undefined">全部仓库</option>
          <option>主仓</option>
          <option>分仓</option>
        </select>
        <select v-if="config[4]" v-model="draft.state" aria-label="状态">
          <option :value="undefined">全部状态</option>
          <option v-for="s in config[4].split(' ')" :key="s">{{ s }}</option>
        </select>
        <template v-if="dated"
          ><input
            v-model="draft.start"
            aria-label="开始日期"
            type="date" /><span>至</span
          ><input v-model="draft.end" aria-label="结束日期" type="date"
        /></template>
        <label v-if="camera && cols.includes('title')" class="button"
          >拍照识码<input
            type="file"
            accept="image/*"
            capture="environment"
            hidden
            @change="readImage($event, 'lookup')"
        /></label>
        <button class="primary">查询</button
        ><button type="button" @click="reset">重置</button>
        <div class="spacer"></div>
        <button v-if="exportable" type="button" @click="saveExcel">
          导出 Excel
        </button>
      </form>
      <p v-if="message" role="status">{{ message }}</p>
      <p v-if="error && !op" role="alert">{{ error }}</p>
      <p v-if="failure" role="alert">
        {{ failure }} <button @click="load()">重试</button>
      </p>
      <p v-else-if="loading" class="empty">正在加载…</p>
      <section v-else class="results">
        <div v-if="!rows.length" class="empty">
          暂无记录 <button class="link" @click="reset">重置条件</button>
        </div>
        <template v-else>
          <div v-if="kind === 'trend'" class="chartbox">
            <div class="bar">
              <span style="color: #0064c8">入库数量</span
              ><span style="color: #a55d00">出库数量</span
              >{{ rows.at(-1).day }} 至 {{ rows[0].day }}
            </div>
            <svg viewBox="0 0 600 144" aria-label="当前页收发数量趋势">
              <g
                v-for="key in ['inbound', 'outbound']"
                :key="key"
                :stroke="key === 'inbound' ? '#0064c8' : '#a55d00'"
                stroke-width="2"
                fill="none"
              >
                <polyline :points="points(key).join(' ')" />
                <circle
                  v-for="([x, y], i) in points(key)"
                  :key="i"
                  :cx="x"
                  :cy="y"
                  r="3"
                  fill="white"
                />
              </g>
            </svg>
          </div>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th
                    v-for="k in cols"
                    :key="k"
                    :class="{ number: numeric.includes(k) }"
                  >
                    {{ human(k) }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="r in rows"
                  :key="[r.id, r.warehouse, r.state, r.title].join('-')"
                >
                  <td
                    v-for="(k, i) in cols"
                    :key="k"
                    :class="{ number: numeric.includes(k) }"
                  >
                    <template v-if="!i"
                      ><button class="name link" @click="view(r)">
                        {{ show(r, k) }}</button
                      ><span class="code-line">{{
                        r.barcode || "#" + r.id
                      }}</span></template
                    ><StatusText
                      v-else-if="k === 'state'"
                      :text="r.state"
                    /><template v-else>{{ show(r, k) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="view(r)">详情</button
                      ><button
                        v-for="a in permitted(r).slice(0, 1)"
                        :key="a"
                        class="link"
                        @click="edit(a, r)"
                      >
                        {{ a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article
              v-for="r in rows"
              :key="[r.id, r.warehouse, r.state, r.title].join('-')"
            >
              <div class="mobile-record-heading">
                <button class="name link" @click="view(r)">
                  {{ show(r, cols[0]) }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>
                <span>{{ r.barcode || "#" + r.id }}</span
                ><span
                  v-for="k in cols.slice(1).filter((k) => k !== 'state')"
                  :key="k"
                  >{{ human(k) }} {{ show(r, k) }}</span
                >
              </p>
              <div class="row-actions">
                <button class="link" @click="view(r)">详情</button
                ><button
                  v-for="a in permitted(r)"
                  :key="a"
                  class="link"
                  @click="edit(a, r)"
                >
                  {{ a }}
                </button>
              </div>
            </article>
          </div>
        </template>
        <div class="pager">
          共 {{ total }} 条
          <button :disabled="page === 1" @click="load(page - 1)">上一页</button
          >{{ page }} / {{ Math.max(1, Math.ceil(total / 10))
          }}<button :disabled="page * 10 >= total" @click="load(page + 1)">
            下一页
          </button>
        </div>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="detail"
      :title="title + ' · ' + show(detail, cols[0])"
      @close="detail = null"
      ><div class="detail-context">
        <strong>记录 #{{ detail.id }}</strong
        ><StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div class="action-bar">
        <button
          v-for="(a, i) in permitted(detail)"
          :key="a"
          :class="{ primary: !i }"
          @click="edit(a, detail)"
        >
          {{ a }}</button
        ><button v-if="can('打印')" @click="print">打印</button>
      </div>
      <img v-if="photo" class="material-photo" :src="photo" alt="物料照片" />
      <div v-if="qr" class="tagprint">
        <img :src="qr" alt="物料二维码" />
        <div>
          <strong>{{ detail.title }}</strong>
          <p>{{ detail.barcode }}</p>
          <p>{{ detail.batch }} {{ detail.expiry }}</p>
        </div>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter(
            (k) => human(k) && detail[k] != null,
          )"
          :key="k"
          ><div>{{ human(k) }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div></RecordDrawer
    >
    <dialog
      ref="editor"
      class="editor"
      @close="
        op = '';
        error = '';
      "
    >
      <form @submit.prevent="submit">
        <h2>{{ op }} {{ form.id ? "#" + form.id : "" }}</h2>
        <div class="editor-body">
          <p v-if="subject?.id" class="muted">
            {{
              subject.title ||
              subject.vendor ||
              subject.label ||
              subject.dept ||
              subject.warehouse
            }}　{{ subject.barcode }}　{{ subject.state }}
            {{ subject.qty != null ? subject.qty + subject.unit : "" }}
          </p>
          <p v-if="op === '导入'">
            共
            {{ pending.length }}
            行。匹配条码或名称后更新档案，数量将追加到现有库存。
          </p>
          <p v-if="op === '申请'">申请人　{{ me.label }}　{{ me.dept }}</p>
          <p v-if="op === '通过'">批准后将立即扣减可用批次，生成领用出库单。</p>
          <p v-if="op === '确认差异'">
            已盘 {{ subject.counted }} / {{ subject.total }} 项，差异
            {{ subject.gaps }} 项。确认后调整已盘物料的批次数量。
          </p>
          <p v-if="op === '撤销入库'">
            撤销将扣回整批数量，并冲减对应应付金额。
          </p>
          <p v-if="op === '直接盘点'">提交后立即调整库存和批次数量。</p>
          <p v-if="op === '取消采购'">
            未到货部分将不再计入在途，已入库部分保留。
          </p>
          <label v-if="camera && fields.includes('item')" class="button"
            >拍照识码<input
              type="file"
              accept="image/*"
              capture="environment"
              hidden
              @change="readImage($event, 'scan')"
          /></label>
          <label v-if="fields.includes('item')"
            ><span>扫码选料</span
            ><input
              v-model="scan"
              placeholder="输入条码后回车"
              @keydown.enter.prevent="match"
          /></label>
          <label v-for="f in fields" :key="f"
            ><span>{{ human(fieldKey(f)) }}</span>
            <select v-if="f === 'item'" v-model="form.item" required>
              <option v-for="v in choices.items" :key="v.id" :value="v.id">
                {{ v.title }} · {{ v.barcode }} / {{ v.unit }}
              </option>
            </select>
            <select
              v-else-if="options(fieldKey(f))"
              v-model="form[fieldKey(f)]"
              :required="!f.endsWith('?')"
              @change="f === 'kind' && assignRole()"
            >
              <option v-if="f.endsWith('?')" value="">无</option>
              <option v-for="v in options(fieldKey(f))" :key="v" :value="v">
                {{ f === "enabled" ? (v === "1" ? "启用" : "停用") : v }}
              </option>
            </select>
            <input
              v-else
              v-model="form[fieldKey(f)]"
              :type="inputType(fieldKey(f))"
              :required="!f.endsWith('?')"
              autocomplete="off"
          /></label>
          <label v-if="op === '物料'"
            ><span>物料图片</span
            ><input
              type="file"
              accept="image/png,image/jpeg,image/webp"
              @change="readImage($event, 'photo')"
          /></label>
          <div v-if="op === '物料'" class="bar">
            <img
              v-if="form.photo"
              class="material-photo"
              :src="form.photo"
              alt="待保存照片"
            /><button
              v-if="form.id || form.photo"
              type="button"
              @click="form.photo = ''"
            >
              移除图片
            </button>
          </div>
          <fieldset v-if="op === '员工'">
            <legend>权限</legend>
            <label v-for="k in roles['自定义']" :key="k"
              ><input
                :disabled="
                  ['财务', '主管'].includes(form.kind) &&
                  ![
                    ...roles[form.kind],
                    '打印',
                    ...(form.kind === '主管' ? ['申请'] : []),
                  ].includes(k)
                "
                v-model="rights"
                type="checkbox"
                :value="k"
              />{{ k }}</label
            >
          </fieldset>
          <p
            v-if="
              !fields.length &&
              !['导入', '通过', '确认差异', '撤销入库', '取消采购'].includes(op)
            "
          >
            确认执行{{ op }}？操作将记入审计记录。
          </p>
        </div>
        <div class="bar">
          <p v-if="error" role="alert">{{ error }}</p>
          <button type="button" :disabled="busy" @click="editor.close()">
            取消</button
          ><button class="primary" :disabled="busy">确认</button>
        </div>
      </form>
    </dialog>
  </template>
</template>
