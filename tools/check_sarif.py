"""Block CodeQL errors and high or critical alerts without printing source snippets."""
import json
import sys
from pathlib import Path


def validate(directory):
    scanned = 0
    alerts = set()
    for path in Path(directory).rglob("*.sarif"):
        for run in json.loads(path.read_text(encoding="utf8"))["runs"]:
            tool = run["tool"]
            rules = {rule["id"]: rule for part in [tool["driver"], *tool.get("extensions", [])]
                     for rule in part.get("rules", [])}
            if not rules:
                raise SystemExit("Missing CodeQL rule metadata")
            scanned += 1
            for result in run["results"]:
                rule = rules[result["ruleId"]]
                properties = rule.get("properties", {})
                score = float(properties.get("security-severity", 0))
                level = result.get("level", rule.get("defaultConfiguration", {}).get("level"))
                if level == "error" or score >= 7 or ("security" in properties.get("tags", []) and not score):
                    alerts.add(rule["id"])
    if not scanned or alerts:
        raise SystemExit("Review CodeQL output " + ", ".join(sorted(alerts)))


if __name__ == "__main__":
    validate(sys.argv[1])
