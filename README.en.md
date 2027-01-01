[中文](README.md) | [English](README.en.md)

# MaterialDesk · Internal material requisitions and inventory

[知华科技 · 上海如静知华信息科技有限公司](https://www.zhuatech.cn/) · v1.0.0 · Spring Boot 4 / Vue 3 / MySQL 8.4

Employees request supplies. Supervisors review their own department, and warehouse staff approve issues against the earliest eligible lots. Finance reconciles actual issue costs and supplier balances.

**Licensing and custom development** · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993) · WeChat zhuatech / zhuatech2

[Operations in Chinese](docs/operations.md) · [License](LICENSE)

![Material catalog](docs/images/items-1440.png)

## Deployment

Use Node.js 24.19 and Docker Compose v2 in the repository root.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Open [MaterialDesk](http://127.0.0.1:4390/). Sign in as admin with ADMIN_PASSWORD from the local .env. Click the account name to change the password. All roles share one URL. Configure same-origin HTTPS for mobile access.

One organization, two warehouses, one application instance. Each document handles one material in whole units. Optional two-stage approval, monthly department caps, in-app alerts, browser printing and XLSX reports. Photo recognition depends on browser support. No external messaging, payment gateway or dedicated hardware integration. The UI is Chinese. Screenshots show synthetic records.

## Catalog and procurement

![Mobile inventory](docs/images/items-390.png)

![Material record](docs/images/detail-1440.png)

![Mobile editor](docs/images/edit-390.png)

![Opening inventory](docs/images/import.png)

![Purchase orders](docs/images/orders.png)

![Partial receipt](docs/images/receive.png)

![Replenishment](docs/images/suggest.png)

![Barcode entry](docs/images/receipt-edit.png)

![Goods received](docs/images/receipts.png)

## Requests, approvals and lots

![Requisition](docs/images/apply.png)

![My requests](docs/images/mine-390.png)

![Approval queue](docs/images/forms.png)

![Review](docs/images/approval.png)

![Issues and transfers](docs/images/dispatch.png)

![Lot expiry](docs/images/lots.png)

![QR label](docs/images/label.png)

![Alerts](docs/images/warnings.png)

## Counting and reconciliation

![Counts](docs/images/tasks.png)

![Blind entry](docs/images/blind.png)

![Saved count](docs/images/tally-saved.png)

![Movements](docs/images/ledger.png)

![Stock balances](docs/images/flow.png)

![Department costs](docs/images/usage.png)

## Analytics and access

![Category totals](docs/images/group.png)

![ABC analysis](docs/images/abc.png)

![Turnover](docs/images/slow.png)

![Supplier balances](docs/images/bills.png)

![Permissions](docs/images/rights.png)

![Audit log](docs/images/audit.png)

## Isolated tests

Run only on an empty disposable database. Fixtures are written during the tests.

```sh
npm ci --ignore-scripts
npx playwright install chromium
npm run verify
WEB_PORT=18703 node scripts/init-env.js .env.qa
docker compose -p materialqa --env-file .env.qa up -d --build --wait --wait-timeout 240
MATERIAL_ENV=.env.qa CHANNEL=chromium npm test
docker compose -p materialqa --env-file .env.qa stop
```

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-materialdesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
