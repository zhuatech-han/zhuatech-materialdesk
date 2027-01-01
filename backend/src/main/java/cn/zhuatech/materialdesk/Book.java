package cn.zhuatech.materialdesk;

import static cn.zhuatech.materialdesk.Rules.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  static final Set<String> RIGHTS =
      Set.of("档案", "进货", "出库", "盘点", "申请", "审批", "限额", "报表", "对账", "批次", "预警", "打印");
  static final Set<String> OPS =
      Set.of(
          "改密", "员工", "部门", "审批设置", "供应商", "物料", "导入", "采购", "审核", "取消采购", "到货", "入库", "退货", "撤销入库",
          "申请", "初审", "通过", "驳回", "撤回", "领用", "调拨", "报废", "签收", "盘点任务", "录入", "确认差异", "终止", "直接盘点",
          "付款", "月结");

  void audit(String actor, String op, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created) values(?,?,?,?,?)",
        actor,
        op,
        target,
        result,
        now());
  }

  Map<String, Object> one(String sql, Object... args) {
    var list = db.queryForList(sql, args);
    if (list.isEmpty()) throw new Problem(404, "记录不存在，请刷新");
    return list.getFirst();
  }

  long scalar(String sql, Object... args) {
    Long v = db.queryForObject(sql, Long.class, args);
    return v == null ? 0 : v;
  }

  int insert(String sql, Object... args) {
    db.update(sql, args);
    return (int) scalar("select last_insert_id()");
  }

  User active(User u, boolean lock) {
    if (lock) scalar("select id from policy where id=1 for update");
    if (u == null
        || scalar(
                "select count(*) from account where id=? and enabled=1 and revision=?",
                u.id(),
                u.revision())
            == 0) throw new Problem(401, "请重新登录");
    return u;
  }

  static long n(Map<String, Object> r, String k) {
    return ((Number) r.get(k)).longValue();
  }

  static String str(Map<String, Object> r, String k) {
    return Objects.toString(r.get(k), "");
  }

  static void check(boolean ok, String why) {
    if (!ok) throw new Problem(409, why);
  }

  static String opt(Map<String, String> d, String k, int len) {
    return Objects.toString(d.get(k), "").isBlank() ? "" : field(d, k, len);
  }

  static int number(Map<String, String> d, String k) {
    String v = field(d, k, 7);
    if (!v.matches("[0-9]{1,7}")) throw new Problem("请填写不超过七位的非负整数");
    return Integer.parseInt(v);
  }

  static int qty(Map<String, String> d) {
    int q = number(d, "qty");
    if (q == 0) throw new Problem("数量必须大于零");
    return q;
  }

  static long yuan(Map<String, String> d, String k) {
    String v = field(d, k, 10);
    return v.matches("0(\\.00?)?") ? 0 : money(v);
  }

  static LocalDate date(String v) {
    try {
      LocalDate a = LocalDate.parse(v);
      if (a.getYear() >= 1900 && a.getYear() <= 9999) return a;
    } catch (Exception ignored) {
    }
    throw new Problem("日期需为 YYYY-MM-DD");
  }

  static String pick(Map<String, String> d, String k, String... choices) {
    String v = field(d, k, 40);
    if (!List.of(choices).contains(v)) throw new Problem("请选择有效选项");
    return v;
  }

  static String wh(Map<String, String> d) {
    return pick(d, "warehouse", "主仓", "分仓");
  }

  Map<String, Object> record(String table, Map<String, String> d) {
    var row = one("select * from " + table + " where id=?", id(d, "id"));
    check(n(row, "revision") == id(d, "revision"), "记录已变化，请刷新核对");
    return row;
  }

  String vendor(Map<String, String> d) {
    String v = field(d, "vendor", 60);
    one("select id from supplier where vendor=?", v);
    return v;
  }

  void note(int who, String content) {
    db.update("insert into notice(who,content,created) values(?,?,?)", who, content, now());
  }

  void warn(String text) {
    db.update(
        "insert into notice(who,content,created) select id,?,? from account where enabled=1 and (kind='admin' or find_in_set('预警',rights_list))",
        text,
        now());
  }

  @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Shanghai")
  @Transactional
  public void digest() {
    if (db.update(
            "update policy set digest=? where id=1 and (digest is null or digest<>?)",
            now().toLocalDate(),
            now().toLocalDate())
        == 1) {
      StringJoiner j = new StringJoiner("、");
      for (var r : db.queryForList("select state,count(*) total from warnings group by state"))
        j.add(str(r, "state") + " " + n(r, "total") + " 项");
      warn("每日库存汇总 · " + (j.length() == 0 ? "无预警" : j));
    }
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    active(u, true);
    String op = field(d, "op", 20), actor = u.login();
    if (!OPS.contains(op)) throw new Problem("未知操作");
    String ref = field(d, "token", 64);
    if (!ref.matches("[A-Za-z0-9-]{12,64}")) throw new Problem("提交编号不合法");
    db.update("insert into submission values(?,?,?)", ref, actor, now());
    int key = opt(d, "id", 9).isEmpty() ? 0 : id(d, "id");
    switch (op) {
      case "改密" -> {
        if (!encoder.matches(
            Objects.toString(d.get("old"), ""),
            str(one("select passhash from account where id=?", u.id()), "passhash")))
          throw new Problem("原密码错误");
        db.update(
            "update account set passhash=?,revision=revision+1 where id=?",
            encoder.encode(password(d.get("password"))),
            u.id());
        key = u.id();
      }
      case "员工" -> {
        u.require(u.admin());
        String kind = pick(d, "kind", "员工", "主管", "仓管", "财务", "自定义"),
            dept = field(d, "dept", 40),
            label = field(d, "label", 48),
            rights = field(d, "rights", 100);
        one("select id from department where dept=?", dept);
        for (String k : rights.split(",")) {
          if (!RIGHTS.contains(k)) throw new Problem("未知权限");
          if (kind.equals("主管")) u.require(Set.of("申请", "审批", "报表", "打印").contains(k));
          if (kind.equals("财务")) u.require(Set.of("报表", "对账", "打印").contains(k));
        }
        int enabled = Integer.parseInt(pick(d, "enabled", "1", "0"));
        if (key == 0) {
          String login = field(d, "login", 32);
          if (!login.matches("[A-Za-z0-9_-]+")) throw new Problem("账号限字母、数字、下划线及短横线");
          key =
              insert(
                  "insert into account(login,label,kind,dept,rights_list,passhash,enabled,created) values(?,?,?,?,?,?,?,?)",
                  login,
                  label,
                  kind,
                  dept,
                  rights,
                  encoder.encode(password(d.get("password"))),
                  enabled,
                  now());
        } else {
          var a = record("account", d);
          u.require(!"admin".equals(a.get("kind")));
          db.update(
              "update account set label=?,kind=?,dept=?,rights_list=?,enabled=?,passhash=?,revision=revision+1 where id=?",
              label,
              kind,
              dept,
              rights,
              enabled,
              opt(d, "password", 72).isEmpty()
                  ? a.get("passhash")
                  : encoder.encode(password(d.get("password"))),
              key);
        }
      }
      case "部门" -> {
        u.need("限额");
        long quota = yuan(d, "quota");
        if (key == 0)
          key =
              insert("insert into department(dept,quota) values(?,?)", field(d, "dept", 40), quota);
        else {
          record("department", d);
          db.update("update department set quota=?,revision=revision+1 where id=?", quota, key);
        }
      }
      case "审批设置" -> {
        u.require(u.admin());
        key = Integer.parseInt(pick(d, "levels", "1", "2"));
        db.update("update policy set levels=? where id=1", key);
      }
      case "供应商" -> {
        u.need("档案");
        String contact = opt(d, "contact", 80);
        if (key == 0)
          key =
              insert(
                  "insert into supplier(vendor,contact) values(?,?)",
                  field(d, "vendor", 60),
                  contact);
        else {
          record("supplier", d);
          db.update("update supplier set contact=?,revision=revision+1 where id=?", contact, key);
        }
      }
      case "物料" -> {
        u.need("档案");
        key = item(d, false);
        if (d.containsKey("photo")) {
          String photo = d.get("photo");
          db.update("delete from item_photo where item=?", key);
          if (photo != null && !photo.isEmpty()) {
            if (photo.length() > 350000
                || !photo.startsWith("data:image/jpeg;base64,/9j/")
                || !photo.substring(23).matches("[A-Za-z0-9+/=]+")) throw new Problem("请选择有效图片");
            db.update("insert into item_photo values(?,?)", key, photo);
          }
        }
      }
      case "导入" -> {
        u.need("档案");
        key = 0;
        List<Map<String, String>> lines;
        try {
          lines =
              new tools.jackson.databind.ObjectMapper()
                  .readValue(
                      field(d, "lines", 500000),
                      new tools.jackson.core.type.TypeReference<List<Map<String, String>>>() {});
        } catch (Exception e) {
          throw new Problem("表格格式异常");
        }
        if (lines == null || lines.isEmpty() || lines.size() > 300)
          throw new Problem("每次导入 1 至 300 行");
        Set<Integer> seen = new HashSet<>();
        for (var line : lines) {
          if (line == null) throw new Problem("空记录");
          line.remove("id");
          int product = item(line, true);
          check(seen.add(product), "表中物料重复");
          if (!opt(line, "qty", 7).isEmpty() && number(line, "qty") > 0) {
            u.need("进货");
            receive(line, product, 0, actor, "导入");
          }
          key++;
        }
      }
      case "采购" -> {
        u.need("进货");
        int i = id(d, "item");
        one("select id from item where id=?", i);
        key =
            insert(
                "insert into purchase(item,warehouse,vendor,qty,state,actor,created) values(?,?,?,?,'待审核',?,?)",
                i,
                wh(d),
                vendor(d),
                qty(d),
                actor,
                now());
      }
      case "审核", "取消采购", "到货" -> {
        u.need("进货");
        var p = record("purchase", d);
        String s = str(p, "state");
        check(Set.of("待审核", "在途", "部分到货").contains(s), "订单已结束");
        int add = 0;
        String next = "已取消";
        if (op.equals("审核")) {
          check(s.equals("待审核"), "已审核");
          next = "在途";
        }
        if (op.equals("到货")) {
          check(!s.equals("待审核"), "请先审核");
          add = qty(d);
          long left = n(p, "qty") - n(p, "received") - add;
          check(left >= 0, "超过在途数量");
          next = left == 0 ? "已到齐" : "部分到货";
          d.put("vendor", str(p, "vendor"));
          d.put("warehouse", str(p, "warehouse"));
          receive(d, (int) n(p, "item"), key, actor, "进货");
        }
        db.update(
            "update purchase set received=received+?,state=?,revision=revision+1 where id=?",
            add,
            next,
            key);
      }
      case "入库" -> {
        u.need("进货");
        key = receive(d, id(d, "item"), 0, actor, "进货");
      }
      case "退货", "撤销入库" -> {
        u.need("进货");
        var r = record("receipt", d);
        boolean cancel = op.equals("撤销入库");
        long returned = n(r, "returned"), q = cancel ? n(r, "qty") : qty(d);
        check(returned + q <= n(r, "qty"), "退货数量超过可退数量");
        int lot = (int) n(r, "lot");
        if (cancel)
          check(scalar("select count(*) from ledger where lot=?", lot) == 1, "批次已有变动，不能整单撤销");
        move(lot, -q, op, key, actor);
        check(
            balance(str(one("select vendor from lot where id=?", lot), "vendor")) >= 0,
            "已付款，请先核对供应商余额");
        db.update(
            "update receipt set returned=returned+?,state=?,revision=revision+1 where id=?",
            q,
            cancel ? "已撤销" : returned + q == n(r, "qty") ? "已退清" : "部分退货",
            key);
        if (cancel && r.get("purchase") != null)
          db.update(
              "update purchase set state=if(state='已取消',state,if(received=?,'在途','部分到货')),received=received-?,revision=revision+1 where id=?",
              q,
              q,
              r.get("purchase"));
      }
      case "申请" -> {
        u.need("申请");
        int i = id(d, "item"), q = qty(d);
        String w = wh(d), memo = field(d, "memo", 160);
        long amount = take(i, w, q, "预估", 0, actor);
        limit(u.dept(), amount);
        String state = scalar("select levels from policy") == 2 ? "待初审" : "待复审";
        key =
            insert(
                "insert into request_form(applicant,person,dept,item,warehouse,qty,memo,state,amount,created,updated) values(?,?,?,?,?,?,?,?,?,?,?)",
                u.id(),
                u.label(),
                u.dept(),
                i,
                w,
                q,
                memo,
                state,
                amount,
                now(),
                now());
        remind(key, state, u.dept());
      }
      case "初审", "通过", "驳回", "撤回" -> {
        var r = record("request_form", d);
        String state = str(r, "state"),
            dept = str(r, "dept"),
            reason = "",
            first = str(r, "first_by"),
            last = actor;
        boolean early = state.equals("待初审");
        check(early || state.equals("待复审"), "申请已结束");
        int owner = (int) n(r, "applicant");
        long amount = n(r, "amount");
        if (op.equals("撤回")) {
          u.require(owner == u.id());
          state = "已撤回";
        } else {
          u.need("审批");
          u.require(
              owner != u.id()
                  && (early
                      ? (u.admin() || u.lead() && dept.equals(u.dept()))
                      : !u.lead() && !actor.equals(first)));
          if (op.equals("驳回")) {
            state = "已驳回";
            reason = field(d, "reason", 160);
          } else if (early) {
            check(op.equals("初审"), "请先初审");
            first = actor;
            last = "";
            state = "待复审";
            remind(key, state, dept);
          } else {
            check(op.equals("通过"), "请执行复审");
            amount =
                dispatch(
                    (int) n(r, "item"),
                    str(r, "warehouse"),
                    (int) n(r, "qty"),
                    "领用",
                    dept,
                    str(r, "person"),
                    str(r, "memo"),
                    "",
                    key,
                    actor);
            state = "已出库";
          }
        }
        db.update(
            "update request_form set state=?,first_by=?,final_by=?,reason=?,amount=?,updated=?,revision=revision+1 where id=?",
            state,
            first,
            last,
            reason,
            amount,
            now(),
            key);
        note(owner, "申请 #" + key + " · " + state + " " + reason);
      }
      case "领用", "报废", "调拨" -> {
        u.need("出库");
        String w = wh(d), dest = op.equals("调拨") ? pick(d, "dest", "主仓", "分仓") : "";
        check(!w.equals(dest), "调出仓与调入仓相同");
        String dept = field(d, "dept", 40);
        one("select id from department where dept=?", dept);
        dispatch(
            id(d, "item"),
            w,
            qty(d),
            op,
            dept,
            field(d, "person", 48),
            field(d, "memo", 160),
            dest,
            null,
            actor);
        key = (int) scalar("select max(id) from dispatch");
      }
      case "签收" -> {
        u.need("出库");
        var r = record("dispatch", d);
        check("待签收".equals(r.get("state")), "当前不能签收");
        for (var lot :
            db.queryForList(
                "select l.*, -g.delta units from ledger g join lot l on l.id=g.lot where g.state='调拨' and g.link_id=?",
                key)) {
          int lid =
              insert(
                  "insert into lot(item,warehouse,batch,made,expiry,vendor,cost,qty,created) values(?,?,?,?,?,?,?,0,?)",
                  lot.get("item"),
                  r.get("dest"),
                  lot.get("batch"),
                  lot.get("made"),
                  lot.get("expiry"),
                  lot.get("vendor"),
                  lot.get("cost"),
                  now());
          move(lid, n(lot, "units"), "调入", key, actor);
        }
        db.update("update dispatch set state='已签收',revision=revision+1 where id=?", key);
      }
      case "盘点任务", "直接盘点" -> {
        u.require(u.admin());
        boolean direct = op.equals("直接盘点");
        String w = wh(d), scope = direct ? "" : opt(d, "scope", 50);
        int item = direct ? id(d, "item") : 0;
        key =
            insert(
                "insert into task(warehouse,scope_name,mode,state,actor,created) values(?,?,?,'盘点中',?,?)",
                w,
                scope,
                direct ? "直接" : pick(d, "mode", "盲盘", "明盘"),
                actor,
                now());
        int size =
            db.update(
                "insert into tally(task,item,book,checkpoint) select ?,s.item,s.qty,coalesce((select max(g.id) from lot l join ledger g on g.lot=l.id where l.warehouse=s.warehouse and l.item=s.item),0) from stock s join item i on i.id=s.item where s.warehouse=? and (?=0 or s.item=?) and (?='' or i.category=? or locate(concat(?,'/'),i.category)=1)",
                key,
                w,
                item,
                item,
                scope,
                scope,
                scope);
        check(size > 0, "范围内无物料");
        if (direct) {
          db.update(
              "update tally set actual=?,actor=? where task=?", number(d, "actual"), actor, key);
          finish(key, w, actor);
        }
      }
      case "录入" -> {
        u.need("盘点");
        var r = record("tally", d);
        check(
            scalar("select count(*) from task where id=? and state='盘点中'", r.get("task")) == 1,
            "盘点已结束");
        db.update(
            "update tally set actual=?,actor=?,revision=revision+1 where id=?",
            number(d, "actual"),
            actor,
            key);
        db.update("update task set revision=revision+1 where id=?", r.get("task"));
      }
      case "确认差异", "终止" -> {
        u.require(u.admin());
        var t = record("task", d);
        check("盘点中".equals(t.get("state")), "盘点已结束");
        if (op.equals("确认差异")) finish(key, str(t, "warehouse"), actor);
        else
          db.update(
              "update task set state='已终止',checked_by=?,revision=revision+1 where id=?",
              actor,
              key);
      }
      case "付款" -> {
        u.need("对账");
        u.require(!u.kind().equals("财务"));
        String v = vendor(d);
        long a = money(d.get("amount"));
        check(a <= balance(v), "超过应付余额");
        key =
            insert(
                "insert into payment(vendor,amount,ref,actor,created) values(?,?,?,?,?)",
                v,
                a,
                field(d, "ref", 64),
                actor,
                now());
      }
      case "月结" -> {
        u.require(u.admin());
        String period = field(d, "period", 7);
        LocalDate start = date(period + "-01");
        check(start.plusMonths(1).isBefore(now().toLocalDate().plusDays(1)), "仅可结算已结束的月份");
        key =
            db.update(
                "insert into snapshot(period,item,warehouse,qty,amount,actor) select ?,l.item,l.warehouse,sum(g.delta),sum(g.amount),? from ledger g join lot l on l.id=g.lot where g.created<? group by l.item,l.warehouse",
                period,
                actor,
                start.plusMonths(1));
        check(key > 0, "尚无历史流水");
      }
      default -> throw new Problem("未知操作");
    }
    audit(actor, op, "#" + key, "成功");
    return Map.of("id", key);
  }

  int item(Map<String, String> d, boolean importing) {
    String barcode = field(d, "barcode", 48),
        title = field(d, "title", 60),
        unit = field(d, "unit", 10),
        category = field(d, "category", 50),
        spec = opt(d, "spec", 50),
        shade = opt(d, "shade", 20),
        v = opt(d, "vendor", 60).isEmpty() ? "" : vendor(d);
    long cost = yuan(d, "cost"), price = yuan(d, "price");
    int safety = number(d, "safety"), ceiling = number(d, "ceiling");
    check(ceiling == 0 || ceiling >= safety, "最高库存不得低于安全库存");
    int key = opt(d, "id", 9).isEmpty() ? 0 : id(d, "id");
    if (importing) {
      var ids =
          db.queryForList(
              "select id from item where barcode=? or title=?", Integer.class, barcode, title);
      check(ids.size() <= 1, "条码与名称对应两个档案");
      if (!ids.isEmpty()) key = ids.getFirst();
    }
    if (key == 0)
      return insert(
          "insert into item(title,barcode,unit,category,spec,shade,cost,price,safety,ceiling,vendor,created) values(?,?,?,?,?,?,?,?,?,?,?,?)",
          title,
          barcode,
          unit,
          category,
          spec,
          shade,
          cost,
          price,
          safety,
          ceiling,
          v,
          now());
    if (!importing) record("item", d);
    db.update(
        "update item set title=?,barcode=?,unit=?,category=?,spec=?,shade=?,cost=?,price=?,safety=?,ceiling=?,vendor=?,revision=revision+1 where id=?",
        title,
        barcode,
        unit,
        category,
        spec,
        shade,
        cost,
        price,
        safety,
        ceiling,
        v,
        key);
    return key;
  }

  int receive(Map<String, String> d, int i, int po, String actor, String type) {
    one("select id from item where id=?", i);
    String batch = opt(d, "batch", 40), made = opt(d, "made", 10), exp = opt(d, "expiry", 10);
    if (!made.isEmpty()) {
      check(!date(made).isAfter(now().toLocalDate()), "生产日期不能晚于今天");
      if (!exp.isEmpty()) check(!date(exp).isBefore(date(made)), "效期早于生产日期");
    }
    boolean initial = type.equals("导入");
    int q = qty(d);
    int l =
        insert(
            "insert into lot(item,warehouse,batch,made,expiry,vendor,cost,qty,created) values(?,?,?,?,?,?,?,0,?)",
            i,
            wh(d),
            batch,
            made.isEmpty() ? null : date(made),
            exp.isEmpty() ? null : date(exp),
            initial ? opt(d, "vendor", 60) : vendor(d),
            yuan(d, "cost"),
            now());
    if (batch.isEmpty())
      db.update("update lot set batch=? where id=?", (initial ? "期初-" : "RK-") + l, l);
    int r =
        initial
            ? 0
            : insert(
                "insert into receipt(lot,purchase,qty,actor,state,created) values(?,?,?,?,'已入库',?)",
                l,
                po == 0 ? null : po,
                q,
                actor,
                now());
    move(l, q, type, r, actor);
    return r;
  }

  long balance(String vendor) {
    return scalar(
            "select sum(g.amount) from ledger g join lot l on g.lot=l.id where l.vendor=? and g.state in ('进货','撤销入库','退货')",
            vendor)
        - scalar("select sum(amount) from payment where vendor=?", vendor);
  }

  void remind(int key, String state, String dept) {
    db.update(
        "insert into notice(who,content,created) select id,?,? from account where enabled=1 and (kind='admin' or (find_in_set('审批',rights_list) and "
            + (state.equals("待初审") ? "kind='主管' and dept=?" : "kind<>'主管' and ?<>''")
            + "))",
        dept + " · 申请 #" + key + " " + state,
        now(),
        dept);
  }

  void limit(String dept, long amount) {
    long cap = scalar("select quota from department where dept=?", dept);
    if (cap > 0)
      check(
          scalar(
                      "select sum(amount) from dispatch where category_type='领用' and dept=? and created>=?",
                      dept,
                      now().toLocalDate().withDayOfMonth(1))
                  + amount
              <= cap,
          "超出部门月度领用限额");
  }

  void move(int lot, long delta, String state, int link, String actor) {
    var r = one("select * from lot where id=?", lot);
    long after = n(r, "qty") + delta;
    check(after >= 0 && after <= 999999999, "批次数量不足或越界");
    db.update("update lot set qty=? where id=?", after, lot);
    db.update(
        "insert into ledger(lot,delta,balance,amount,state,link_id,actor,created) values(?,?,?,?,?,?,?,?)",
        lot,
        delta,
        after,
        delta * n(r, "cost"),
        state,
        link,
        actor,
        now());
  }

  long take(int i, String w, int q, String type, int key, String actor) {
    long cost = 0, left = q;
    for (var r :
        db.queryForList(
            "select * from lot where item=? and warehouse=? and qty>0 and (?='报废' or expiry is null or expiry>=?) order by expiry is null,expiry,created,id",
            i,
            w,
            type,
            now().toLocalDate())) {
      long used = Math.min(left, n(r, "qty"));
      cost += used * n(r, "cost");
      if (key != 0) move((int) n(r, "id"), -used, type, key, actor);
      left -= used;
      if (left == 0) break;
    }
    check(left == 0, "可用库存不足");
    return cost;
  }

  long dispatch(
      int i,
      String w,
      int q,
      String type,
      String dept,
      String person,
      String memo,
      String dest,
      Integer form,
      String actor) {
    var item = one("select * from item where id=?", i);
    int k =
        insert(
            "insert into dispatch(item,warehouse,dest,qty,category_type,dept,person,memo,state,form_id,actor,created) values(?,?,?,?,?,?,?,?,?,?,?,?)",
            i,
            w,
            dest,
            q,
            type,
            dept,
            person,
            memo,
            dest.isEmpty() ? "已出库" : "待签收",
            form,
            actor,
            now());
    long amount = take(i, w, q, type, k, actor);
    if (type.equals("领用")) limit(dept, amount);
    db.update("update dispatch set amount=? where id=?", amount, k);
    long rest = scalar("select sum(qty) from lot where item=? and warehouse=?", i, w);
    if (rest <= n(item, "safety"))
      warn(w + " · " + str(item, "title") + " 余 " + rest + str(item, "unit") + "，已达安全库存线");
    return amount;
  }

  static long scaled(long cumulative, long actual, long total) {
    return (cumulative * actual + total / 2) / total;
  }

  void finish(int task, String w, String actor) {
    var rows = db.queryForList("select * from tally where task=? and actual is not null", task);
    check(!rows.isEmpty(), "尚未录入任何实盘数");
    for (var r : rows) {
      long item = n(r, "item"), actual = n(r, "actual"), book = n(r, "book");
      check(
          scalar(
                  "select max(g.id) from ledger g join lot l on l.id=g.lot where l.item=? and l.warehouse=?",
                  item,
                  w)
              == n(r, "checkpoint"),
          "盘点期间库存已变化，请终止并重盘");
      if (book == actual) continue;
      if (book == 0) {
        int lot =
            insert(
                "insert into lot(item,warehouse,batch,cost,qty,created) select id,?,?,cost,0,? from item where id=?",
                w,
                "盘盈-" + task,
                now(),
                item);
        move(lot, actual, "盘点", task, actor);
      } else {
        long cum = 0, allocated = 0;
        for (var l :
            db.queryForList(
                "select * from lot where item=? and warehouse=? and qty>0 order by id", item, w)) {
          cum += n(l, "qty");
          long next = scaled(cum, actual, book), delta = next - allocated - n(l, "qty");
          if (delta != 0) move((int) n(l, "id"), delta, "盘点", task, actor);
          allocated = next;
        }
      }
    }
    db.update(
        "update task set state='已确认',checked_by=?,revision=revision+1 where id=?", actor, task);
  }
}
