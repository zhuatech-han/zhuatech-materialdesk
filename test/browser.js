import { chromium } from "playwright";
import assert from "node:assert/strict";
import { base, env, empPass } from "./client.js";
import { mkdirSync } from "node:fs";
import { unzipSync, strFromU8 } from "fflate";
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" });
const p = await b.newPage({
  locale: "zh-CN",
  timezoneId: "Asia/Shanghai",
  reducedMotion: "reduce",
});
try {
  const flags = [];
  p.on("pageerror", (e) => flags.push(e.message));
  p.on("request", (r) => {
    if (r.resourceType() === "font" && new URL(r.url()).origin !== base)
      flags.push(r.url());
  });
  p.setDefaultTimeout(12000);
  const el = (x) => p.locator(x),
    click = (name, root = p) =>
      root.getByRole("button", { name, exact: true }).first().click();
  const nav = async (title) => {
    if (p.viewportSize().width <= 720) await click("菜单");
    await click(title, el("nav"));
    await el("main h1")
      .getByText(title, { exact: true })
      .or(p.getByRole("heading", { name: title, exact: true }))
      .first()
      .waitFor();
    await el(".results").waitFor();
  };
  const sizes = [
    [1440, 900],
    [1366, 768],
    [768, 900],
    [721, 900],
    [720, 900],
    [421, 850],
    [420, 850],
    [390, 844],
    [360, 800],
    [320, 740],
  ];
  const resize = (width, height) => p.setViewportSize({ width, height });
  let shots = 0;
  const shot = async (name) => {
    await p.evaluate(() => document.fonts.ready);
    const w = await p.evaluate(() => [
      document.documentElement.scrollWidth,
      innerWidth,
      ...Array.from(
        document.querySelectorAll("dialog[open],.workspace,.editor-body"),
      ).flatMap((e) => [e.scrollWidth, e.clientWidth]),
    ]);
    for (let i = 0; i < w.length; i += 2)
      assert(w[i] <= w[i + 1] + 1, name + " overflow " + w);
    await p.screenshot({ path: "review/screens/" + name + ".png" });
    shots++;
  };
  const log = async (admin) => {
    await p.goto(base + "/");
    await el("[autocomplete=username]").waitFor();
    await shot(admin ? "login" : "employee-login");
    await el("[autocomplete=username]").fill(admin ? "admin" : "E101");
    await el("[autocomplete=current-password]").fill(
      admin ? env.ADMIN_PASSWORD : empPass,
    );
    await click("登录");
    await el(".results").waitFor();
  };
  const close = () => click("关闭详情");
  const edit = el("dialog.editor[open]");
  mkdirSync("review/screens", { recursive: true });
  await resize(1440, 900);
  await log(true);
  await click("下一页");
  await el(".pager").filter({ hasText: "2 /" }).waitFor();
  await click("上一页");
  await el(".pager").filter({ hasText: "1 /" }).waitFor();
  for (const [w, h] of sizes) {
    await resize(w, h);
    await shot("items-" + w);
    assert.equal(await el(".mobile-record-list").isVisible(), w <= 720);
    if ([1440, 390].includes(w)) {
      const kw = el("[aria-label=关键词]");
      await kw.fill("ZH6016");
      await kw.press("Enter");
      await el(".pager").filter({ hasText: "共 1 条" }).waitFor();
      await click(
        "详情",
        el(w <= 720 ? ".mobile-record-list" : ".desktop-record-table"),
      );
      await el(".details-grid").getByText("ZH6016").waitFor();
      await shot("detail-" + w);
      await click("编辑", el(".record-drawer"));
      await edit.getByLabel("规格").fill("80 片装");
      await shot("edit-" + w);
      await click("确认", edit);
      await el("[role=status]").waitFor();
      await click("重置");
      await el(".pager").filter({ hasText: "1 / 2" }).waitFor();
    }
  }
  console.log("pilot passed", shots, b.version());
  await resize(1440, 900);
  const download = async (button) => {
    const promise = p.waitForEvent("download");
    await click(button);
    const d = await promise;
    const fs = await import("node:fs");
    const bytes = fs.readFileSync(await d.path());
    const xml = strFromU8(unzipSync(bytes)["xl/worksheets/sheet1.xml"]);
    assert(xml.includes("sheetData"));
    console.log(d.suggestedFilename(), xml.split("<row>").length - 2);
    return { xml, bytes };
  };
  await click("新建物料");
  await edit.waitFor();
  await shot("new-item");
  await edit.getByLabel("物料名称").fill("消毒湿巾");
  await edit.getByLabel("条码", { exact: true }).fill("ZH6016");
  await edit.getByLabel("单位", { exact: true }).fill("箱");
  await edit.getByLabel("分类").fill("办公");
  await click("确认", edit);
  await edit.locator("[role=alert]").waitFor();
  assert.equal(await edit.getByLabel("分类").inputValue(), "办公");
  await shot("conflict");
  await click("取消", edit);
  await p.route(
    "**/api/page?**",
    (route) =>
      route.fulfill({ status: 503, json: { message: "暂时无法读取库存" } }),
    { times: 1 },
  );
  await click("查询");
  await el("[role=alert]").waitFor();
  await shot("retry");
  await click("重试");
  await el(".results").waitFor();
  const file = await download("下载模板");
  await el("input[accept='.xlsx']").setInputFiles({
    name: "import.xlsx",
    mimeType:
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    buffer: file.bytes,
  });
  await edit.waitFor();
  await shot("import");
  await click("确认", edit);
  await el("[role=status]").filter({ hasText: "导入已完成" }).waitFor();
  const list = {
    vendors: "供应商",
    orders: "采购订单",
    suggest: "补货建议",
    receipts: "进货记录",
    dispatch: "出库与调拨",
    forms: "申请审批",
    tasks: "盘点任务",
    lots: "批次效期",
    warnings: "库存预警",
    usage: "部门对账",
    summary: "出库汇总",
    ledger: "库存流水",
    flow: "物料台账",
    group: "分类收发存",
    byvendor: "供应商收发存",
    trend: "库存趋势",
    abc: "ABC 分类",
    slow: "呆滞周转",
    snapshots: "月结快照",
    bills: "供应商对账",
    payments: "付款核销",
    notices: "站内提醒",
    departments: "部门限额",
    accounts: "员工权限",
    audit: "操作日志",
  };
  const desk = el(".desktop-record-table");
  const cancel = () => click("取消", edit);
  for (const [id, title] of Object.entries(list)) {
    await nav(title);
    await shot(id);
    if (["usage", "flow", "bills", "warnings"].includes(id)) {
      const { xml } = await download("导出 Excel");
      if (id === "usage")
        assert(xml.includes("行政部") && xml.includes("<v>40</v>"));
    }
    if (id === "orders") {
      await click("到货", desk);
      await edit.waitFor();
      await shot("receive");
      await cancel();
    }
    if (id === "lots") {
      await click("详情", desk);
      await el(".tagprint img").waitFor();
      await shot("label");
      await close();
    }
    if (id === "forms") {
      await click("详情", desk);
      await shot("approval");
      await close();
    }
    if (id === "tasks") {
      await click("明细", desk);
      await el(".results").waitFor();
      await shot("count");
      await nav(title);
    }
    if (id === "accounts") {
      await click("新建员工");
      await edit.waitFor();
      await shot("rights");
      await cancel();
    }
    if (id === "receipts") {
      await click("新建入库");
      await edit.waitFor();
      await edit.getByLabel("扫码选料").fill("ZH6002");
      await edit.getByLabel("扫码选料").press("Enter");
      assert.equal(await edit.locator("select").first().inputValue(), "2");
      await shot("receipt-edit");
      await cancel();
    }
    await resize(360, 800);
    await shot(id + "-360");
    await resize(1440, 900);
  }
  await nav("物料档案");
  await click("编辑", desk);
  await edit
    .locator('input[accept="image/png,image/jpeg,image/webp"]')
    .setInputFiles("public/brand/logo.jpg");
  await edit.locator(".material-photo").waitFor();
  await click("确认", edit);
  await el("[role=status]").waitFor();
  await click("详情", desk);
  await el(".record-drawer .material-photo").waitFor();
  await close();
  await click("退出");
  await el("[autocomplete=username]").waitFor();
  await resize(390, 844);
  await log(false);
  for (const [w, h] of sizes) {
    await resize(w, h);
    await shot("mine-" + w);
  }
  await resize(390, 844);
  await click("菜单");
  await shot("menu");
  await click("菜单");
  await click("新建申请");
  await edit.waitFor();
  const scan = edit.getByLabel("扫码选料");
  await scan.fill("ZH6002");
  await scan.press("Enter");
  await edit.getByLabel("用途或原因").fill("领用登记");
  await shot("apply");
  await click("确认", edit);
  await el("[role=status]").waitFor();
  await shot("submitted");
  await click("详情", el(".mobile-record-list"));
  await shot("mine-detail");
  await close();
  await click("退出");
  await el("[autocomplete=username]").waitFor();
  await el("[autocomplete=username]").fill("K301");
  await el("[autocomplete=current-password]").fill(empPass);
  await click("登录");
  await el(".results").waitFor();
  await nav("盘点任务");
  await click("明细", el(".mobile-record-list"));
  await el("main h1").filter({ hasText: "盘点明细" }).waitFor();
  await el("[aria-label=关键词]").fill("ZH6003");
  await click("查询");
  await el(".pager").filter({ hasText: "共 1 条" }).waitFor();
  assert(!(await el(".mobile-record-list").innerText()).includes("账面数"));
  await click("录入", el(".mobile-record-list"));
  await edit.getByLabel("实盘数").fill("7");
  await shot("blind");
  await click("确认", edit);
  await el("[role=status]").waitFor();
  await shot("tally-saved");
  await click("退出");
  await el("[autocomplete=username]").waitFor();
  console.log("PASS browser", b.version(), shots, "screens", flags);
  assert.deepEqual(flags, []);
} catch (e) {
  console.error((await p.locator("body").innerText()).slice(-450));
  throw e;
} finally {
  await b.close();
}
