#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Remote-browser checks for the REQ-0001 quote conversion report screens."""

import os
import unittest
from pathlib import Path

from playwright.sync_api import sync_playwright


BROWSER_ENDPOINT = os.environ.get("KITCHENSINK_BROWSER_WS", "ws://kitchensink-browser:3000/")
APP_URL = os.environ.get("KITCHENSINK_UI_URL", "http://ui:8081").rstrip("/")
TESTED_SHA = os.environ.get("KITCHENSINK_TESTED_SHA", "unrecorded")[:8]
ROOT_DIR = Path(__file__).resolve().parents[4]
SCREENSHOT_DIR = Path(os.environ.get(
    "KITCHENSINK_SCREENSHOT_DIR", ROOT_DIR / "erp-app" / "target" / "issue1329-screenshots"))
VIEWPORT_WIDTHS = (360, 768, 1024, 1440, 1920)
REPORT_PATH = "/reporting/quote-conversion"
PRINT_PATH = "/reporting/quote-conversion/print"


def page_measurements(page):
    return page.evaluate(
        """() => ({
          viewport: document.documentElement.clientWidth,
          document: document.documentElement.scrollWidth,
          body: document.body ? document.body.scrollWidth : 0,
          dpr: window.devicePixelRatio,
          overflowers: [...document.querySelectorAll('body *')].filter(element => {
            const rect = element.getBoundingClientRect();
            return rect.width > 0 && rect.right > document.documentElement.clientWidth + 1 &&
              !element.closest('.table-responsive');
          }).slice(0, 5).map(element => {
            const rect = element.getBoundingClientRect();
            return `${element.tagName.toLowerCase()}${element.id ? '#' + element.id : ''}` +
              ` right=${Math.round(rect.right)} width=${Math.round(rect.width)}`;
          })
        })"""
    )


def visible_tab_stops(page):
    return page.evaluate(
        """() => {
          const selector = 'a[href], area[href], button, input, select, textarea, ' +
            '[tabindex], [contenteditable="true"]';
          const controls = [...document.querySelectorAll(selector)].filter(element => {
            const style = getComputedStyle(element);
            return element.tabIndex >= 0 && !element.disabled && element.type !== 'hidden' &&
              !element.closest('[aria-hidden="true"]') && !element.closest('details:not([open])') &&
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


def select_admin_persona(page):
    response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
    if not response or response.status != 200:
        raise AssertionError(f"Dashboard returned {response.status if response else 'no response'}")
    page.locator(".ks-persona-menu summary").click()
    choice = page.locator("#ks-persona-choice")
    admin_value = next(
        (option.get_attribute("value") for option in choice.locator("option").all()
         if "(ADMIN)" in option.text_content()), None)
    if admin_value is None:
        raise AssertionError("No ADMIN persona is available in the local teaching application")
    choice.select_option(value=admin_value)
    with page.expect_navigation(wait_until="networkidle"):
        choice.locator("xpath=ancestor::form").get_by_role("button", name="Switch persona").click()


def keyboard_reachability(page):
    stops = visible_tab_stops(page)
    reached = set()
    for _ in range(max(1, len(stops) * 2 + 2)):
        page.keyboard.press("Tab")
        index = page.evaluate("() => document.activeElement?.dataset.ksQaTabStop ?? null")
        if index is not None:
            reached.add(int(index))
        if len(reached) == len(stops):
            break
    missing = [stop["label"] for stop in stops if stop["index"] not in reached]
    return len(stops), len(reached), missing


class QuoteConversionBrowserTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.playwright = sync_playwright().start()
        cls.browser = cls.playwright.chromium.connect(BROWSER_ENDPOINT)
        print(f"BROWSER Chromium {cls.browser.version}; tested SHA {TESTED_SHA}")

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def test_report_and_print_layout_accessibility(self):
        context = self.browser.new_context(viewport={"width": 1440, "height": 900})
        page = context.new_page()
        page.add_init_script("window.print = () => { window.__ksPrintCalled = true; };")
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        try:
            select_admin_persona(page)
            response = page.goto(f"{APP_URL}{REPORT_PATH}", wait_until="networkidle")
            self.assertEqual(response.status if response else None, 200)
            self.assertEqual(page.locator("h1").inner_text().strip(), "Accepted quote conversion")
            summary = page.locator("section[aria-labelledby='quote-conversion-summary-title']")
            details = page.locator("section[aria-labelledby='quote-conversion-detail-title']")
            self.assertIn("NO_DATA", summary.inner_text())
            self.assertIn("No accepted quotes in this date range.", details.inner_text())
            print_href = page.get_by_role("link", name="Printable view").get_attribute("href")
            self.assertTrue(print_href.startswith(PRINT_PATH))

            for route_name, route in (("report", REPORT_PATH), ("print", print_href)):
                for width in VIEWPORT_WIDTHS:
                    page.set_viewport_size({"width": width, "height": 900})
                    response = page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                    status = response.status if response else None
                    self.assertEqual(status, 200, f"{route} at {width}px returned {status}")
                    measurements = page_measurements(page)
                    print(f"WIDTH {route_name} {width}px: pass")
                    self.assertLessEqual(
                        measurements["document"], measurements["viewport"],
                        f"{route} at {width}px overflowed: {measurements['overflowers']}",
                    )
                    self.assertLessEqual(
                        measurements["body"], measurements["viewport"],
                        f"{route} body at {width}px overflowed: {measurements['overflowers']}",
                    )
                    if width == 768:
                        SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)
                        screenshot = SCREENSHOT_DIR / f"req0001-67-{route_name}-768-{TESTED_SHA}.png"
                        page.screenshot(path=str(screenshot), animations="disabled")

            for route_name, route in (("report", REPORT_PATH), ("print", print_href)):
                for width in (360, 1440):
                    page.set_viewport_size({"width": width, "height": 900})
                    response = page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                    self.assertEqual(response.status if response else None, 200)
                    total, reached, missing = keyboard_reachability(page)
                    print(f"KEYBOARD {route_name} {width}px: {reached}/{total} stops reached")
                    self.assertFalse(missing, f"{route} at {width}px has unreachable stops: {missing}")

            page.get_by_role("button", name="Print").click()
            self.assertTrue(page.evaluate("() => window.__ksPrintCalled === true"))
            for width in VIEWPORT_WIDTHS:
                page.set_viewport_size({"width": width, "height": 900})
                response = page.goto(f"{APP_URL}{print_href}", wait_until="networkidle")
                self.assertEqual(response.status if response else None, 200)
                page.emulate_media(media="print")
                measurements = page_measurements(page)
                self.assertLessEqual(measurements["document"], measurements["viewport"])
                self.assertLessEqual(measurements["body"], measurements["viewport"])
                self.assertFalse(page.locator("nav.no-print").is_visible())
                self.assertEqual(
                    page.locator("body").evaluate("element => getComputedStyle(element).backgroundColor"),
                    "rgb(255, 255, 255)",
                )
                if width == 768:
                    SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)
                    screenshot = SCREENSHOT_DIR / f"req0001-67-print-media-768-{TESTED_SHA}.png"
                    page.screenshot(path=str(screenshot), animations="disabled")
                print(f"PRINT {width}px: white page, no navigation controls, no horizontal overflow")
        finally:
            context.close()

        zoom_context = self.browser.new_context(viewport={"width": 720, "height": 900}, device_scale_factor=2)
        zoom_page = zoom_context.new_page()
        try:
            select_admin_persona(zoom_page)
            for route_name, route in (("report", REPORT_PATH), ("print", print_href)):
                response = zoom_page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                self.assertEqual(response.status if response else None, 200)
                measurements = page_measurements(zoom_page)
                self.assertEqual(measurements["dpr"], 2)
                self.assertLessEqual(measurements["document"], measurements["viewport"])
                self.assertLessEqual(measurements["body"], measurements["viewport"])
                print(f"ZOOM {route_name} 720px/DPR 2: no horizontal overflow")
        finally:
            zoom_context.close()
        self.assertFalse(errors, f"Browser page errors: {errors}")


if __name__ == "__main__":
    unittest.main(verbosity=2)