#!/usr/bin/env python3
"""
Layout drift canary for costcogoldinventory.com.
Validates every primary CSS selector in config/parser-config.json against live pages,
verifies semantic fallback extraction still succeeds, and suggests candidate selectors
if the website updates its HTML layout.
"""

from __future__ import annotations

import json
import re
import sys
import urllib.request
from pathlib import Path
from typing import Any

from bs4 import BeautifulSoup

CONFIG_PATH = Path(__file__).resolve().parent.parent / "config" / "parser-config.json"


def fetch_html(url: str) -> str:
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": (
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) "
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
            ),
            "Accept-Language": "en-US,en;q=0.9",
        },
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        if resp.status != 200:
            raise RuntimeError(f"HTTP {resp.status} for {url}")
        return resp.read().decode("utf-8", errors="ignore")


def describe_element_selector(el) -> str:
    if el is None:
        return "(none)"
    classes = el.get("class") or []
    cls_part = "." + ".".join(classes[:2]) if classes else ""
    id_part = f"#{el['id']}" if el.get("id") else ""
    return f"{el.name}{id_part}{cls_part}"


def check_surface(
    name: str,
    soup: BeautifulSoup,
    checks: list[tuple[str, str, int]],
) -> list[dict[str, Any]]:
    issues = []
    for field, selector, min_count in checks:
        matches = soup.select(selector)
        if len(matches) < min_count:
            issues.append(
                {
                    "surface": name,
                    "field": field,
                    "selector": selector,
                    "expected_min": min_count,
                    "actual_count": len(matches),
                }
            )
    return issues


def main() -> int:
    cfg = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
    base = cfg["baseUrl"].rstrip("/")
    wh_path = cfg["warehousesPath"]
    online_path = cfg["onlinePath"]

    drift_issues: list[dict[str, Any]] = []
    suggestions: list[str] = []
    stats: dict[str, Any] = {}

    # 1. Warehouse inventory hub
    wh_html = fetch_html(f"{base}{wh_path}")
    wh_soup = BeautifulSoup(wh_html, "html.parser")
    wl = cfg["warehouseList"]
    drift_issues.extend(
        check_surface(
            "warehouseList",
            wh_soup,
            [
                ("storeCard", wl["storeCard"], 1),
                ("sectionHeading", wl["sectionHeading"], 1),
                ("eyebrow", wl["eyebrow"], 1),
                ("storeName", wl["storeName"], 1),
                ("statusText", wl["statusText"], 1),
            ],
        )
    )

    semantic_wh_links = [
        a
        for a in wh_soup.select("a[href*='/warehouse-inventory/']")
        if re.search(r"/warehouse-inventory/\d+-[a-z0-9-]+", a.get("href", ""), re.I)
    ]
    stats["warehouse_primary_cards"] = len(wh_soup.select(wl["storeCard"]))
    stats["warehouse_semantic_links"] = len(semantic_wh_links)

    if stats["warehouse_primary_cards"] == 0 and semantic_wh_links:
        suggestions.append(
            f"- `warehouseList.storeCard`: candidate `{describe_element_selector(semantic_wh_links[0])}`"
        )

    # 2. Sample warehouse detail page
    sample_wh_href = (
        wh_soup.select(wl["storeCard"])[0]["href"]
        if wh_soup.select(wl["storeCard"])
        else (semantic_wh_links[0]["href"] if semantic_wh_links else "/warehouse-inventory/736-chandler-az")
    )
    sample_wh_url = sample_wh_href if sample_wh_href.startswith("http") else f"{base}{sample_wh_href}"
    wh_detail_html = fetch_html(sample_wh_url)
    wh_detail_soup = BeautifulSoup(wh_detail_html, "html.parser")
    wd = cfg["warehouseDetail"]
    drift_issues.extend(
        check_surface(
            "warehouseDetail",
            wh_detail_soup,
            [
                ("identityContainer", wd["identityContainer"], 1),
                ("nameHeading", wd["nameHeading"], 1),
                ("freshnessContainer", wd["freshnessContainer"], 1),
                ("metalSummaryCard", wd["metalSummaryCard"], 1),
                ("goldSection", wd["goldSection"], 1),
            ],
        )
    )
    stats["warehouse_detail_url"] = sample_wh_url
    stats["warehouse_detail_semantic_address"] = bool(wh_detail_soup.select_one("address"))

    # 3. Online inventory hub
    online_html = fetch_html(f"{base}{online_path}")
    online_soup = BeautifulSoup(online_html, "html.parser")
    oi = cfg["onlineInventory"]
    drift_issues.extend(
        check_surface(
            "onlineInventory",
            online_soup,
            [
                ("spotContainer", oi["spotContainer"], 1),
                ("inStockSection", oi["inStockSection"], 1),
                ("outOfStockSection", oi["outOfStockSection"], 1),
                ("outOfStockRow", f"{oi['outOfStockSection']} {oi['outOfStockRow']}", 1),
            ],
        )
    )
    semantic_prod_links = [
        a
        for a in online_soup.select("a[href*='/online-inventory/']")
        if re.search(r"/online-inventory/\d+", a.get("href", ""))
    ]
    stats["online_in_stock_cards"] = len(online_soup.select(f"{oi['inStockSection']} {oi['inStockCard']}"))
    stats["online_semantic_links"] = len(semantic_prod_links)

    if stats["online_in_stock_cards"] == 0 and semantic_prod_links:
        suggestions.append(
            f"- `onlineInventory.inStockCard`: candidate `{describe_element_selector(semantic_prod_links[0])}`"
        )

    # 4. Sample online product detail page
    sample_prod_href = (
        semantic_prod_links[0]["href"] if semantic_prod_links else "/online-inventory/1943308"
    )
    sample_prod_url = sample_prod_href if sample_prod_href.startswith("http") else f"{base}{sample_prod_href}"
    prod_html = fetch_html(sample_prod_url)
    prod_soup = BeautifulSoup(prod_html, "html.parser")
    pd = cfg["productDetail"]
    drift_issues.extend(
        check_surface(
            "productDetail",
            prod_soup,
            [
                ("heroSection", pd["heroSection"], 1),
                ("productName", pd["productName"], 1),
                ("mainPrice", pd["mainPrice"], 1),
                ("stockStatus", pd["stockStatus"], 1),
            ],
        )
    )
    stats["product_detail_url"] = sample_prod_url
    stats["product_detail_semantic_costco_link"] = bool(prod_soup.select_one("a[href*='costco.com']"))

    semantic_ok = (
        stats["warehouse_semantic_links"] > 0
        and stats["warehouse_detail_semantic_address"]
        and stats["online_semantic_links"] > 0
        and stats["product_detail_semantic_costco_link"]
    )

    report = {
        "healthy": len(drift_issues) == 0,
        "semanticFallbackHealthy": semantic_ok,
        "driftCount": len(drift_issues),
        "issues": drift_issues,
        "suggestions": suggestions,
        "stats": stats,
    }
    print(json.dumps(report, indent=2))

    md_lines = [
        "## Costco Gold Inventory Layout Monitor Report",
        "",
        f"- **Primary selectors healthy:** {'Yes' if report['healthy'] else 'No (' + str(len(drift_issues)) + ' broken)'}",
        f"- **On-device semantic auto-adaptation healthy:** {'Yes — app keeps working automatically' if semantic_ok else 'Degraded — immediate config update recommended'}",
        f"- **Warehouses detected:** {stats['warehouse_primary_cards']} primary / {stats['warehouse_semantic_links']} semantic",
        f"- **Online items detected:** {stats['online_in_stock_cards']} primary in-stock / {stats['online_semantic_links']} semantic links",
        "",
    ]
    if drift_issues:
        md_lines.append("### Broken Selectors")
        for item in drift_issues:
            md_lines.append(
                f"- `{item['surface']}.{item['field']}` (`{item['selector']}`) — expected ≥{item['expected_min']}, found {item['actual_count']}"
            )
        md_lines.append("")
    if suggestions:
        md_lines.append("### Candidate Replacement Selectors")
        md_lines.extend(suggestions)
        md_lines.append("")
        md_lines.append(
            "Update `config/parser-config.json` on `main` to push an instant OTA selector fix to all installed Android apps without releasing a new APK."
        )

    Path("/tmp/layout-report.md").write_text("\n".join(md_lines), encoding="utf-8")
    return 0 if report["healthy"] else 1


if __name__ == "__main__":
    sys.exit(main())
