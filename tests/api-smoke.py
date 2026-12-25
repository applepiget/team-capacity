# -*- coding: utf-8 -*-
"""M-05 / M-01 接口层用例自动执行（真实后端 + 真实 MySQL）"""
import json
import urllib.request
import urllib.error

BASE = "http://127.0.0.1:8081"
results = []


def call(path, body, token=None):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json", **({"token": token} if token else {})},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8"))


def check(case_id, desc, expected, actual, extra=""):
    ok = expected == actual
    results.append((case_id, desc, expected, actual, "PASS" if ok else "FAIL", extra))


# ---------- 登录 ----------
st, r = call("/udp-aplt/team/auth/login", {"role": "manager"})
mgr = r.get("data", {}) if r.get("code") == 200 else {}
check("LOGIN-01", "管理者登录 userId=manager/personId=null", ("200", "manager", None),
      (str(st), mgr.get("userId"), mgr.get("personId")))

st, r = call("/udp-aplt/team/auth/login", {"role": "member", "personId": "1900000000000000001"})
mem = r.get("data", {}) if r.get("code") == 200 else {}
check("LOGIN-02", "成员登录回显 personId", ("200", "1900000000000000001"),
      (str(st), mem.get("personId")))

st, r = call("/udp-aplt/team/auth/login", {"role": "viewer"})
viewer = r.get("data", {}) if r.get("code") == 200 else {}
check("LOGIN-03", "只读用户登录", ("200", "viewer"), (str(st), viewer.get("userId")))

st, r = call("/udp-aplt/team/auth/login", {"role": "member"})
check("TC-AUTH-003", "成员缺 personId 返回 1001", ("200", 1001, "成员登录必须选择人员身份"),
      (str(st), r.get("code"), r.get("msg")))

st, r = call("/udp-aplt/team/auth/login", {"role": "root"})
check("TC-AUTH-005", "角色非法返回 1001", ("200", 1001, "角色不合法"), (str(st), r.get("code"), r.get("msg")))

T_MGR, T_MEM, T_VIEWER = mgr.get("token"), mem.get("token"), viewer.get("token")

# ---------- 鉴权 ----------
st, r = call("/udp-aplt/team/person/stats", {})
check("TC-AUTH-008", "无令牌访问 stats 返回 1009", 1009, r.get("code"))

st, r = call("/udp-aplt/team/person/list", {"pageNo": 1, "pageSize": 1})
check("TC-AUTH-009", "无令牌访问 list 放行（白名单）", 200, r.get("code"))

st, r = call("/udp-aplt/team/person/create", {"personName": "越权测试", "personType": 1}, T_VIEWER)
check("TC-AUTH-010", "viewer 调 create 返回 1003", 1003, r.get("code"))

st, r = call("/udp-aplt/team/person/delete", {"personId": "1900000000000000005"}, T_MEM)
check("TC-AUTH-017", "member 调 delete 返回 1003", 1003, r.get("code"))

# ---------- 统计与列表 ----------
st, r = call("/udp-aplt/team/person/stats", {}, T_MGR)
d = r.get("data") or {}
check("TC-PM-027", "stats 与 SQL 手算一致 (5/4/8)",
      (5, 4, 8), (d.get("activeOwnCount"), d.get("activeOutsourceCount"), d.get("capacityCount")))

st, r = call("/udp-aplt/team/person/list", {"pageNo": 1, "pageSize": 100}, T_MGR)
d = r.get("data") or {}
check("TC-PM-026", "白名单 list 返回 10 行且仅人员档案字段",
      (10, True), (d.get("total"), set(d["list"][0].keys()) == {
          "personId", "personName", "personType", "personTypeDesc",
          "status", "statusDesc", "capacityFlag", "remark", "updatedAt"}))

st, r = call("/udp-aplt/team/person/list", {"status": 2, "pageNo": 1, "pageSize": 10}, T_MGR)
d = r.get("data") or {}
check("TC-PM-032", "离场人员默认可见且文案为「离场」", (1, "赵敏", "离场"),
      (d.get("total"), d["list"][0]["personName"], d["list"][0]["statusDesc"]))

st, r = call("/udp-aplt/team/person/list", {"pageSize": 101}, T_MGR)
check("TC-PM-002", "pageSize=101 返回 1001", 1001, r.get("code"))

st, r = call("/udp-aplt/team/person/list", {"sortBy": "id;drop table team_person"}, T_MGR)
check("TC-PM-004", "排序字段注入被拒 1001", 1001, r.get("code"))

# ---------- 写路径 ----------
st, r = call("/udp-aplt/team/person/create",
             {"personName": "  接口验证员  ", "personType": 2, "remark": "smoke"}, T_MGR)
created = (r.get("data") or {})
tmp_id = created.get("personId")
check("TC-PM-014", "新增成功：姓名 trim、默认在岗计产能",
      (200, "接口验证员", 1, 1), (r.get("code"), created.get("personName"),
                                  created.get("status"), created.get("capacityFlag")), "id=" + str(tmp_id))

st, r = call("/udp-aplt/team/person/create", {"personName": "接口验证员", "personType": 1}, T_MGR)
check("TC-PM-015", "重名新增返回 1004", (1004, "人员姓名已存在"), (r.get("code"), r.get("msg")))

st, r = call("/udp-aplt/team/person/update",
             {"personId": tmp_id, "personName": "接口验证员", "personType": 2,
              "status": 2, "capacityFlag": 0, "remark": ""}, T_MGR)
d = r.get("data") or {}
check("TC-PM-019", "编辑整体覆盖：置离场 + 关计产能 + 清备注",
      (200, 2, 0, None, "离场"), (r.get("code"), d.get("status"), d.get("capacityFlag"),
                                  d.get("remark"), d.get("statusDesc")))

st, r = call("/udp-aplt/team/person/update",
             {"personId": "404404404", "personName": "不存在", "personType": 1,
              "status": 1, "capacityFlag": 1}, T_MGR)
check("TC-PM-020", "编辑不存在人员返回 1005", (1005, "人员不存在，请刷新"), (r.get("code"), r.get("msg")))

# ---------- 并发同名 ----------
import threading
conc = []


def create_conc():
    _, rr = call("/udp-aplt/team/person/create", {"personName": "并发同名", "personType": 1}, T_MGR)
    conc.append(rr.get("code"))


ts = [threading.Thread(target=create_conc) for _ in range(2)]
[t.start() for t in ts]
[t.join() for t in ts]
check("TC-PM-029", "并发同名：一成一败", ("one_ok", True),
      ("one_ok" if sorted(conc) == [200, 1004] else str(sorted(conc)), True))

# ---------- 删除 ----------
st, r = call("/udp-aplt/team/person/delete", {"personId": tmp_id}, T_MGR)
check("TC-PM-031", "删除无关联人员返回 200", 200, r.get("code"))

st, r = call("/udp-aplt/team/person/delete", {"personId": tmp_id}, T_MGR)
check("TC-PM-022", "重复删除幂等返回 200", 200, r.get("code"))

st, r = call("/udp-aplt/team/person/list", {"keyword": "接口验证员"}, T_MGR)
check("TC-PM-031b", "删除后列表查不到该人", 0, (r.get("data") or {}).get("total"))

st, r = call("/udp-aplt/team/person/delete", {"personId": "1900000000000000001"}, T_MGR)
check("TC-PM-030", "删除张伟（有任务）应返回 1006",
      (1006, "该人员存在关联任务，不可删除，请置为「离场」"), (r.get("code"), r.get("msg")))

# 若 1006 未生效（占位实现），张伟会被真的删掉，这里立即补回，保证后续用例与基线不受影响
if (r.get("code") == 200):
    _sql = ("INSERT IGNORE INTO team_person (id, person_name, person_type, status, capacity_flag, remark,"
            " created_at, updated_at, created_by, updated_by) VALUES"
            " ('1900000000000000001','张伟',1,1,1,'默认负责人，需关联 ≥1 个任务（删除应被拒 1006）',"
            "'2026-01-05 09:00:00','2026-01-05 09:00:00','system','system')")
    import subprocess, os
    env = dict(os.environ, MYSQL_PWD="123456", PATH="D:/MySQL/mysql-8.0.33-winx64/bin;" + os.environ.get("PATH", ""))
    subprocess.run(["mysql", "-u", "root", "team_capacity", "-e", _sql], env=env, check=False)
    print("[注意] TC-PM-030 未拦住删除，已自动补回张伟种子行（L-04 占位实现所致）")

# ---------- 清理并发用例残留 ----------
st, r = call("/udp-aplt/team/person/list", {"keyword": "并发同名"}, T_MGR)
for row in (r.get("data") or {}).get("list", []):
    call("/udp-aplt/team/person/delete", {"personId": row["personId"]}, T_MGR)

st, r = call("/udp-aplt/team/person/stats", {}, T_MGR)
d = r.get("data") or {}
check("CLEANUP", "用例执行后统计回到基线 5/4/8",
      (5, 4, 8), (d.get("activeOwnCount"), d.get("activeOutsourceCount"), d.get("capacityCount")))

# ---------- 输出 ----------
w = max(len(x[1]) for x in results)
print("%-12s %-*s %-8s %s" % ("用例", w, "场景", "结果", "实际值"))
print("-" * (w + 46))
fails = 0
for cid, desc, exp, act, status, extra in results:
    if status == "FAIL":
        fails += 1
    print("%-12s %-*s %-8s %s %s" % (cid, w, desc, status, act, extra))
print("-" * (w + 46))
print("总计 %d 条，通过 %d 条，失败 %d 条" % (len(results), len(results) - fails, fails))
