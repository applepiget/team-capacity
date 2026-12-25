# -*- coding: utf-8 -*-
"""M-02 任务与参与人 接口层用例自动执行（真实后端 + 真实 MySQL）

覆盖：列表 / 详情 / 新建 / 编辑 / 删除 / 状态流转 / 人员引用校验销账。
用法：先起后端（8081），再 python tests/api-smoke-task.py
"""
import json
import re
import urllib.error
import urllib.request
from datetime import date

BASE = "http://127.0.0.1:8081"
results = []

TASK_PREFIX = "联调验证任务"


def call(path, body, token=None):
    req = urllib.request.Request(
        BASE + path,
        data=json.dumps(body).encode("utf-8"),
        headers={"Content-Type": "application/json", **({"token": token} if token else {})},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8"))


def check(case_id, desc, expected, actual, extra=""):
    ok = expected == actual
    results.append((case_id, desc, expected, actual, "PASS" if ok else "FAIL", extra))


def code_of(resp):
    return str(resp.get("code"))


def data_of(resp):
    return resp.get("data") or {}


# ---------- 登录 ----------
st, r = call("/udp-aplt/team/auth/login", {"role": "manager"})
mgr = data_of(r).get("token")
st, r = call("/udp-aplt/team/auth/login", {"role": "member", "personId": "1900000000000000008"})
chen = data_of(r).get("token")  # 陈静：只在「接口联调」里，不在「埋点改造」里
st, r = call("/udp-aplt/team/auth/login", {"role": "member", "personId": "1900000000000000007"})
wu = data_of(r).get("token")  # 吴强：数据看板 / 接口联调 / 埋点改造

# ---------- 自愈：清掉上次失败残留的验证任务 ----------
st, r = call("/udp-aplt/team/task/list", {"keyword": TASK_PREFIX, "pageSize": 100}, mgr)
for row in data_of(r).get("list") or []:
    call("/udp-aplt/team/task/delete", {"taskId": row["taskId"]}, mgr)

# ---------- 列表 ----------
st, r = call("/udp-aplt/team/task/list", {}, mgr)
baseline = data_of(r).get("total")
check("TC-TM-040", "任务列表默认分页", ("200", 8), (code_of(r), baseline))

st, r = call("/udp-aplt/team/task/list", {"status": [10]}, mgr)
check("TC-TM-041", "按状态筛选 status=10", ("200", 1), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"keyword": "中心"}, mgr)
check("TC-TM-042", "任务名后模糊（中心命中 2 条）", ("200", 2), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"milestoneMonth": "2026-02"}, mgr)
check("TC-TM-043", "里程碑月份命中三类日期任一", ("200", 3), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"scope": "mine"}, wu)
check("TC-TM-044", "我的任务（吴强 3 条）", ("200", 3), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"scope": "mine"}, mgr)
check("TC-TM-045", "管理者无人员身份，scope=mine 返回空", ("200", 0), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"sortBy": "evilColumn"}, mgr)
check("TC-TM-046", "排序字段白名单", ("1001",), (code_of(r),))

st, r = call("/udp-aplt/team/task/list", {"milestoneMonth": "2026/02"}, mgr)
check("TC-TM-047", "里程碑月份格式非法", ("1001",), (code_of(r),))

st, r = call("/udp-aplt/team/task/list", {"pageSize": 101}, mgr)
check("TC-TM-048", "每页行数上限 100", ("1001",), (code_of(r),))

# ---------- 详情 ----------
st, r = call("/udp-aplt/team/task/detail", {"taskId": "2000000000000000001"}, mgr)
d = data_of(r)
check("TC-TM-030", "详情返回负责人姓名与参与人",
      ("200", "张伟", 2), (code_of(r), d.get("ownerPersonName"), len(d.get("members") or [])))
check("TC-TM-031", "详情状态文案单点生成", ("已交付正式版", "高"),
      (d.get("statusDesc"), d.get("priorityDesc")))

st, r = call("/udp-aplt/team/task/detail", {"taskId": "9999999999999999999"}, mgr)
check("TC-TM-032", "任务不存在返回 1005", ("1005",), (code_of(r),))

# ---------- 新建 ----------
payload = {
    "taskName": "  " + TASK_PREFIX + "  ",
    "description": "接口层用例创建",
    "workload": 4.5,
    "planStartDate": "2026-05-06",
    "planEndDate": "2026-05-20",
    "ftDate": "2026-05-14",
    "releaseDate": "2026-05-18",
    "prodDate": "2026-05-22",
    "priority": 1,
    "members": [
        {"personId": "1900000000000000001", "isOwner": 1},
        {"personId": "1900000000000000002", "isOwner": 0},
    ],
}
st, r = call("/udp-aplt/team/task/create", payload, mgr)
created = data_of(r)
new_id = created.get("taskId")
check("TC-TM-001", "新建任务：名称 trim、初始状态 10、参与人 2 人",
      ("200", TASK_PREFIX, 10, 2, 1),
      (code_of(r), created.get("taskName"), created.get("status"),
       created.get("memberCount"), created.get("version")))

task_no = created.get("taskNo") or ""
check("TC-TM-009", "新建立即生成编号 RW-yyyyMMdd-NNN 且日期段为创建当天",
      (True, True),
      (bool(re.match(r"^RW-\d{8}-\d{3,}$", task_no)),
       task_no[3:11] == date.today().strftime("%Y%m%d")))

st, r = call("/udp-aplt/team/task/list", {}, mgr)
check("TC-TM-002", "新建后总数 +1", ("200", baseline + 1), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/create", payload, mgr)
check("TC-TM-003", "重名任务返回 1004", ("1004",), (code_of(r),))

bad = dict(payload, taskName=TASK_PREFIX + "-工作量", workload=1.3)
st, r = call("/udp-aplt/team/task/create", bad, mgr)
check("TC-TM-004", "工作量非 0.5 步进返回 2001", ("2001",), (code_of(r),))

bad = dict(payload, taskName=TASK_PREFIX + "-零负责人",
           members=[{"personId": "1900000000000000001", "isOwner": 0}])
st, r = call("/udp-aplt/team/task/create", bad, mgr)
check("TC-TM-005", "负责人 0 个返回 2002", ("2002",), (code_of(r),))

bad = dict(payload, taskName=TASK_PREFIX + "-两负责人",
           members=[{"personId": "1900000000000000001", "isOwner": 1},
                    {"personId": "1900000000000000002", "isOwner": 1}])
st, r = call("/udp-aplt/team/task/create", bad, mgr)
check("TC-TM-006", "负责人 2 个返回 2002", ("2002",), (code_of(r),))

bad = dict(payload, taskName=TASK_PREFIX + "-日期倒挂", prodDate="2026-05-01")
st, r = call("/udp-aplt/team/task/create", bad, mgr)
check("TC-TM-007", "里程碑日期倒挂返回 2001", ("2001",), (code_of(r),))

bad = dict(payload, taskName=TASK_PREFIX + "-离场人员",
           members=[{"personId": "1900000000000000004", "isOwner": 1}])
st, r = call("/udp-aplt/team/task/create", bad, mgr)
check("TC-TM-008", "新增离场人员返回 2002", ("2002",), (code_of(r),))

# ---------- 编辑 ----------
upd = dict(payload, taskId=new_id, version=999, taskName=TASK_PREFIX)
st, r = call("/udp-aplt/team/task/update", upd, mgr)
check("TC-TM-010", "版本号落后返回 2006", ("2006",), (code_of(r),))

upd = dict(payload, taskId=new_id, version=1, taskName=TASK_PREFIX + "-改",
           workload=6.0,
           members=[{"personId": "1900000000000000001", "isOwner": 0},
                    {"personId": "1900000000000000003", "isOwner": 1}])
st, r = call("/udp-aplt/team/task/update", upd, mgr)
d = data_of(r)
check("TC-TM-011", "编辑成功：版本自增、负责人与人数同步",
      ("200", 2, 2, "王芳", 6.0),
      (code_of(r), d.get("version"), d.get("memberCount"),
       d.get("ownerPersonName"), d.get("workload")))
check("TC-TM-012", "编辑不改变状态", (10,), (d.get("status"),))

st, r = call("/udp-aplt/team/task/update", upd, mgr)
check("TC-TM-013", "同版本重复提交返回 2006", ("2006",), (code_of(r),))

# ---------- 状态流转 ----------
check("TC-TM-014", "编辑不改任务编号", (task_no,), (d.get("taskNo"),))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "START"}, mgr)
check("TC-TM-015", "START：10 → 20", ("200", 20, None),
      (code_of(r), data_of(r).get("status"), data_of(r).get("prevStatus")))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "START"}, mgr)
check("TC-TM-016", "重复 START 返回 2001", ("2001",), (code_of(r),))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "GO_LIVE"}, mgr)
check("TC-TM-017", "跳级 GO_LIVE 返回 2001", ("2001",), (code_of(r),))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "FOO"}, mgr)
check("TC-TM-018", "未知事件返回 1001", ("1001",), (code_of(r),))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "PAUSE"}, mgr)
check("TC-TM-019", "PAUSE：20 → 70，prev_status=20", ("200", 70, 20),
      (code_of(r), data_of(r).get("status"), data_of(r).get("prevStatus")))

st, r = call("/udp-aplt/team/task/changeStatus", {"taskId": new_id, "event": "RESUME"}, mgr)
check("TC-TM-020", "RESUME：回到 20 并清空 prev_status", ("200", 20, None),
      (code_of(r), data_of(r).get("status"), data_of(r).get("prevStatus")))

# 成员 R-own 判定：用临时任务验证，绝不动种子（种子的状态回不去）
member_payload = dict(payload, taskName=TASK_PREFIX + "-成员流转",
                      members=[{"personId": "1900000000000000007", "isOwner": 1}])
st, r = call("/udp-aplt/team/task/create", member_payload, mgr)
member_task_id = data_of(r).get("taskId")

# 陈静不是该任务参与人 → 1003
st, r = call("/udp-aplt/team/task/changeStatus",
             {"taskId": member_task_id, "event": "START"}, chen)
check("TC-TM-021", "成员操作非本人任务返回 1003", ("1003",), (code_of(r),))

# 吴强是该任务负责人 → 放行
st, r = call("/udp-aplt/team/task/changeStatus",
             {"taskId": member_task_id, "event": "START"}, wu)
check("TC-TM-022", "成员操作本人任务放行", ("200", 20),
      (code_of(r), data_of(r).get("status")))

# 成员尝试仅管理者可执行的事件 → 1003
st, r = call("/udp-aplt/team/task/changeStatus",
             {"taskId": member_task_id, "event": "CANCEL"}, wu)
check("TC-TM-023", "成员执行管理者专属事件返回 1003", ("1003",), (code_of(r),))

# ---------- 删除 ----------
st, r = call("/udp-aplt/team/task/delete", {"taskId": member_task_id}, mgr)
check("TC-TM-024", "删除临时成员任务", ("200",), (code_of(r),))

st, r = call("/udp-aplt/team/task/delete", {"taskId": new_id}, mgr)
check("TC-TM-025", "删除任务", ("200",), (code_of(r),))

st, r = call("/udp-aplt/team/task/detail", {"taskId": new_id}, mgr)
check("TC-TM-026", "删除后详情返回 1005", ("1005",), (code_of(r),))

st, r = call("/udp-aplt/team/task/delete", {"taskId": new_id}, mgr)
check("TC-TM-027", "重复删除幂等返回 200", ("200",), (code_of(r),))

st, r = call("/udp-aplt/team/task/list", {}, mgr)
check("TC-TM-028", "删除后总数回到基线", ("200", baseline), (code_of(r), data_of(r).get("total")))

st, r = call("/udp-aplt/team/task/list", {"keyword": task_no}, mgr)
check("TC-TM-029", "删除后按编号搜索无结果", ("200", 0), (code_of(r), data_of(r).get("total")))

# ---------- M-01 销账：人员引用校验 ----------
st, r = call("/udp-aplt/team/person/delete", {"personId": "1900000000000000001"}, mgr)
check("TC-PM-030", "删除有任务的人员被拦截 1006", ("1006",), (code_of(r),))

st, r = call("/udp-aplt/team/person/create",
             {"personName": "临时校验员", "personType": 1}, mgr)
tmp_person = data_of(r).get("personId")
st, r = call("/udp-aplt/team/person/delete", {"personId": tmp_person}, mgr)
check("TC-PM-031", "删除无任务的人员成功", ("200",), (code_of(r),))

# ---------- 汇总 ----------
print("=" * 96)
for case_id, desc, expected, actual, status, extra in results:
    print("%-6s %-4s %-42s 期望=%s 实际=%s" % (case_id, status, desc, expected, actual))
print("=" * 96)
total = len(results)
failed = len([r for r in results if r[4] == "FAIL"])
print("用例 %d 条，通过 %d 条，失败 %d 条" % (total, total - failed, failed))
