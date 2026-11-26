#!/usr/bin/env python3
"""Frontend static & contract validation suite for RepoLens."""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
FRONTEND = ROOT / "frontend"
BACKEND_CONTROLLERS = ROOT / "backend/src/main/java/com/repolens/controller"


def check_html_and_routes():
    html = (FRONTEND / "index.html").read_text(encoding="utf-8")
    app_js = (FRONTEND / "js/app.js").read_text(encoding="utf-8")

    # Verify all sidebar nav routes are routed in app.js
    nav_routes = re.findall(r'data-route="([^"]+)"', html)
    expected = [
        "overview", "repositories", "contributors", "issues",
        "pull-requests", "commits", "releases", "dependencies", "analytics", "settings"
    ]
    assert nav_routes == expected, f"Sidebar routes mismatch: {nav_routes}"
    for r in nav_routes:
        assert f"'{r}'" in app_js or f'"{r}"' in app_js, f"Route {r} not handled in app.js"

    # Verify shell element IDs referenced in app.js and notifications.js exist in index.html
    html_ids = set(re.findall(r'id="([^"]+)"', html))
    for js_file in ["app.js", "notifications.js"]:
        txt = (FRONTEND / "js" / js_file).read_text(encoding="utf-8")
        # Check top-level shell IDs explicitly
        for eid in re.findall(r"getElementById\('([^']+)'\)", txt):
            if eid in {"main-content", "auth-gate", "app-shell", "sidebar", "page-title",
                       "topbar-avatar", "topbar-username", "notifications-btn", "notifications-badge",
                       "notifications-popover", "user-menu-btn", "user-menu-popover",
                       "topbar-sync-btn", "global-search-form", "global-search-input"}:
                assert eid in html_ids, f"Missing ID #{eid} in index.html"


def check_css_variables():
    styles = (FRONTEND / "css/styles.css").read_text(encoding="utf-8")
    components = (FRONTEND / "css/components.css").read_text(encoding="utf-8")
    defined = set(re.findall(r"(--[a-z0-9-]+)\s*:", styles))
    used = set(re.findall(r"var\((--[a-z0-9-]+)\)", styles + "\n" + components))
    missing = used - defined
    assert not missing, f"Undefined CSS variables: {missing}"


def check_api_contracts():
    backend_routes = set()
    for ctrl in BACKEND_CONTROLLERS.glob("*.java"):
        txt = ctrl.read_text(encoding="utf-8")
        base_match = re.search(r'@RequestMapping\("([^"]+)"\)', txt)
        base = base_match.group(1) if base_match else ""
        for m in re.finditer(r'@(?:Get|Post|Put|Delete|Patch)Mapping(?:\("([^"]*)"\))?', txt):
            sub = m.group(1) or ""
            full = (base + sub).rstrip("/") or "/"
            # Normalize path params {id} -> :param
            norm = re.sub(r"\{[^}]+\}", "*", full)
            backend_routes.add(norm)

    for js in (FRONTEND / "js").glob("*.js"):
        txt = js.read_text(encoding="utf-8")
        assert "localStorage" not in txt, f"localStorage must not be used in {js.name}"
        for m in re.finditer(r"['\"`](/api/[a-zA-Z0-9_/${}.-]+)", txt):
            raw = m.group(1).split("?")[0].rstrip("/")
            norm = re.sub(r"\$\{[^}]+\}", "*", raw)
            assert norm in backend_routes, f"{js.name} calls unknown endpoint {raw} (normalized: {norm})"


if __name__ == "__main__":
    check_html_and_routes()
    check_css_variables()
    check_api_contracts()
    print("Frontend validation passed: routes, DOM IDs, CSS tokens, and API contracts all verified.")
