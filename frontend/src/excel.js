import { zipSync, strToU8 } from "fflate";
import { name, show, money, numeric } from "./model";
export function download(kind, title, rows) {
  if (!rows.length) throw Error("当前无可导出记录");
  const ns = "http://schemas.openxmlformats.org/",
    main = ns + "spreadsheetml/2006/main",
    rel = ns + "officeDocument/2006/relationships";
  const links = (target, type) =>
    strToU8(
      '<Relationships xmlns="' +
        ns +
        'package/2006/relationships"><Relationship Id="rId1" Type="' +
        rel +
        "/" +
        type +
        '" Target="' +
        target +
        '"/></Relationships>',
    );
  const keys = Object.keys(rows[0]).filter(
    (k) => !["revision", "code"].includes(k) && name(k, kind),
  );
  const cell = (v) =>
    typeof v === "number" && Number.isFinite(v)
      ? "<c><v>" + v + "</v></c>"
      : '<c t="inlineStr"><is><t>' +
        String(v)
          .replaceAll("&", "&amp;")
          .replaceAll("<", "&lt;")
          .replaceAll(">", "&gt;") +
        "</t></is></c>";
  const row = (arr) => "<row>" + arr.map(cell).join("") + "</row>";
  const content =
    row(keys.map((k) => name(k, kind))) +
    rows
      .map((r) =>
        row(
          keys.map((k) =>
            money.includes(k)
              ? Number(r[k]) / 100
              : numeric.includes(k) && r[k] != null
                ? Number(r[k])
                : kind === "template"
                  ? r[k]
                  : show(r, k),
          ),
        ),
      )
      .join("");
  const bytes = zipSync({
    "[Content_Types].xml": strToU8(
      '<Types xmlns="' +
        ns +
        'package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>',
    ),
    "_rels/.rels": links("xl/workbook.xml", "officeDocument"),
    "xl/workbook.xml": strToU8(
      '<workbook xmlns="' +
        main +
        '" xmlns:r="' +
        rel +
        '"><sheets><sheet name="' +
        title +
        '" sheetId="1" r:id="rId1"/></sheets></workbook>',
    ),
    "xl/_rels/workbook.xml.rels": links("worksheets/sheet1.xml", "worksheet"),
    "xl/worksheets/sheet1.xml": strToU8(
      '<worksheet xmlns="' +
        main +
        '"><cols><col min="1" max="32" width="22" customWidth="1"/></cols><sheetData>' +
        content +
        "</sheetData></worksheet>",
    ),
  });
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([bytes]));
  a.download = title + ".xlsx";
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 3000);
}
import { unzipSync, strFromU8 } from "fflate";
const schema = [
  "title",
  "barcode",
  "unit",
  "category",
  "spec",
  "shade",
  "vendor",
  "cost",
  "price",
  "safety",
  "ceiling",
  "warehouse",
  "qty",
  "batch",
  "made",
  "expiry",
];
export function template() {
  download("template", "物料导入模板", [
    Object.fromEntries(
      schema.map((k, i) => [
        k,
        [
          "示例物料",
          "EX-001",
          "盒",
          "耗材",
          "",
          "",
          "",
          1200,
          1500,
          5,
          20,
          "主仓",
          0,
          "",
          "",
          "",
        ][i],
      ]),
    ),
  ]);
}
export async function readSheet(file) {
  if (!file || file.size > 1048576)
    throw Error("请选择不超过 1 MB 的 xlsx 文件");
  let length = 0;
  const files = unzipSync(new Uint8Array(await file.arrayBuffer()), {
    filter: (f) => {
      if (
        !["xl/worksheets/sheet1.xml", "xl/sharedStrings.xml"].includes(f.name)
      )
        return false;
      length += f.originalSize;
      if (length > 4194304) throw Error("表格过大");
      return true;
    },
  });
  function parse(key) {
    const xml = strFromU8(files[key]);
    if (xml.includes("<!DOCTYPE")) throw Error("不支持此文件");
    return new DOMParser().parseFromString(xml, "application/xml");
  }
  const key = "xl/sharedStrings.xml",
    strings = files[key]
      ? [...parse(key).querySelectorAll("si")].map((s) => s.textContent)
      : [];
  const all = [
    ...parse("xl/worksheets/sheet1.xml").querySelectorAll("row"),
  ].map((row) => {
    const data = {};
    for (const [j, c] of [...row.querySelectorAll("c")].entries()) {
      if (c.querySelector("f")) throw Error("请先将公式粘贴为值");
      const index = c.hasAttribute("r")
        ? c.getAttribute("r").charCodeAt(0) - 65
        : j;
      const text = c.textContent.trim();
      data[schema[index]] = c.getAttribute("t") === "s" ? strings[+text] : text;
    }
    return data;
  });
  const header = all.shift();
  if (!header || schema.some((k) => header[k] !== name(k, "template")))
    throw Error("请使用导入模板并保留表头");
  if (!all.length || all.length > 300) throw Error("每次导入 1 至 300 行");
  return all;
}
