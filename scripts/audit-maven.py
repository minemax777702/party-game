"""Check the resolved Android runtime dependency graph against OSV."""
import json
import sys
import urllib.request
from pathlib import Path


def main():
    coordinates = Path(sys.argv[1]).read_text().splitlines()
    if not coordinates:
        raise RuntimeError("Empty dependency graph")
    queries = []
    for coordinate in coordinates:
        group, module, version = coordinate.split(":", 2)
        queries.append({"package": {"ecosystem": "Maven", "name": f"{group}:{module}"}, "version": version})

    findings = 0
    for start in range(0, len(queries), 100):
        batch = queries[start:start + 100]
        request = urllib.request.Request(
            "https://api.osv.dev/v1/querybatch",
            data=json.dumps({"queries": batch}).encode(),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(request, timeout=60) as response:
            results = json.load(response)["results"]
        if len(results) != len(batch):
            raise RuntimeError("Incomplete OSV response")
        for coordinate, result in zip(coordinates[start:start + len(batch)], results):
            for vulnerability in result.get("vulns", []):
                print(f"{coordinate}: {vulnerability['id']}")
                findings += 1
    print(f"Checked {len(coordinates)} Maven dependencies; {findings} findings")
    return int(findings > 0)


if __name__ == "__main__":
    sys.exit(main())
