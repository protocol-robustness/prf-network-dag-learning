#!/usr/bin/env python3
"""Drive the OW-01 Clerk notebook selector in a headless browser.

Start the notebook first (valid state), then:
  python3 scripts/ow01_notebook_browser_check.py http://localhost:7799 [chrome-headless-shell]

Checks that the selector renders, that Alice plus Carol at revised funding and
reader cutoff T3 shows individual excess 14, committed shortfall 20 and a
missing objection, that a different funding is labelled hypothetical, and that
the page raised no console error. Exit 0 only if all hold."""
import glob, sys
from playwright.sync_api import sync_playwright

url = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:7799"
exe = sys.argv[2] if len(sys.argv) > 2 else (glob.glob("~/.cache/ms-playwright/chromium_headless_shell-*/*/chrome-headless-shell".replace("~", __import__("os").path.expanduser("~"))) or [None])[0]
with sync_playwright() as p:
    b = p.chromium.launch(executable_path=exe) if exe else p.chromium.launch()
    pg = b.new_page(); errs = []
    pg.on("console", lambda m: errs.append(m.text[:120]) if m.type == "error" else None)
    pg.goto(url, wait_until="networkidle", timeout=60000)
    pg.wait_for_selector("#ow-selector", timeout=30000)
    opts = pg.eval_on_selector_all("#ow-sel option", "els=>els.map(e=>e.textContent)")
    pick = lambda s: str([i for i, o in enumerate(opts) if o == s][0])
    pg.select_option("#ow-sel", pick("pa+pc @ 50")); pg.select_option("#ow-cut", "2"); pg.wait_for_timeout(500)
    rev = pg.inner_text("#ow-out"); rev_basis = pg.inner_text("#ow-basis")
    pg.select_option("#ow-sel", pick("pa+pc @ 70")); pg.wait_for_timeout(500)
    hyp_basis = pg.inner_text("#ow-basis")
    ok = (":individual-excess 14" in rev and ":committed-shortfall 20" in rev and ":objection :missing" in rev
          and "Receipts: recorded" in rev_basis and "Receipts: hypothetical" in hyp_basis and not errs)
    print(rev, rev_basis, hyp_basis, errs, "OK" if ok else "FAIL", sep="\n")
    b.close()
sys.exit(0 if ok else 1)
