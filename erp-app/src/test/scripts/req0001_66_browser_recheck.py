#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Remote-browser checks for the REQ-0001 Fulfillment and workforce report re-check."""

import os
import unittest
from pathlib import Path
from urllib.parse import urlparse

from playwright.sync_api import sync_playwright


BROWSER_ENDPOINT = os.environ.get("KITCHENSINK_BROWSER_WS", "ws://kitchensink-browser:3000/")
APP_URL = os.environ.get("KITCHENSINK_UI_URL", "http://ui:8081").rstrip("/")
TESTED_SHA = os.environ.get("KITCHENSINK_TESTED_SHA", "unrecorded")[:8]
SEED_DRILLDOWN_FIXTURE = os.environ.get("KITCHENSINK_QA_SEED_DRILLDOWN", "false").lower() == "true"
ROOT_DIR = Path(__file__).resolve().parents[4]
SCREENSHOT_DIR = Path(
    os.environ.get("KITCHENSINK_SCREENSHOT_DIR", ROOT_DIR / "erp-app" / "target" / "issue1277-screenshots")
)
VIEWPORT_WIDTHS = (360, 768, 1024, 1440, 1920)
ZOOM_VIEWPORT = {"width": 720, "height": 900}
DRILLDOWN_SENTINEL = "ZZ-QA-1277-DRILLDOWN"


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
              `${element.className && typeof element.className === 'string' ? '.' + element.className.trim().replace(/\\s+/g, '.') : ''}` +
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


def switch_context(page, selector, summary, option_prefix, button):
    page.locator(summary).click()
    choice = page.locator(selector)
    value = next(
        (
            option.get_attribute("value")
            for option in choice.locator("option").all()
            if option_prefix in option.text_content()
        ),
        None,
    )
    if value is None:
        raise AssertionError(f"No selectable option contains {option_prefix!r}")
    choice.select_option(value=value)
    with page.expect_navigation(wait_until="networkidle"):
        choice.locator("xpath=ancestor::form").get_by_role("button", name=button).click()


def select_demo_admin(page):
    response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
    if not response or response.status != 200:
        raise AssertionError(f"Dashboard returned {response.status if response else 'no response'}")
    switch_context(page, "#ks-entity-choice", ".ks-topbar-start .ks-context-menu summary", "DEMO-MFG", "Switch entity")
    switch_context(page, "#ks-persona-choice", ".ks-persona-menu summary", "(ADMIN)", "Switch persona")


def ensure_drilldown_fixture(page):
    response = page.goto(f"{APP_URL}/workforce", wait_until="networkidle")
    if not response or response.status != 200:
        raise AssertionError(f"Workforce page returned {response.status if response else 'no response'}")

    employee_rows = page.locator("section[aria-labelledby='directory-title'] tbody tr")
    references = {reference.strip() for reference in employee_rows.locator("td:first-child").all_text_contents()}
    if (len(references) < 51 or DRILLDOWN_SENTINEL not in references) and not SEED_DRILLDOWN_FIXTURE:
        raise AssertionError(
            "The selected entity needs at least 51 employees including the drilldown sentinel; use an isolated database and "
            "KITCHENSINK_QA_SEED_DRILLDOWN=true to add fictional browser-test records"
        )
    if SEED_DRILLDOWN_FIXTURE:
        team_id = page.locator("#employee-team option").first.get_attribute("value")
        if team_id is None:
            raise AssertionError("Create a workforce team before preparing the drilldown fixture")
        form = page.locator("form[action='/workforce/employees']")

        def add_employee(reference):
            form.locator("[name='teamId']").select_option(value=team_id)
            form.locator("[name='reference']").fill(reference)
            form.locator("[name='displayName']").fill(f"Fictional QA employee {reference}")
            form.locator("[name='hourlyRate']").fill("25.0000")
            form.locator("[name='annualLeaveDays']").fill("20")
            with page.expect_navigation(wait_until="networkidle"):
                form.get_by_role("button", name="Add employee").click()
            references.add(reference)

        index = 1
        while len(references) < 50:
            reference = f"ZZ-QA-1277-FILLER-{index:02d}"
            index += 1
            if reference not in references:
                add_employee(reference)
        if DRILLDOWN_SENTINEL not in references:
            add_employee(DRILLDOWN_SENTINEL)
    return len(references)


class Req000166BrowserRecheckTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.playwright = sync_playwright().start()
        cls.browser = cls.playwright.chromium.connect(BROWSER_ENDPOINT)
        print(f"BROWSER Chromium {cls.browser.version}")

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def test_fulfillment_and_workforce_report_browser_acceptance(self):
        context = self.browser.new_context(viewport={"width": 1440, "height": 900})
        page = context.new_page()
        page.add_init_script("window.print = () => { window.__ksPrintCalled = true; };")
        errors = []
        keyboard_results = {}
        try:
            select_demo_admin(page)
            fixture_employee_count = ensure_drilldown_fixture(page)
            print(f"DRILLDOWN_FIXTURE employees={fixture_employee_count} seeded={SEED_DRILLDOWN_FIXTURE}")

            response = page.goto(f"{APP_URL}/reporting/workforce-utilization", wait_until="networkidle")
            self.assertEqual(response.status if response else None, 200)
            self.assertEqual(page.locator("h1").inner_text().strip(), "Workforce utilization")
            detail_rows = page.locator("section[aria-labelledby='utilization-detail-title'] tbody tr").count()
            self.assertEqual(detail_rows, 50, "Load MEDIUM demo data to expose the first 50-employee detail page")
            self.assertNotIn(DRILLDOWN_SENTINEL, page.locator("section[aria-labelledby='utilization-detail-title']").inner_text())
            report_path = urlparse(page.url).path + ("?" + urlparse(page.url).query if urlparse(page.url).query else "")
            next_page = page.get_by_role("link", name="Next page")
            has_next_page = next_page.count() > 0
            self.assertTrue(has_next_page, "Load MEDIUM demo data to expose the employee detail drilldown")
            first_page_print = page.get_by_role("link", name="Printable view").get_attribute("href")
            self.assertIsNotNone(first_page_print, "The workforce report should link to its print view")

            with page.expect_navigation(wait_until="networkidle"):
                next_page.click()
            detail_path = urlparse(page.url).path + ("?" + urlparse(page.url).query if urlparse(page.url).query else "")
            detail_page_rows = page.locator("section[aria-labelledby='utilization-detail-title'] tbody tr").count()
            self.assertGreater(detail_page_rows, 0, "The second employee detail page should contain a row")
            self.assertLessEqual(detail_page_rows, 50, "A detail page should not exceed the 50-row page size")
            self.assertIn(DRILLDOWN_SENTINEL, page.locator("section[aria-labelledby='utilization-detail-title']").inner_text())
            self.assertTrue(page.get_by_role("link", name="Previous page").is_visible())
            detail_page_print = page.get_by_role("link", name="Printable view").get_attribute("href")
            self.assertIsNotNone(detail_page_print, "The drilldown should link to its matching print view")
            print_routes = (
                ("workforce-print-page-1", first_page_print, detail_rows),
                ("workforce-print-page-2", detail_page_print, detail_page_rows),
            )
            routes = [
                ("fulfillment", "/fulfillment"),
                ("workforce-report-page-1", report_path),
                ("workforce-report-page-2", detail_path),
                *[(name, route) for name, route, _ in print_routes],
            ]

            for name, route in routes:
                for width in VIEWPORT_WIDTHS:
                    page.set_viewport_size({"width": width, "height": 900})
                    response = page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                    status = response.status if response else None
                    if status != 200:
                        errors.append(f"{route} at {width}px: expected HTTP 200, got {status}")
                        continue
                    measurements = page_measurements(page)
                    print(
                        f"WIDTH {name} {width}px: document/body/viewport="
                        f"{measurements['document']}/{measurements['body']}/{measurements['viewport']}"
                    )
                    if measurements["document"] > measurements["viewport"] or measurements["body"] > measurements["viewport"]:
                        errors.append(
                            f"{route} at {width}px: document/body/client widths "
                            f"{measurements['document']}/{measurements['body']}/{measurements['viewport']}; "
                            f"overflowing elements: {measurements['overflowers']}"
                        )
                    if name == "fulfillment" and width == 768:
                        SCREENSHOT_DIR.mkdir(parents=True, exist_ok=True)
                        screenshot = SCREENSHOT_DIR / f"req0001-66-fulfillment-768-{TESTED_SHA}.png"
                        page.screenshot(path=str(screenshot), animations="disabled")
                        print(f"SCREENSHOT {screenshot}")

            for name, route in routes:
                for width in (360, 1440):
                    page.set_viewport_size({"width": width, "height": 900})
                    response = page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                    if not response or response.status != 200:
                        continue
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
                    keyboard_results[(name, width)] = (len(stops), len(reached))
                    if missing:
                        errors.append(f"{route} at {width}px: Tab did not reach {missing}")
                    print(f"KEYBOARD {name} {width}px: {len(reached)}/{len(stops)} visible tab stops reached")

            zoom_context = self.browser.new_context(viewport=ZOOM_VIEWPORT, device_scale_factor=2)
            zoom_page = zoom_context.new_page()
            try:
                select_demo_admin(zoom_page)
                for name, route in routes:
                    response = zoom_page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                    status = response.status if response else None
                    if status != 200:
                        errors.append(f"200%-equivalent {route}: expected HTTP 200, got {status}")
                        continue
                    measurements = page_measurements(zoom_page)
                    if measurements["document"] > measurements["viewport"] or measurements["body"] > measurements["viewport"]:
                        errors.append(
                            f"200%-equivalent {route} at {ZOOM_VIEWPORT['width']}px DPR {measurements['dpr']}: "
                            f"document/body/client widths "
                            f"{measurements['document']}/{measurements['body']}/{measurements['viewport']}"
                        )
                    print(
                        f"ZOOM {name}: document/body/viewport="
                        f"{measurements['document']}/{measurements['body']}/{measurements['viewport']} "
                        f"DPR={measurements['dpr']}"
                    )
            finally:
                zoom_context.close()

            for name, route, expected_rows in print_routes:
                page.set_viewport_size({"width": 1024, "height": 900})
                page.goto(f"{APP_URL}{route}", wait_until="networkidle")
                print_rows = page.locator("section[aria-labelledby='utilization-detail-title'] tbody tr").count()
                self.assertEqual(print_rows, expected_rows, f"{name} should include the matching employee detail page")
                page.get_by_role("button", name="Print").click()
                self.assertTrue(page.evaluate("() => window.__ksPrintCalled"), "Print button should invoke window.print()")
                page.emulate_media(media="print")
                self.assertFalse(page.locator("nav.no-print").is_visible(), "Print controls should be hidden in print media")
                print_measurements = page_measurements(page)
                if print_measurements["document"] > print_measurements["viewport"] or print_measurements["body"] > print_measurements["viewport"]:
                    errors.append(
                        f"Print media {name} at 1024px: document/body/client widths "
                        f"{print_measurements['document']}/{print_measurements['body']}/{print_measurements['viewport']}"
                    )
                print(f"DETAIL {name}: {print_rows} rows; print media no-print hidden")
                page.emulate_media(media="screen")
        finally:
            context.close()

        self.assertFalse(errors, "Browser re-check findings:\n" + "\n".join(errors))
        print(
            f"SUMMARY routes={len(routes)} widths={len(VIEWPORT_WIDTHS)} keyboard_checks={len(keyboard_results)} "
            f"detail_rows={detail_rows}+{detail_page_rows} fixture_employees={fixture_employee_count} "
            f"tested_sha={TESTED_SHA}"
        )


if __name__ == "__main__":
    unittest.main()