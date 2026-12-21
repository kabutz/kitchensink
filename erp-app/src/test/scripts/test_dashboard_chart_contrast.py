# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Checks dashboard chart colors after compositing translucent tracks over panel surfaces."""

import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[4]
THEME_PATH = ROOT / "erp-platform/src/main/resources/static/kitchensink/css/ks-theme.css"
CHARTS_PATH = ROOT / "erp-platform/src/main/resources/static/kitchensink/css/ks-charts.css"
TONES = ("blue", "teal", "green", "amber", "purple", "red", "neutral")


def relative_luminance(color):
    channels = [channel / 12.92 if channel <= 0.04045 else ((channel + 0.055) / 1.055) ** 2.4
                for channel in color]
    return sum(channel * weight for channel, weight in zip(channels, (0.2126, 0.7152, 0.0722)))


def contrast_ratio(first, second):
    lighter, darker = sorted((relative_luminance(first), relative_luminance(second)), reverse=True)
    return (lighter + 0.05) / (darker + 0.05)


def composite(foreground, background, opacity):
    return tuple(foreground[index] * opacity + background[index] * (1 - opacity) for index in range(3))


class DashboardChartContrastTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        theme = THEME_PATH.read_text(encoding="utf-8")
        cls.chart_css = CHARTS_PATH.read_text(encoding="utf-8")
        cls.tokens = dict(re.findall(r"(--ks-[\w-]+)\s*:\s*([^;]+);", theme))

    def test_chart_series_have_graphic_contrast_on_both_panel_gradient_endpoints(self):
        for tone in TONES:
            foreground = self.series_color(tone)
            for surface_token in ("--ks-surface", "--ks-surface-raised"):
                with self.subTest(tone=tone, surface=surface_token):
                    background = self.token_color(surface_token)
                    self.assertGreaterEqual(contrast_ratio(foreground, background), 3.0)

    def test_bar_fills_contrast_with_the_translucent_track_after_compositing(self):
        track_rule = self.rule(".ks-chart-bar-track")
        match = re.search(
                r"fill:\s*rgb\(var\((--ks-tone-[\w-]+)\)\s*/\s*([\d.]+)%\)", track_rule)
        self.assertIsNotNone(match, "the chart track should declare a resolvable translucent tone")
        channels = tuple(int(value) / 255 for value in self.tokens[match.group(1)].split())
        opacity = float(match.group(2)) / 100

        for tone in TONES:
            foreground = self.series_color(tone)
            for surface_token in ("--ks-surface", "--ks-surface-raised"):
                with self.subTest(tone=tone, surface=surface_token):
                    background = self.token_color(surface_token)
                    track = composite(channels, background, opacity)
                    self.assertGreaterEqual(contrast_ratio(foreground, track), 3.0)

    def test_chart_text_links_and_focus_remain_contrasting_on_panel_surfaces(self):
        self.assertIn(".ks-chart-category-label,", self.chart_css)
        self.assertIn(".ks-chart-bar-value,", self.chart_css)
        self.assertRegex(self.chart_css,
                         r"\.ks-chart-bar-share\s*\{\s*fill:\s*var\(--ks-caption\);")
        self.assertIn(".ks-chart-data summary {", self.chart_css)
        self.assertIn(".ks-chart-data summary:focus-visible {", self.chart_css)

        for surface_token in ("--ks-surface", "--ks-surface-raised"):
            background = self.token_color(surface_token)
            with self.subTest(surface=surface_token, color="text"):
                self.assertGreaterEqual(contrast_ratio(self.token_color("--ks-text"), background), 4.5)
            with self.subTest(surface=surface_token, color="caption"):
                self.assertGreaterEqual(contrast_ratio(self.token_color("--ks-caption"), background), 4.5)
            with self.subTest(surface=surface_token, color="link"):
                self.assertGreaterEqual(contrast_ratio(self.token_color("--ks-link"), background), 4.5)
            with self.subTest(surface=surface_token, color="focus"):
                self.assertGreaterEqual(contrast_ratio(self.token_color("--ks-focus"), background), 3.0)

    def series_color(self, tone):
        selector = re.search(
                rf"\.ks-chart-series\.is-{tone}\s*,\s*\.ks-chart\s+\.is-{tone}\s*\{{([^}}]+)\}}",
                self.chart_css)
        self.assertIsNotNone(selector, f"missing chart color mapping for {tone}")
        value = re.search(r"--ks-chart-series-color\s*:\s*var\((--ks-[\w-]+)\)", selector.group(1))
        self.assertIsNotNone(value, f"{tone} chart color must resolve to a theme token")
        return self.token_color(value.group(1))

    def rule(self, selector):
        match = re.search(re.escape(selector) + r"\s*\{([^}]+)\}", self.chart_css)
        self.assertIsNotNone(match, f"missing chart style for {selector}")
        return match.group(1)

    def token_color(self, name):
        value = self.tokens[name].strip()
        self.assertRegex(value, r"^#[0-9a-fA-F]{6}$", f"{name} must be an opaque hex token")
        return tuple(int(value[index:index + 2], 16) / 255 for index in (1, 3, 5))


if __name__ == "__main__":
    unittest.main()