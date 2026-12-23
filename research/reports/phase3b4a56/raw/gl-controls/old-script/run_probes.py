import copy, importlib.util, json, pathlib, sys

spec = importlib.util.spec_from_file_location("cmp", "compare_gl_reports.py")
cmp = importlib.util.module_from_spec(spec); spec.loader.exec_module(cmp)
ref = json.load(open("reference-report.json")); cand = json.load(open("candidate-report.json"))

def probe(pid, mutate):
    r = copy.deepcopy(ref); c = copy.deepcopy(cand)
    mutate(r, c)
    result = cmp.compare(r, c)
    out = {"id": pid, "equal": result["equal"], "comparedCount": len(result["compared"]),
           "excluded": result["excludedNondeterministic"], "problems": result["problems"]}
    print(json.dumps(out, ensure_ascii=False))
    pathlib.Path(f"{pid}.json").write_text(json.dumps(out, indent=2, ensure_ascii=False) + "\n")
    return out

probe("G00-direct", lambda r, c: None)
probe("G01-both-empty", lambda r, c: (r.__setitem__("captures", []), c.__setitem__("captures", [])))
probe("G02-both-missing-first", lambda r, c: (r.__setitem__("captures", r["captures"][1:]), c.__setitem__("captures", c["captures"][1:])))
def g03(r, c):
    r["captures"][0]["deterministic"] = False; c["captures"][0]["deterministic"] = False
probe("G03-both-first-nondeterministic", g03)
probe("G04-candidate-reversed", lambda r, c: c.__setitem__("captures", list(reversed(c["captures"]))))
probe("G05-duplicate-first-id", lambda r, c: c["captures"].append(dict(c["captures"][0])))
probe("G06-candidate-first-png-zero", lambda r, c: c["captures"][0].__setitem__("pngSha256", "0" * 64))
probe("G07-candidate-gl-error", lambda r, c: c.__setitem__("glErrors", ["frame=5 error=0x500"]))
