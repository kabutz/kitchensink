#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Remote-browser checks for REQ-0001 responsive and visual acceptance."""

import os
import re
import unittest
from pathlib import Path
from urllib.parse import urlparse

from playwright.sync_api import sync_playwright


BROWSER_ENDPOINT = os.environ.get("KITCHENSINK_BROWSER_WS", "ws://kitchensink-browser:3000/")
APP_URL = os.environ.get("KITCHENSINK_UI_URL", "http://ui:8081").rstrip("/")
TESTED_SHA = os.environ.get("KITCHENSINK_TESTED_SHA", "unrecorded")[:7]
ROOT_DIR = Path(__file__).resolve().parents[4]
SCREENSHOT_DIR = Path(os.environ.get("KITCHENSINK_SCREENSHOT_DIR", ROOT_DIR / "docs" / "screenshots"))

ROUTES = (
    "/",
    "/about",
    "/accounting",
    "/accounting/reports",
    "/assets",
    "/attachments",
    "/audit",
    "/catalog",
    "/crm/accounts",
    "/dashboard",
    "/entities/search",
    "/fulfillment",
    "/inventory",
    "/notifications",
    "/payables",
    "/personas/search",
    "/pricing",
    "/procurement",
    "/projects",
    "/quotations",
    "/receivables",
    "/risk",
    "/sales",
    "/storefront",
    "/subscriptions",
    "/treasury",
    "/ui-gallery",
    "/workforce",
)
MODULE_LISTS = {
    "crm": "/crm/accounts",
    "catalog": "/catalog",
    "pricing": "/pricing",
    "quotations": "/quotations",
    "sales": "/sales",
    "storefront": "/storefront",
    "subscriptions": "/subscriptions",
    "inventory": "/inventory",
    "procurement": "/procurement",
    "fulfillment": "/fulfillment",
    "accounting": "/accounting",
    "receivables": "/receivables",
    "payables": "/payables",
    "treasury": "/treasury",
    "assets": "/assets",
    "workforce": "/workforce",
    "projects": "/projects",
    "risk": "/risk",
}
VIEWPORT_WIDTHS = (360, 768, 1024, 1440, 1920)
ZOOM_EQUIVALENT_VIEWPORT = {"width": 720, "height": 900}


def page_measurements(page):
    return page.evaluate(
        """() => ({
          viewport: document.documentElement.clientWidth,
          document: document.documentElement.scrollWidth,
          body: document.body ? document.body.scrollWidth : 0,
          dpr: window.devicePixelRatio,
          title: document.title,
          heading: document.querySelector('main h1')?.innerText.trim() ||
            document.querySelector('h1')?.innerText.trim() || '',
          overflowers: [...document.querySelectorAll('body *')].filter(element => {
            const rect = element.getBoundingClientRect();
            return rect.width > 0 && rect.right > document.documentElement.clientWidth + 1 &&
              !element.closest('.table-responsive');
          }).slice(0, 5).map(element => {
            const rect = element.getBoundingClientRect();
            return `${element.tagName.toLowerCase()}${element.id ? '#' + element.id : ''}` +
              `${element.className && typeof element.className === 'string' ? '.' + element.className.trim().replace(/\\s+/g, '.') : ''}` +
              ` right=${Math.round(rect.right)} width=${Math.round(rect.width)}`;
          })
        })"""
    )


def detail_link(page, base_path):
    links = []
    for selector in ("main tbody a[href]", "main article a[href]"):
        links.extend(
            page.locator(selector).evaluate_all(
                "elements => elements.map(link => ({href: link.href, text: link.innerText.trim()}))"
            )
        )
    origin = urlparse(APP_URL).netloc
    base = base_path.rstrip("/")
    for link in links:
        target = urlparse(link["href"])
        if target.netloc != origin or not target.path.startswith(base + "/"):
            continue
        if target.query and not re.search(r"(?:^|&)id=\d+(?:&|$)", target.query):
            continue
        if re.search(r"/(?:new|create|edit|reports|search)(?:/|$)", target.path):
            continue
        return target.path + ("?" + target.query if target.query else "")
    return None


def switch_to_demo_entity(page):
    page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
    entity_select = page.locator("#ks-entity-choice")
    demo_entity = next(
        (
            option.get_attribute("value")
            for option in entity_select.locator("option").all()
            if option.text_content().startswith("DEMO-MFG")
        ),
        None,
    )
    if demo_entity is None:
        raise AssertionError("Load the SMALL demo fixture before the browser acceptance check")
    page.locator(".ks-topbar-start .ks-context-menu summary").click()
    entity_select.select_option(value=demo_entity)
    with page.expect_navigation(wait_until="networkidle"):
        page.get_by_role("button", name="Switch entity").click()


def visible_tab_stops(page):
    return page.evaluate(
        """() => {
          const selector = 'a[href], area[href], button, input, select, textarea, ' +
            '[tabindex], [contenteditable="true"]';
          const controls = [...document.querySelectorAll(selector)].filter(element => {
            const style = getComputedStyle(element);
            return element.tabIndex >= 0 && !element.disabled &&
              element.type !== 'hidden' && !element.closest('[aria-hidden="true"]') &&
              !element.closest('details:not([open])') &&
              style.display !== 'none' && style.visibility !== 'hidden' &&
              element.getClientRects().length > 0;
          });
          controls.forEach((element, index) => {
            element.dataset.ksQaTabStop = String(index);
          });
          return controls.map(element => ({
            index: Number(element.dataset.ksQaTabStop),
            label: element.getAttribute('aria-label') || element.innerText.trim() ||
              element.getAttribute('name') || element.tagName.toLowerCase()
          }));
        }"""
    )


class Req0001BrowserAcceptanceTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.playwright = sync_playwright().start()
        cls.browser = cls.playwright.chromium.connect(BROWSER_ENDPOINT)
        print(f"BROWSER Chromium {cls.browser.version}")
        context = cls.browser.new_context(viewport={"width": 1440, "height": 900})
        page = context.new_page()
        cls.record_routes = {}
        try:
            switch_to_demo_entity(page)
            for module, route in MODULE_LISTS.items():
                page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                candidate = detail_link(page, route)
                if candidate:
                    cls.record_routes[module] = candidate
        finally:
            context.close()
        print(f"DISCOVERED RECORD ROUTES {cls.record_routes}")

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def test_published_routes_at_required_widths_and_capture_references(self):
        SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)
        context = self.browser.new_context(viewport={"width": 1440, "height": 900})
        page = context.new_page()
        errors = []
        checked_routes = []
        record_routes = self.record_routes
        expected_statuses = {"/audit": 403, "/personas/search": 403}
        switch_to_demo_entity(page)

        def check_route(route, screenshot_name=None):
            page.set_viewport_size({"width": 1440, "height": 900})
            response = page.goto(f"{APP_URL}{route}", wait_until="networkidle")
            status = response.status if response else None
            expected_status = expected_statuses.get(route, 200)
            if status != expected_status:
                errors.append(f"{route}: expected HTTP {expected_status}, got {status}")

            initial = page_measurements(page)
            if screenshot_name:
                screenshot_path = SCREENSHOT_DIR / screenshot_name
                page.screenshot(path=str(screenshot_path), animations="disabled")
            else:
                screenshot_path = None

            widths = {}
            for width in VIEWPORT_WIDTHS:
                page.set_viewport_size({"width": width, "height": 900})
                page.evaluate("() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)))")
                measured = page_measurements(page)
                widths[width] = (measured["document"], measured["body"], measured["viewport"])
                if measured["document"] > measured["viewport"] or measured["body"] > measured["viewport"]:
                    slug = route.strip("/").replace("/", "-") or "platform-home"
                    evidence = SCREENSHOT_DIR / f"req0001-65-{slug}-overflow-{width}-{TESTED_SHA}.png"
                    page.screenshot(path=str(evidence), animations="disabled")
                    errors.append(
                        f"{route} at {width}px: document/body/client widths "
                        f"{measured['document']}/{measured['body']}/{measured['viewport']}; "
                        f"overflowing elements: {measured['overflowers']}; screenshot={evidence.name}"
                    )
            checked_routes.append((route, status, initial["heading"], widths, screenshot_path))
            print(f"ROUTE {route} status={status} title={initial['heading']!r} widths={widths}")
            return initial

        try:
            for route in ROUTES:
                slug = route.strip("/").replace("/", "-") or "platform-home"
                check_route(route, f"req0001-65-{slug}-1440-{TESTED_SHA}.png")

            for module, candidate in record_routes.items():
                detail_path = urlparse(candidate).path
                slug = detail_path.strip("/").replace("/", "-")
                check_route(
                    candidate,
                    f"req0001-65-{module}-record-{slug}-1440-{TESTED_SHA}.png",
                )
                print(f"RECORD {module} {candidate}")
            for module in MODULE_LISTS.keys() - record_routes.keys():
                print(f"RECORD {module} unavailable from {MODULE_LISTS[module]}")
        finally:
            context.close()

        zoom_context = self.browser.new_context(
            viewport=ZOOM_EQUIVALENT_VIEWPORT,
            device_scale_factor=2,
        )
        zoom_page = zoom_context.new_page()
        try:
            switch_to_demo_entity(zoom_page)
            for route in (*ROUTES, *record_routes.values()):
                response = zoom_page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                status = response.status if response else None
                expected_status = expected_statuses.get(route, 200)
                measured = page_measurements(zoom_page)
                if status != expected_status:
                    errors.append(f"200%-equivalent {route}: expected HTTP {expected_status}, got {status}")
                if measured["document"] > measured["viewport"] or measured["body"] > measured["viewport"]:
                    errors.append(
                        f"200%-equivalent {route} at 720px DPR {measured['dpr']}: "
                        f"document/body/client widths "
                        f"{measured['document']}/{measured['body']}/{measured['viewport']}"
                    )
            print(
                f"ZOOM-EQUIVALENT routes={len(ROUTES) + len(record_routes)} "
                f"viewport={ZOOM_EQUIVALENT_VIEWPORT['width']}px DPR=2"
            )
        finally:
            zoom_context.close()

        self.assertFalse(errors, "Responsive browser findings:\n" + "\n".join(errors))
        print(
            f"SUMMARY routes={len(checked_routes)} records={len(record_routes)} "
            f"screenshots={len(checked_routes)} tested_sha={TESTED_SHA}"
        )

    def test_keyboard_reaches_visible_controls_and_mobile_navigation(self):
        context = self.browser.new_context(viewport={"width": 1440, "height": 900})
        page = context.new_page()
        errors = []
        routes = [*ROUTES, *self.record_routes.values()]
        try:
            switch_to_demo_entity(page)
            for route in routes:
                page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                stops = visible_tab_stops(page)
                reached = set()
                for _ in range(max(1, len(stops) * 2 + 2)):
                    page.keyboard.press("Tab")
                    index = page.evaluate(
                        "() => document.activeElement?.dataset.ksQaTabStop ?? null"
                    )
                    if index is not None:
                        reached.add(int(index))
                    if len(reached) == len(stops):
                        break
                missing = [stop["label"] for stop in stops if stop["index"] not in reached]
                if missing:
                    errors.append(f"{route}: Tab did not reach {missing}")
                print(f"KEYBOARD {route} visible_tab_stops={len(stops)} reached={len(reached)}")

            page.set_viewport_size({"width": 360, "height": 900})
            page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
            page.keyboard.press("Tab")
            skip_link = page.evaluate(
                "() => ({href: document.activeElement?.getAttribute('href'), "
                "className: document.activeElement?.className})"
            )
            if "skip" not in str(skip_link).lower() and "main" not in str(skip_link.get("href", "")).lower():
                errors.append(f"Mobile dashboard first Tab did not reach the skip link: {skip_link}")

            page.keyboard.press("Tab")
            toggle = page.locator("[data-ks-sidebar-toggle]")
            if not toggle.evaluate("element => element === document.activeElement"):
                errors.append("Mobile dashboard Tab order did not reach the navigation toggle")
            else:
                page.keyboard.press("Enter")
                page.wait_for_function("document.querySelector('.ks-sidebar').classList.contains('show')")
                if toggle.get_attribute("aria-expanded") != "true":
                    errors.append("Enter opened mobile navigation without updating aria-expanded")
                page.keyboard.press("Escape")
                page.wait_for_function("!document.querySelector('.ks-sidebar').classList.contains('show')")
                if toggle.get_attribute("aria-expanded") != "false":
                    errors.append("Escape closed mobile navigation without updating aria-expanded")
                if not toggle.evaluate("element => element === document.activeElement"):
                    errors.append("Escape did not restore focus to the navigation toggle")
            print(f"KEYBOARD mobile_skip_link={skip_link}")
        finally:
            context.close()

        self.assertFalse(errors, "Keyboard browser findings:\n" + "\n".join(errors))


if __name__ == "__main__":
    unittest.main()