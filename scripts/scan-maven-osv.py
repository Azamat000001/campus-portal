"""Scan resolved Maven dependencies via OSV using only public coordinates."""

import json
import re
import sys
import urllib.request
from pathlib import Path


def scan(dependency_list):
    coordinates = sorted(set(re.findall(
        r"^\s+([^:\s]+):([^:\s]+):[^:\s]+:(?:[^:\s]+:)?([^:\s]+):"
        r"(compile|runtime|test|provided|system)\s",
        dependency_list, re.MULTILINE,
    )))
    if not coordinates:
        raise ValueError("No resolved dependencies found")
    queries = [
        {"package": {"ecosystem": "Maven", "name": f"{group}:{artifact}"}, "version": version}
        for group, artifact, version, _ in coordinates
    ]
    request = urllib.request.Request(
        "https://api.osv.dev/v1/querybatch",
        data=json.dumps({"queries": queries}).encode(),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(request, timeout=60) as response:
        results = json.load(response)["results"]
    if len(results) != len(coordinates):
        raise ValueError("Incomplete OSV response")
    return {
        "scanned": len(coordinates),
        "findings": [
            [f"{group}:{artifact}", version, scope, sorted(entry["id"] for entry in result["vulns"])]
            for (group, artifact, version, scope), result in zip(coordinates, results)
            if result.get("vulns")
        ],
    }


if __name__ == "__main__":
    result = scan(Path(sys.argv[1]).read_text(encoding="utf-8-sig"))
    print(json.dumps(result, indent=2))
    sys.exit(1 if result["findings"] else 0)
