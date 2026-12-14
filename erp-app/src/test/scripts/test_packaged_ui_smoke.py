# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Negative-path checks for the KS-30-005 standalone smoke check."""
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.request import Request

from packaged_ui_smoke import ROOT, LocalRedirects, Resources, Sweep, check_contrast


class PackagedUiSmokeTest(unittest.TestCase):
    """Prove common false positives and the original badge regression fail."""
    def test_external_asset_is_rejected_without_fetch(self):
        sweep = Sweep('http://127.0.0.1:8081')
        with patch.object(sweep, 'get') as get:
            for reference in ('https://cdn.example/theme.css', '//cdn.example/theme.css'):
                with self.assertRaisesRegex(AssertionError, 'External asset'):
                    sweep.asset(reference, sweep.base)
            get.assert_not_called()

    def test_external_redirect_is_rejected_before_fetch(self):
        with self.assertRaisesRegex(AssertionError, 'External redirect'):
            LocalRedirects().redirect_request(Request('http://127.0.0.1:8081/asset'),
                                              None, 302, 'Found', {},
                                              'https://cdn.example/theme.css')

    def test_missing_asset_fails(self):
        sweep = Sweep('http://127.0.0.1:8081')
        with patch.object(sweep.opener, 'open', side_effect=HTTPError(
                sweep.base, 404, 'missing', {}, None)):
            with self.assertRaises(HTTPError):
                sweep.asset('/kitchensink/css/ks-print.css', sweep.base)

    def test_html_fallback_and_empty_asset_fail(self):
        sweep = Sweep('http://127.0.0.1:8081')
        for media, body in (('text/html', b'<html>fallback</html>'),
                            ('text/css', b'<html>fallback</html>'), ('text/css', b'')):
            with patch.object(sweep.opener, 'open') as get:
                response = get.return_value.__enter__.return_value
                response.status, response.url = 200, sweep.base
                response.headers.get_content_type.return_value = media
                response.read.return_value = body
                with self.assertRaises(AssertionError):
                    sweep.asset('/kitchensink/css/ks-print.css', sweep.base)

    def test_missing_sprite_symbol_fails(self):
        sweep = Sweep('http://127.0.0.1:8081')
        with patch.object(sweep, 'get', return_value='<svg xmlns="http://www.w3.org/2000/svg"/>'):
            with self.assertRaisesRegex(AssertionError, 'Missing sprite symbol'):
                sweep.asset('/kitchensink/icons/sprite.svg#bell', sweep.base)

    def test_parser_excludes_hyperlinks_but_includes_sprite(self):
        parser = Resources()
        parser.feed('<a href="https://example.org">Source</a><svg '
                    'xmlns="http://www.w3.org/2000/svg"><use '
                    'href="/kitchensink/icons/sprite.svg#bell"/></svg>')
        self.assertEqual(['/kitchensink/icons/sprite.svg#bell'], parser.urls)

    def test_actual_badge_rules_pass_and_old_white_text_fails(self):
        css = ROOT / 'erp-platform/src/main/resources/static/kitchensink/css'
        theme = (css / 'ks-theme.css').read_text()
        shell = (css / 'ks-shell.css').read_text()
        check_contrast(theme, shell)
        old = shell.replace('color: var(--ks-on-notification);', 'color: #fff;')
        self.assertNotEqual(shell, old)
        with self.assertRaisesRegex(AssertionError, 'text below 4.5'):
            check_contrast(theme, old)
        # The earlier dark-red proposal passes text but fails its hovered edge.
        with self.assertRaisesRegex(AssertionError, 'hover: badge edge'):
            check_contrast(theme, old.replace('background: var(--ks-danger);',
                                              'background: #c62828;'))


if __name__ == '__main__':
    unittest.main()
