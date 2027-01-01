package cn.zhuatech.materialdesk;

import static cn.zhuatech.materialdesk.Rules.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Queries {
  final Api api;

  Queries(Api api) {
    this.api = api;
  }

  @GetMapping("/photo")
  Object photo(HttpServletRequest req, @RequestParam int item) {
    api.current(req).need("档案");
    var files =
        api.db.queryForList("select photo from item_photo where item=?", String.class, item);
    return Map.of("photo", files.isEmpty() ? "" : files.getFirst());
  }

  @GetMapping("/choices")
  Object choices(HttpServletRequest r) {
    User u = api.current(r);
    var db = api.db;
    return Map.of(
        "items",
        u.can("进货") || u.can("出库") || u.can("申请") || u.admin()
            ? db.queryForList("select id,title,barcode,unit from item order by title")
            : List.of(),
        "departments",
        u.admin() || u.can("出库") ? db.queryForList("select dept from department") : List.of(),
        "vendors",
        u.can("进货") || u.can("档案") || u.can("对账")
            ? db.queryForList("select vendor from supplier")
            : List.of(),
        "levels",
        db.queryForObject("select levels from policy", Integer.class));
  }

  @ExceptionHandler(Problem.class)
  org.springframework.http.ResponseEntity<?> problem(Problem e) {
    return api.problem(e);
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest req,
      @RequestParam String kind,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String warehouse,
      @RequestParam(defaultValue = "") String start,
      @RequestParam(defaultValue = "") String end,
      @RequestParam(defaultValue = "0") int task,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "false") boolean export) {
    var u = api.current(req);
    var db = api.db;
    String permission =
        switch (kind) {
          case "items", "vendors" -> "档案";
          case "orders", "receipts", "suggest" -> "进货";
          case "dispatch" -> "出库";
          case "forms" -> "审批";
          case "mine" -> "申请";
          case "tasks", "tally" -> "盘点";
          case "departments" -> "限额";
          case "lots" -> "批次";
          case "warnings" -> "预警";
          case "payments", "bills" -> "对账";
          case "ledger",
                  "usage",
                  "summary",
                  "flow",
                  "group",
                  "byvendor",
                  "abc",
                  "slow",
                  "trend",
                  "snapshots" ->
              "报表";
          case "notices" -> "";
          default -> "管理";
        };
    if (!permission.isEmpty()) u.need(permission);
    if (u.lead()) u.require(Set.of("forms", "mine", "usage", "notices").contains(kind));
    if (export) u.require(!Set.of("mine", "accounts", "notices", "audit", "tally").contains(kind));
    if (page < 1 || q.length() > 80) throw new Problem("查询条件无效");
    var today = now().toLocalDate();
    var a = start.isEmpty() ? today.withDayOfMonth(1) : Book.date(start);
    var b = end.isEmpty() ? today : Book.date(end);
    boolean period =
        Set.of("usage", "summary", "flow", "group", "byvendor", "abc", "slow", "trend", "bills")
            .contains(kind);
    if (period && a.isAfter(b)) throw new Problem("起始日期晚于结束日期");
    String before = "'" + a + "'",
        after = "'" + b.plusDays(1) + "'",
        during = ">=" + before + " and created<" + after;
    var args = new ArrayList<Object>();
    String sort = "id desc", sql, search = "id", filter = "";
    boolean dated = false, wh = false, status = false;
    String product = "i.title,i.barcode,i.unit,",
        common = "id,title,barcode",
        join = " join item i on i.id=";
    String lead = "";
    if (u.lead()) {
      lead = " and dept=?";
      args.add(u.dept());
    }
    switch (kind) {
      case "items" -> {
        sql =
            "select i.*,s.warehouse,s.qty,s.usable,s.transit,case when s.qty<=i.safety then '低库存' when i.ceiling>0 and s.qty>i.ceiling then '超库存' else '正常' end state from item i join stock s on s.item=i.id";
        wh = status = true;
        search = common + ",category,spec,vendor";
        sort = "id desc,warehouse";
      }
      case "suggest" -> {
        sql =
            "select i.id,"
                + product
                + "i.vendor,s.warehouse,i.safety,s.qty,s.transit,2*i.safety-s.qty-s.transit suggested from item i join stock s on s.item=i.id where s.qty<i.safety and 2*i.safety>s.qty+s.transit";
        wh = true;
        search = common + ",vendor";
      }
      case "vendors" -> {
        sql = "select * from supplier";
        search = "vendor,contact";
      }
      case "departments" -> {
        sql =
            "select d.*,(select coalesce(sum(amount),0) from dispatch where dept=d.dept and category_type='领用' and created>=?) spent from department d";
        args.add(today.withDayOfMonth(1));
        search = "dept";
      }
      case "accounts" -> {
        sql =
            "select id,label,login,kind,dept,rights_list,enabled,revision,if(enabled,'启用','停用') state from account where kind<>'admin'";
        search = "label,login,dept,kind";
        status = true;
      }
      case "orders", "forms", "mine", "dispatch" -> {
        String table =
            kind.equals("orders")
                ? "purchase"
                : kind.equals("dispatch") ? "dispatch" : "request_form";
        sql =
            "select "
                + product
                + "d.* from "
                + table
                + " d"
                + join
                + "d.item where 1=1"
                + (kind.equals("mine") ? " and applicant=" + u.id() : lead);
        search = common + (kind.equals("orders") ? ",vendor,actor" : ",dept,person,memo");
        wh = status = dated = true;
      }
      case "lots" -> {
        sql =
            "select "
                + product
                + "l.*,case when expiry<? then '已过期' when expiry<=? then '临期' else '正常' end state from lot l"
                + join
                + "l.item";
        args.add(today);
        args.add(today.plusDays(30));
        search = common + ",batch,vendor";
        wh = status = dated = true;
        sort = "qty=0,expiry is null,expiry,id";
      }
      case "warnings" -> {
        sql = "select * from warnings";
        search = common + ",batch";
        wh = status = true;
        sort = "state,title,warehouse,id";
      }
      case "receipts" -> {
        sql =
            "select "
                + product
                + "r.*,l.batch,l.warehouse,l.vendor,l.cost,l.expiry,l.made,(r.qty-r.returned)*l.cost amount from receipt r join lot l on l.id=r.lot"
                + join
                + "l.item";
        search = common + ",batch,vendor,purchase";
        wh = status = dated = true;
      }
      case "tasks" -> {
        sql =
            "select t.*,count(y.id) total,count(y.actual) counted,"
                + (u.admin() ? "sum(if(y.actual<>y.book,1,0))" : "null")
                + " gaps from task t join tally y on y.task=t.id group by t.id";
        search = "id,actor,scope_name";
        wh = dated = status = true;
      }
      case "tally" -> {
        sql =
            "select "
                + product
                + "y.id,y.actual,y.actor,y.revision,t.mode,t.state,t.warehouse,t.id task, "
                + (u.admin()
                    ? "y.book,y.actual-y.book gap"
                    : "if(t.mode='盲盘',null,y.book) book,if(t.mode='盲盘',null,y.actual-y.book) gap")
                + " from tally y join task t on t.id=y.task"
                + join
                + "y.item where t.id=?";
        args.add(task);
        search = common;
        sort = "id";
      }
      case "notices" -> {
        sql = "select id,content,created from notice where who=" + u.id();
        search = "content";
        dated = true;
      }
      case "audit" -> {
        sql = "select id,event,actor,target,result state,created from audit";
        search = "id,event,actor,target";
        status = dated = true;
      }
      case "ledger" -> {
        sql =
            "select "
                + product
                + "g.*,l.warehouse,l.batch,l.vendor,l.cost from ledger g join lot l on g.lot=l.id"
                + join
                + "l.item";
        search = common + ",batch,actor,link_id,vendor";
        wh = status = dated = true;
      }
      case "snapshots" -> {
        sql = "select " + product + "s.* from snapshot s" + join + "s.item";
        search = common + ",period";
        wh = true;
      }
      case "usage" -> {
        sql =
            "select min(id) id,dept,count(distinct item) kinds,sum(qty) qty,sum(amount) amount from dispatch where category_type='领用' and created "
                + during
                + lead
                + " group by dept";
        search = "dept";
        sort = "amount desc,id";
      }
      case "summary" -> {
        sql =
            "select min(d.id) id,i.title,i.barcode,d.category_type state,sum(d.qty) qty,sum(d.amount) amount from dispatch d"
                + join
                + "d.item where d.created>="
                + before
                + " and d.created<"
                + after
                + " group by d.item,d.category_type";
        search = common;
        status = true;
      }
      case "payments" -> {
        sql = "select * from payment";
        search = "vendor,actor,ref";
        dated = true;
      }
      case "bills" -> {
        sql =
            "select s.id,s.vendor,coalesce(x.purchases,0) purchases,coalesce(x.returns_sum,0) returns_sum,coalesce(x.purchases+x.returns_sum,0) due,coalesce(x.gross,0) gross,coalesce(y.paid,0) paid,coalesce(x.gross,0)-coalesce(y.paid,0) outstanding from supplier s left join (select l.vendor,sum(g.amount) gross,sum(if(g.created>="
                + before
                + " and g.created<"
                + after
                + " and g.amount>0,g.amount,0)) purchases,sum(if(g.created>="
                + before
                + " and g.created<"
                + after
                + " and g.amount<0,g.amount,0)) returns_sum from ledger g join lot l on l.id=g.lot where g.state in ('进货','退货','撤销入库') group by l.vendor)x on s.vendor=x.vendor left join (select vendor,sum(amount) paid from payment group by vendor)y on s.vendor=y.vendor";
        search = "vendor";
      }
      case "abc" -> {
        sql =
            "select t.*,case when ratio<0.8 then 'A' when ratio<0.95 then 'B' else 'C' end state from (select x.*,(sum(amount) over(order by amount desc,id)-amount)/nullif(sum(amount) over(),0) ratio from (select i.id,i.title,i.barcode,sum(d.amount) amount,sum(d.qty) qty from dispatch d"
                + join
                + "d.item where category_type<>'调拨' and d.created>="
                + before
                + " and d.created<"
                + after
                + " group by i.id)x)t";
        sort = "amount desc,id";
        search = common;
        status = true;
      }
      case "trend" -> {
        sql =
            "select min(id) id,date(created) day,sum(greatest(delta,0)) inbound,sum(greatest(-delta,0)) outbound from ledger where created "
                + during
                + " group by date(created)";
        search = "day";
        sort = "day desc";
      }
      case "flow", "group", "byvendor", "slow" -> {
        String dim =
            switch (kind) {
              case "group" -> "i.category";
              case "byvendor" -> "coalesce(nullif(l.vendor,''),'未指定')";
              default -> "i.id";
            };
        boolean single = dim.equals("i.id");
        sql =
            "select min(g.id) id,"
                + (single ? product : "" + dim + " dimension,")
                + "sum(if(g.created<"
                + before
                + ",g.delta,0)) opening,sum(if(g.created<"
                + before
                + ",g.amount,0)) opening_value,sum(if(g.created>="
                + before
                + ",greatest(g.delta,0),0)) inbound,sum(if(g.created>="
                + before
                + ",greatest(g.amount,0),0)) in_value,sum(if(g.created>="
                + before
                + ",greatest(-g.delta,0),0)) outbound,sum(if(g.created>="
                + before
                + ",greatest(-g.amount,0),0)) out_value,sum(g.delta) closing,sum(g.amount) closing_value,datediff('"
                + b
                + "',max(g.created)) idle from ledger g join lot l on l.id=g.lot"
                + join
                + "l.item where g.created<"
                + after
                + " group by "
                + dim;
        if (kind.equals("slow")) {
          sql =
              "select v.*,round(2*outbound/nullif(opening+closing,0),3) turnover,round("
                  + (java.time.temporal.ChronoUnit.DAYS.between(a, b) + 1)
                  + "*(opening+closing)/nullif(2*outbound,0),1) cycle_days from ("
                  + sql
                  + ") v";
          sort = "idle desc,id";
        }
        search = single ? common : "dimension";
      }
      default -> throw new Problem("未知列表");
    }
    if (!q.isBlank()) {
      filter += " and locate(?,concat_ws(' '," + search + "))>0";
      args.add(q.strip());
    }
    if (wh && !warehouse.isBlank()) {
      filter += " and warehouse=?";
      args.add(warehouse);
    }
    if (status && !state.isBlank()) {
      filter += " and state=?";
      args.add(state);
    }
    if (dated && !start.isBlank()) {
      filter += " and created>=?";
      args.add(a);
    }
    if (dated && !end.isBlank()) {
      filter += " and created<?";
      args.add(b.plusDays(1));
    }
    String from = " from (" + sql + ") report_data where 1=1" + filter;
    long total = api.book.scalar("select count(*)" + from, args.toArray());
    page = Math.min(page, Math.max(1, (int) ((total + 9) / 10)));
    if (export && total > 10000) throw new Problem("请筛选至一万行以内");
    var rows =
        Api.localize(
            db.queryForList(
                "select *"
                    + from
                    + " order by "
                    + sort
                    + (export ? "" : " limit 10 offset " + ((page - 1) * 10)),
                args.toArray()));
    return Map.of("rows", rows, "total", total, "page", page);
  }
}
