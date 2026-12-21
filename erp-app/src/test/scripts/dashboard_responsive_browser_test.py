#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Remote-browser regression checks for dashboard width and no-script navigation."""

import os
import unittest

from playwright.sync_api import sync_playwright


BROWSER_ENDPOINT = os.environ.get("KITCHENSINK_BROWSER_WS", "ws://kitchensink-browser:3000/")
APP_URL = os.environ.get("KITCHENSINK_UI_URL", "http://ui:8081")


class DashboardResponsiveBrowserTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.playwright = sync_playwright().start()
        cls.browser = cls.playwright.chromium.connect(BROWSER_ENDPOINT)

    @classmethod
    def tearDownClass(cls):
        cls.browser.close()
        cls.playwright.stop()

    def test_dashboard_has_no_horizontal_overflow_at_desktop_widths(self):
        page = self.browser.new_page(viewport={"width": 1440, "height": 900})
        self.addCleanup(page.close)
        response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
        self.assertEqual(response.status, 200)

        entity_select = page.locator("#ks-entity-choice")
        demo_entity = next(
            (option.get_attribute("value") for option in entity_select.locator("option").all()
             if option.text_content().startswith("DEMO-MFG")),
            None,
        )
        self.assertIsNotNone(demo_entity, "Load the SMALL demo fixture before this browser check")
        page.locator(".ks-topbar-start .ks-context-menu summary").click()
        entity_select.select_option(value=demo_entity)
        with page.expect_navigation(wait_until="networkidle"):
            page.get_by_role("button", name="Switch entity").click()
        response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
        self.assertEqual(response.status, 200)
        self.assertEqual(page.locator(".ks-chart-aging-visual").count(), 1)

        widths = {}
        for width in (1024, 1440):
            page.set_viewport_size({"width": width, "height": 900})
            widths[width] = page.evaluate("document.documentElement.scrollWidth")
        self.assertTrue(all(actual <= expected for expected, actual in widths.items()),
                        f"Dashboard overflows its viewport: {widths}")

    def test_mobile_navigation_remains_reachable_without_javascript(self):
        context = self.browser.new_context(viewport={"width": 360, "height": 844}, java_script_enabled=False)
        self.addCleanup(context.close)
        page = context.new_page()
        response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
        self.assertEqual(response.status, 200)

        navigation = page.get_by_role("navigation", name="Primary")
        self.assertTrue(navigation.is_visible(), "Primary navigation must be visible without JavaScript")
        self.assertGreater(navigation.locator("a:visible").count(), 0)
        self.assertFalse(page.locator("[data-ks-sidebar-toggle]").is_visible(),
                         "A non-functional toggle must not be shown without JavaScript")

    def test_script_enabled_mobile_toggle_still_opens_navigation(self):
        page = self.browser.new_page(viewport={"width": 360, "height": 844})
        self.addCleanup(page.close)
        response = page.goto(f"{APP_URL}/dashboard", wait_until="networkidle")
        self.assertEqual(response.status, 200)
        self.assertFalse(page.locator("html").evaluate("element => element.classList.contains('no-js')"))

        toggle = page.get_by_role("button", name="Toggle navigation")
        self.assertEqual(toggle.get_attribute("aria-expanded"), "false")
        toggle.click()
        page.wait_for_function("document.querySelector('.ks-sidebar').classList.contains('show')")
        self.assertEqual(toggle.get_attribute("aria-expanded"), "true")
        self.assertTrue(page.get_by_role("navigation", name="Primary").is_visible())


if __name__ == "__main__":
    unittest.main()