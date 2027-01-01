[中文](README.md) | [English](README.en.md)

# MaterialDesk · 知华库存物料领用管理系统

[知华科技 · 上海如静知华信息科技有限公司](https://www.zhuatech.cn/) · v1.0.0 · Spring Boot 4 / Vue 3 / MySQL 8.4

员工填用途和数量，主管核对本部门申请，仓管复审后按效期扣批次。财务按部门查实际领用成本，按供应商核对应付与线下付款。

**商业授权或深度定制开发请联系知华科技** · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993) · WeChat zhuatech / zhuatech2

[部署与操作手册](docs/operations.md) · [License](LICENSE)

![物料档案](docs/images/items-1440.png)

## 部署

需要 Node.js 24.19 和 Docker Compose v2。在源码根目录执行以下命令。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

打开 [物料工作台](http://127.0.0.1:4390/)，首次使用 admin 和本机 .env 中的 ADMIN_PASSWORD。点击姓名改密。员工使用分配的账号从同一入口进入。手机访问需要自行配置同源 HTTPS。

单单位、双仓、单后端实例。按整数份管理，一单一种物料。审批可选一级或两级，部门月限额按批次成本核算。站内提醒、浏览器打印、XLSX 模板导入和报表导出。拍照识码依赖浏览器能力。未对接微信消息、支付网关或专用硬件。以下为虚构业务数据的实测截图。

## 建档与采购

![手机库存](docs/images/items-390.png)

![档案详情](docs/images/detail-1440.png)

![手机编辑](docs/images/edit-390.png)

![期初导入](docs/images/import.png)

![采购在途](docs/images/orders.png)

![分批到货](docs/images/receive.png)

![补货建议](docs/images/suggest.png)

![扫码入库](docs/images/receipt-edit.png)

![进货记录](docs/images/receipts.png)

## 领用、审批与效期

![员工领用](docs/images/apply.png)

![我的申请](docs/images/mine-390.png)

![审批列表](docs/images/forms.png)

![审批详情](docs/images/approval.png)

![出库调拨](docs/images/dispatch.png)

![批次效期](docs/images/lots.png)

![标签打印](docs/images/label.png)

![库存预警](docs/images/warnings.png)

## 盘点与部门对账

![盘点任务](docs/images/tasks.png)

![盲盘录入](docs/images/blind.png)

![保存实盘](docs/images/tally-saved.png)

![库存流水](docs/images/ledger.png)

![物料台账](docs/images/flow.png)

![部门对账](docs/images/usage.png)

## 分析与权限

![分类汇总](docs/images/group.png)

![ABC分类](docs/images/abc.png)

![呆滞周转](docs/images/slow.png)

![供应商对账](docs/images/bills.png)

![员工权限](docs/images/rights.png)

![操作日志](docs/images/audit.png)

## 隔离测试

仅在一次性空库运行，自动写入测试记录。

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18703 node scripts/init-env.js .env.qa
docker compose -p materialqa --env-file .env.qa up -d --build --wait --wait-timeout 240
MATERIAL_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p materialqa --env-file .env.qa stop
```

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-materialdesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
