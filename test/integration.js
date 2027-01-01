import { client, empPass, checks, secret } from "./client.js";
import assert from "node:assert/strict";
const a = client(),
  e = client(),
  lead = client(),
  other = client(),
  store = client(),
  finance = client(),
  counter = client();
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const today = (days) =>
  new Date(Date.now() + 28800000 + days * 86400000).toISOString().slice(0, 10);
const vendor = "青浦办公用品厂",
  warehouse = "主仓",
  dept = "行政部";
const record = (r) => ({ id: r.id, revision: r.revision });
const one = async (c, k, q = {}) => (await c.list(k, q)).rows[0];
await a.list("items", {}, 401);
await a.login();
await a.call("command", { op: "部门" }, 403, false);
assert.equal((await a.list("items")).total, 0, "Use a fresh test database");
await a.cmd("供应商", { vendor, contact: "仓配组" });
const lines = [
  "复印纸 A4",
  "记号笔",
  "绝缘胶带",
  "棉纱手套",
  "防尘口罩",
  "透明文件袋",
  "标签纸",
  "档案盒",
  "打印机硒鼓",
  "封箱胶带",
  "护目镜",
  "工具箱",
  "无尘擦拭布",
  "中性笔",
  "润滑油",
  "消毒湿巾",
].map((title, i) => ({
  title,
  barcode: "ZH" + (6001 + i),
  category: [2, 3, 4, 10, 11, 12, 14, 15].includes(i)
    ? "车间/劳保"
    : "行政/办公",
  unit: [
    "包",
    "支",
    "卷",
    "双",
    "只",
    "个",
    "卷",
    "个",
    "盒",
    "卷",
    "副",
    "套",
    "包",
    "支",
    "瓶",
    "包",
  ][i],
  safety: "10",
  ceiling: "65",
  price: "18.50",
  cost: "12.50",
  warehouse,
  qty: i < 2 ? "0" : String(i * 5),
  vendor,
  expiry: i === 4 ? today(-2) : i === 15 ? today(10) : "",
  batch: "QC-" + (101 + i),
}));
await a.cmd("导入", { lines: JSON.stringify(lines) });
assert.equal((await a.list("items", { warehouse })).total, 16);
console.log("16 items seeded");
const newUser = async (c, login, kind, rights, department = dept) => {
  const { id } = await a.cmd("员工", {
    login,
    kind,
    rights,
    dept: department,
    label: login,
    enabled: 1,
    password: empPass,
  });
  await c.login(login, empPass);
  return id;
};
await a.cmd("部门", { dept: "工程部", quota: 1000 });
await newUser(e, "E101", "员工", "申请");
await newUser(lead, "D201", "主管", "审批,报表");
await newUser(other, "D202", "主管", "审批,报表", "工程部");
await newUser(store, "K301", "仓管", "进货,审批,出库,盘点,批次,预警,打印");
await newUser(finance, "F401", "财务", "对账,报表");
const worker = await newUser(counter, "P501", "自定义", "盘点");
await e.call("photo?item=1", null, 403);
await a.cmd("导入", { lines: JSON.stringify([lines[0], lines[0]]) }, 409);
await a.cmd(
  "导入",
  { lines: JSON.stringify([{ ...lines[0], barcode: "ZH6002" }]) },
  409,
);
await a.cmd(
  "物料",
  { ...lines[0], id: 1, revision: 1, photo: "not-an-image" },
  400,
);
await a.cmd("改密", { old: "invalid-password", password: secret() }, 400);
await a.cmd("月结", { period: today(0).slice(0, 7) }, 409);
await e.list("items", {}, 403);
await e.list("forms", {}, 403);
await e.list("mine", { export: true }, 403);
await lead.list("ledger", {}, 403);
await finance.cmd("付款", { vendor, amount: 2, ref: "T000" }, 403);
await counter.list("lots", {}, 403);
await store.cmd("审批设置", { levels: 1 }, 403);
await wait(1000);
const order = { warehouse, vendor, item: 1, qty: 30 };
const po = (await store.cmd("采购", order)).id;
const arrival = {
  id: po,
  revision: 1,
  qty: 12,
  batch: "A-02",
  cost: "2.50",
  expiry: today(90),
};
await store.cmd("到货", arrival, 409);
await store.cmd("审核", { id: po, revision: 1 });
await store.cmd("到货", { ...arrival, revision: 2 });
const stock = async (item = 1, w = warehouse) =>
  one(a, "items", { q: "ZH" + (6000 + item), warehouse: w });
assert.equal((await stock()).transit, 18);
await store.cmd("到货", { ...arrival, revision: 3, qty: 19 }, 409);
await store.cmd("到货", {
  ...arrival,
  revision: 3,
  qty: 8,
  cost: "1.25",
  batch: "A-01",
  expiry: today(5),
});
assert.equal((await stock()).transit, 10);
const req = { item: 1, warehouse, qty: 10, memo: "季度资料装订" };
const key = (await e.cmd("申请", req)).id;
assert.equal((await other.list("forms")).total, 0);
await other.cmd("初审", { id: key, revision: 1 }, 403);
await store.cmd("通过", { id: key, revision: 1 }, 403);
await lead.cmd("初审", { id: key, revision: 1 });
assert.equal((await stock()).qty, 20);
await lead.cmd("通过", { id: key, revision: 2 }, 403);
const race = async (c, op, requests) => {
  const values = (
    await Promise.all(requests.map((r) => c.cmd(op, r, [200, 409])))
  ).map((x) => x.http);
  assert.equal(values.filter((x) => x === 200).length, 1);
  console.log(op, values);
};
await race(store, "通过", Array(4).fill({ id: key, revision: 2 }));
assert.equal((await stock()).qty, 10);
assert.equal((await one(e, "mine")).amount, 1500);
assert.equal((await one(store, "lots", { q: "A-01" })).qty, 0);
assert.equal((await one(store, "lots", { q: "A-02" })).qty, 10);
assert.equal((await one(a, "usage")).amount, 1500);
assert.equal((await other.list("usage")).total, 0);
assert.equal((await one(lead, "usage")).amount, 1500);
assert((await store.list("notices")).total >= 2);
console.log("FEFO 8 × 1.25 + 2 × 2.50 = 15.00 / dept isolated");
await wait(1100);
await a.cmd("部门", { id: 1, revision: 1, quota: 16 });
await e.cmd("申请", { ...req, qty: 1 }, 409);
await a.cmd("部门", { id: 1, revision: 2, quota: 0 });
await a.cmd("审批设置", { levels: 1 });
const ids = [];
for (let i = 0; i < 4; i++) ids.push(await e.cmd("申请", req));
await race(
  store,
  "通过",
  ids.map(({ id }) => ({ id, revision: 1 })),
);
assert.equal((await stock()).qty, 0);
const waiting = (await e.list("mine", { state: "待复审" })).rows;
assert.equal(waiting.length, 3);
await e.cmd("撤回", record(waiting[0]));
await store.cmd("驳回", {
  ...record(waiting[1]),
  reason: "按实际用量重新提交",
});
await a.cmd("审批设置", { levels: 2 });
await store.cmd("取消采购", { id: po, revision: 4 });
assert.equal((await stock()).transit, 0);
const arrival2 = {
  ...order,
  item: 2,
  qty: 20,
  batch: "B-01",
  expiry: today(20),
  cost: 3,
};
await race(store, "入库", Array(3).fill({ ...arrival2, token: secret() }));
const r = await one(store, "receipts", { q: "B-01" });
await store.cmd("退货", { ...record(r), qty: 5 });
assert.equal((await stock(2)).qty, 15);
const receipt = await store.cmd("入库", { ...arrival2, qty: 5, batch: "B-02" });
await store.cmd("撤销入库", { id: receipt.id, revision: 1 });
assert.equal((await one(finance, "bills")).outstanding, 8500);
await a.cmd("付款", { vendor, amount: 85.01, ref: "HZ-1" }, 409);
await a.cmd("付款", { vendor, amount: 35, ref: "HZ-1" });
assert.equal((await one(finance, "bills")).outstanding, 5000);
console.log(
  "partial receipt / returns / cancellation / supplier outstanding 50.00",
);
await wait(1200);
await store.cmd("入库", {
  ...arrival2,
  qty: 5,
  batch: "B-03",
  expiry: today(80),
});
const blind = await a.cmd("盘点任务", {
  warehouse,
  scope: "行政",
  mode: "盲盘",
});
const line = await one(counter, "tally", { task: blind.id, q: "ZH6002" });
assert.equal(line.book, null);
assert.equal(line.gap, null);
await counter.cmd("录入", { ...record(line), actual: 12 });
await a.cmd("确认差异", { id: blind.id, revision: 1 }, 409);
await counter.cmd("确认差异", { id: blind.id, revision: 2 }, 403);
await race(a, "确认差异", Array(3).fill({ id: blind.id, revision: 2 }));
assert.equal((await stock(2)).qty, 12);
assert.equal((await one(store, "lots", { q: "B-01" })).qty, 9);
assert.equal((await one(store, "lots", { q: "B-03" })).qty, 3);
assert.equal((await stock(6)).qty, 25);
const blind2 = await a.cmd("盘点任务", { warehouse, mode: "盲盘" });
const second = await one(counter, "tally", { task: blind2.id, q: "ZH6002" });
await counter.cmd("录入", { ...record(second), actual: 8 });
const direct = {
  dept,
  person: "李工",
  item: 2,
  warehouse,
  memo: "维护",
  qty: 2,
};
const move = await store.cmd("调拨", { ...direct, dest: "分仓" });
await a.cmd("确认差异", { id: blind2.id, revision: 2 }, 409);
await a.cmd("终止", { id: blind2.id, revision: 2 });
await store.cmd("签收", { id: move.id, revision: 1 });
assert.equal((await stock(2, "分仓")).qty, 2);
await store.cmd("签收", { id: move.id, revision: 1 }, 409);
await e.cmd("申请", { ...req, item: 5, qty: 1 }, 409);
await store.cmd("报废", { ...direct, item: 5, memo: "过期销毁" });
await a.cmd("直接盘点", { warehouse, item: 3, actual: 8 });
await a.cmd("盘点任务", { warehouse, mode: "盲盘" });
console.log(
  "blind count 15:5 -> 9:3, stale count denied, transfer + expiry OK",
);
await wait(1300);
await e.cmd("申请", { ...req, item: 3, qty: 2 });
await e.cmd("申请", { ...req, item: 3, qty: 0 }, 400);
await e.cmd("申请", { ...req, item: 3, qty: -1 }, 400);
await a.cmd("员工", {
  id: worker,
  revision: 1,
  kind: "自定义",
  label: "盘点员",
  dept,
  rights: "盘点",
  enabled: 0,
});
await counter.list("tasks", {}, 401);
await store.cmd("采购", { ...order, qty: 50 });
await store.cmd("采购", { ...order, item: 2 });
await store.cmd("采购", { ...order, item: 3, qty: 60 });
await store.cmd("审核", record(await one(store, "orders")));
for (const kind of "items vendors orders receipts suggest dispatch forms mine tasks tally lots warnings ledger usage summary flow group byvendor abc slow trend snapshots bills payments accounts departments notices audit".split(
  " ",
)) {
  const res = await a.list(kind, kind === "tally" ? { task: blind.id } : {});
  console.log(kind, res.total);
  if (!["accounts", "notices", "audit", "tally", "mine"].includes(kind))
    assert.equal((await a.list(kind, { export: true })).rows.length, res.total);
}
console.log("PASS HTTP", checks);
