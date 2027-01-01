export const pages = {
  items: [
    "物料档案",
    "档案",
    "title state category warehouse qty usable transit safety unit",
    "物料",
    "正常 低库存 超库存",
  ],
};
export const labels = {
  id: "编号",
  title: "物料名称",
  barcode: "条码",
  category: "分类",
  spec: "规格",
  shade: "色号",
  vendor: "供应商",
  cost: "单位成本",
  price: "参考价",
  unit: "单位",
  qty: "数量",
  usable: "可用",
  warehouse: "仓库",
  safety: "安全库存",
  ceiling: "最高库存",
  transit: "在途",
  state: "状态",
  created: "创建时间",
  updated: "更新时间",
  password: "密码",
  old: "原密码",
};
export const money =
  "cost price quota amount spent purchases returns_sum due gross paid outstanding opening_value in_value out_value closing_value".split(
    " ",
  );
export const numeric =
  "qty usable safety ceiling transit received actual book gap delta balance returned opening closing inbound outbound counted gaps total kinds suggested idle cycle_days turnover"
    .split(" ")
    .concat(money);
export const name = (k, kind) =>
  kind === "items" && k === "qty" ? "库存" : labels[k];
export function show(r, k) {
  const v = r[k];
  if (v == null || v === "") return "—";
  if (money.includes(k)) return (v / 100).toFixed(2);
  return String(v).replace(/^(\d{4}-\d\d-\d\d)T(\d\d:\d\d:\d\d).*$/, "$1 $2");
}
export const forms = {
  物料: "title barcode unit category spec? shade? vendor? cost price safety ceiling",
  改密: "old password",
};
export const defaults = {
  cost: "0",
  price: "0",
  safety: "0",
  ceiling: "0",
  warehouse: "主仓",
  mode: "盲盘",
  kind: "员工",
  enabled: "1",
  quota: "0",
  qty: 1,
};
const formStates = "待初审 待复审 已出库 已驳回 已撤回";
const flow =
  " opening opening_value inbound in_value outbound out_value closing closing_value";
Object.assign(pages, {
  vendors: ["供应商", "档案", "vendor contact", "供应商"],
  orders: [
    "采购订单",
    "进货",
    "title state vendor warehouse qty received created",
    "采购",
    "待审核 在途 部分到货 已到齐 已取消",
    "采购与出库",
  ],
  suggest: [
    "补货建议",
    "进货",
    "title warehouse vendor qty safety transit suggested",
  ],
  receipts: [
    "进货记录",
    "进货",
    "title state batch warehouse qty returned amount created",
    "入库",
    "已入库 已撤销 部分退货 已退清",
  ],
  dispatch: [
    "出库与调拨",
    "出库",
    "title state category_type dept person warehouse qty amount",
    "领用",
    "已出库 待签收 已签收",
  ],
  mine: [
    "我的申请",
    "申请",
    "title state dept warehouse qty memo created",
    "申请",
    formStates,
    "领用审批",
  ],
  forms: [
    "申请审批",
    "审批",
    "title state dept person warehouse qty amount created",
    "",
    formStates,
  ],
  tasks: [
    "盘点任务",
    "盘点",
    "warehouse state mode scope_name total counted gaps created",
    "盘点任务",
    "盘点中 已确认 已终止",
    "库存核查",
  ],
  tally: ["盘点明细", "盘点", "title unit book actual gap actor"],
  lots: [
    "批次效期",
    "批次",
    "title state warehouse batch expiry qty unit vendor",
    "",
    "正常 临期 已过期",
  ],
  warnings: [
    "库存预警",
    "预警",
    "title state warehouse batch expiry qty",
    "",
    "低库存 超库存 临期 已过期",
  ],
  usage: ["部门对账", "报表", "dept kinds qty amount", "", "", "统计与对账"],
  summary: ["出库汇总", "报表", "title state qty amount", "", "领用 调拨 报废"],
  ledger: [
    "库存流水",
    "报表",
    "title state warehouse batch delta balance amount created",
    "",
    "进货 退货 撤销入库 导入 领用 报废 调拨 调入 盘点",
  ],
  flow: ["物料台账", "报表", "title" + flow],
  group: ["分类收发存", "报表", "dimension" + flow],
  byvendor: ["供应商收发存", "报表", "dimension" + flow],
  trend: ["库存趋势", "报表", "day inbound outbound"],
  abc: ["ABC 分类", "报表", "title state qty amount", "", "A B C"],
  slow: [
    "呆滞周转",
    "报表",
    "title opening closing outbound idle turnover cycle_days",
  ],
  snapshots: [
    "月结快照",
    "报表",
    "title period warehouse qty amount actor",
    "月结",
  ],
  bills: [
    "供应商对账",
    "对账",
    "vendor purchases returns_sum due gross paid outstanding",
  ],
  payments: ["付款核销", "对账", "vendor ref amount actor created", "付款"],
  notices: ["站内提醒", "", "content created", "", "", "协作"],
  departments: ["部门限额", "限额", "dept quota spent", "部门"],
  accounts: [
    "员工权限",
    "管理",
    "label state login kind dept rights_list",
    "员工",
    "启用 停用",
  ],
  audit: [
    "操作日志",
    "管理",
    "event state actor target created",
    "",
    "成功 失败 拒绝",
  ],
});
Object.assign(labels, {
  login: "账号",
  label: "姓名",
  dept: "部门",
  kind: "角色",
  enabled: "账号状态",
  rights_list: "权限",
  quota: "月限额（0 不限）",
  spent: "本月已领",
  contact: "联系人",
  item: "物料",
  received: "已到货",
  suggested: "建议采购",
  batch: "批次号",
  made: "生产日期",
  expiry: "有效期至",
  returned: "退货数",
  amount: "金额（元）",
  category_type: "出库类型",
  person: "领用人 / 经办人",
  memo: "用途或原因",
  reason: "驳回原因",
  actor: "经办账号",
  first_by: "初审账号",
  final_by: "办结账号",
  levels: "审批级数",
  scope: "分类（空为全部）",
  scope_name: "盘点范围",
  mode: "盘点方式",
  total: "总项数",
  counted: "已盘",
  gaps: "差异项",
  book: "账面数",
  actual: "实盘数",
  gap: "差异",
  kinds: "物料种数",
  delta: "变动量",
  balance: "批次结余",
  dimension: "汇总对象",
  opening: "期初数量",
  opening_value: "期初金额",
  inbound: "入库数量",
  in_value: "入库金额",
  outbound: "出库数量",
  out_value: "出库金额",
  closing: "期末数量",
  closing_value: "期末金额",
  day: "日期",
  idle: "未动天数",
  turnover: "周转率",
  cycle_days: "周转天数",
  period: "结算月份",
  purchases: "期内进货",
  returns_sum: "期内冲减",
  due: "期内应付",
  gross: "累计应付",
  paid: "累计已付",
  outstanding: "应付余额",
  ref: "付款凭证号",
  event: "操作",
  target: "对象",
  content: "提醒内容",
  dest: "调入仓",
  checked_by: "确认人",
  link_id: "关联单号",
  form_id: "申请号",
  purchase: "采购单号",
  lot: "批次记录号",
});
const out = "item warehouse qty dept person memo";
Object.assign(forms, {
  员工: "login label kind dept enabled password",
  部门: "dept quota",
  供应商: "vendor contact?",
  采购: "item warehouse vendor qty",
  到货: "qty cost batch? made? expiry?",
  入库: "item warehouse vendor qty cost batch? made? expiry?",
  退货: "qty",
  申请: "item warehouse qty memo",
  驳回: "reason",
  审批设置: "levels",
  领用: out,
  报废: out,
  调拨: out + " dest",
  盘点任务: "warehouse scope? mode",
  录入: "actual",
  直接盘点: "item warehouse actual",
  付款: "vendor amount ref",
  月结: "period",
});
export const roles = {
  员工: ["申请"],
  主管: ["审批", "报表"],
  仓管: "档案 进货 出库 盘点 审批 批次 预警 打印".split(" "),
  财务: ["对账", "报表"],
  自定义: "档案 进货 出库 盘点 申请 审批 限额 报表 对账 批次 预警 打印".split(
    " ",
  ),
};
export function actions(k, r, u) {
  const admin = u.kind === "admin";
  switch (k) {
    case "items":
    case "vendors":
    case "accounts":
    case "departments":
      return ["编辑"];
    case "orders":
      return r.state === "待审核"
        ? ["审核", "取消采购"]
        : ["在途", "部分到货"].includes(r.state)
          ? ["到货", "取消采购"]
          : [];
    case "receipts":
      return r.state === "已入库"
        ? ["退货", "撤销入库"]
        : r.state === "部分退货"
          ? ["退货"]
          : [];
    case "dispatch":
      return r.state === "待签收" ? ["签收"] : [];
    case "suggest":
      return ["采购"];
    case "mine":
      return r.state.startsWith("待") ? ["撤回"] : [];
    case "forms":
      if (u.id !== r.applicant) {
        if (r.state === "待初审" && (admin || u.kind === "主管"))
          return ["初审", "驳回"];
        if (r.state === "待复审" && u.kind !== "主管" && u.login !== r.first_by)
          return ["通过", "驳回"];
      }
      return [];
    case "tasks":
      return admin && r.state === "盘点中"
        ? ["明细", "确认差异", "终止"]
        : ["明细"];
    case "tally":
      return r.state === "盘点中" ? ["录入"] : [];
    default:
      return [];
  }
}
