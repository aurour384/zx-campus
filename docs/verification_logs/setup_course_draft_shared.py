# -*- coding: utf-8 -*-
"""在共用环境（192.168.43.12:8080）准备甲07 联调用的 COURSE_OUTLINE_DRAFT@v1 技能与 COURSE_DRAFT 编排并发布。
可重复执行（已存在则复用）。用法：python setup_course_draft_shared.py
"""
import io
import sys

sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding="utf-8", errors="replace")
sys.path.insert(0, r"D:\xcclaude\tools\joint3")
from client import Client, short

c = Client("admin")
st, me, _ = c.login("admin")
print("shared admin login", st)
st, skills, _ = c.request("GET", "/api/v1/insight/ai-skills")
existing = [s for s in skills if isinstance(s, dict) and s.get("skillCode") == "COURSE_OUTLINE_DRAFT"] if isinstance(skills, list) else []
print("existing COURSE_OUTLINE_DRAFT skills:", [(s.get("id"), [v.get("version") for v in (s.get("versions") or [])]) for s in existing])
if existing:
    sid = existing[0].get("id")
else:
    st, sk, _ = c.request("POST", "/api/v1/insight/ai-skills", payload={
        "agentCode": "AG-COURSE", "agentName": "课程草案助手", "skillCode": "COURSE_OUTLINE_DRAFT",
        "name": "课程草案生成", "purpose": "甲07 课程草案生成（丙05 编排调用）",
        "allowedMaterials": "课程名称与 topicHints", "returnTarget": "academic_course_outline_item"})
    sid = sk.get("id") if isinstance(sk, dict) else None
    print("create skill", st, sid, short(sk, 180))
st, det, _ = c.request("GET", f"/api/v1/insight/ai-skills/{sid}")
v1 = [v for v in (det.get("versions") or []) if v.get("version") == "v1"]
if not v1:
    st, b, _ = c.request("POST", f"/api/v1/insight/ai-skills/{sid}/versions", payload={"version": "v1", "configText": "按约定输出 {\"items\":[{level,name,parentIndex,sortOrder}]} JSON"})
    print("add version v1", st)
    st, det, _ = c.request("GET", f"/api/v1/insight/ai-skills/{sid}")
    v1 = [v for v in (det.get("versions") or []) if v.get("version") == "v1"]
vstatus = v1[0].get("status") if v1 else None
print("version v1 status:", vstatus)
if vstatus in ("DRAFT", "TEST_FAILED"):
    st, t, _ = c.request("POST", f"/api/v1/insight/ai-skills/{sid}/versions/v1/test", payload={"operator": "tester-01"})
    print("test v1", st, t.get("status") if isinstance(t, dict) else t, "simulated=", t.get("simulated") if isinstance(t, dict) else None)

st, wfs, _ = c.request("GET", "/api/v1/insight/ai-workflows")
wex = [w for w in wfs if isinstance(w, dict) and w.get("workflowCode") == "COURSE_DRAFT"] if isinstance(wfs, list) else []
print("existing COURSE_DRAFT workflows:", [(w.get("id"), w.get("status")) for w in wex])
if wex:
    wid = wex[0].get("id")
    st, det, _ = c.request("GET", f"/api/v1/insight/ai-workflows/{wid}")
    wstatus = det.get("status") if isinstance(det, dict) else None
else:
    st, wf, _ = c.request("POST", "/api/v1/insight/ai-workflows", payload={
        "workflowCode": "COURSE_DRAFT", "name": "课程草案生成", "purpose": "甲07 课程草案生成（甲侧调用）", "scene": "课程大纲草案"})
    wid = wf.get("id") if isinstance(wf, dict) else None
    wstatus = wf.get("status") if isinstance(wf, dict) else None
    print("create workflow", st, wid, wstatus)
if wid and wstatus == "DRAFT":
    st, b, _ = c.request("PUT", f"/api/v1/insight/ai-workflows/{wid}/steps", payload={"steps": [{
        "stepOrder": 1, "skillCode": "COURSE_OUTLINE_DRAFT", "skillVersion": "v1",
        "inputSource": "v1", "outputTarget": "academic_course_outline_item"}]})
    print("save steps", st)
    st, v, _ = c.request("POST", f"/api/v1/insight/ai-workflows/{wid}/verify", payload={"operator": "tester-01"})
    print("verify", st, (v.get("workflow") or {}).get("status") if isinstance(v, dict) else v)
    st, p, _ = c.request("POST", f"/api/v1/insight/ai-workflows/{wid}/publish", payload={"operator": "publisher-02"})
    print("publish", st, p.get("status") if isinstance(p, dict) else p)
st, det, _ = c.request("GET", f"/api/v1/insight/ai-workflows/{wid}")
print("FINAL workflowId=", wid, "workflowCode=", det.get("workflowCode") if isinstance(det, dict) else None, "status=", det.get("status") if isinstance(det, dict) else None)
print("steps:", [(s.get("stepOrder"), s.get("skillCode"), s.get("skillVersion"), s.get("inputSource"), s.get("outputTarget")) for s in (det.get("steps") or [])] if isinstance(det, dict) else None)
