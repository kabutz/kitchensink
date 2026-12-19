#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""KS-30-005: inspect the actual flat distribution, without third-party packages."""
import argparse
from html.parser import HTMLParser
from http.cookiejar import CookieJar
from pathlib import Path
import re
import subprocess
import tempfile
import time
from urllib.parse import urlencode, urljoin, urlsplit
from urllib.request import build_opener, ProxyHandler, HTTPRedirectHandler, HTTPCookieProcessor
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[4]
SVG = '{http://www.w3.org/2000/svg}'
EXPECTED = {
    '/webjars/bootstrap/5.3.8/css/bootstrap.min.css': 'text/css',
    '/webjars/bootstrap/5.3.8/js/bootstrap.bundle.min.js': 'javascript',
    **{f'/kitchensink/css/ks-{name}.css': 'text/css'
       for name in ('theme', 'shell', 'components', 'module-pages', 'print')},
    '/kitchensink/js/shell.js': 'javascript',
    '/kitchensink/icons/sprite.svg': 'image/svg+xml',
    **{f'/kitchensink/img/kitchensink-{name}.svg': 'image/svg+xml'
       for name in ('icon', 'monochrome')},
    **{f'/kitchensink/img/{name}.webp': 'image/webp'
       for name in ('kitchensink-logo', 'kitchensink-duck', 'kitchen-banner')},
    **{f'/kitchensink/fonts/inter-{name}-variable.woff2': 'font/woff2'
       for name in ('latin', 'latin-ext')},
}
# Binary resources: the leading bytes must match the format, so an HTML error page
# or empty file cannot pass for a font or image.
MAGIC = {'font/woff2': b'wOF2', 'image/webp': b'RIFF'}


def require(condition, message):
    """Raise even under python -O; every failed requirement makes the CLI fail."""
    if not condition:
        raise AssertionError(message)


class Resources(HTMLParser):
    """Collect resource loads, excluding ordinary hyperlinks and XML namespaces."""
    def __init__(self):
        super().__init__()
        self.urls = []
        self.csrf = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == 'input' and attrs.get('name') == '_csrf':
            self.csrf = attrs.get('value')
        if tag == 'base':
            raise AssertionError('Unexpected base URL')
        keys = ['src', 'poster', 'data']
        if tag in ('use', 'image', 'link'):
            keys += ['href', 'xlink:href']
        for key in keys:
            if attrs.get(key):
                self.urls.append(attrs[key])
        require('srcset' not in attrs, 'srcset needs explicit smoke-check support')
        if attrs.get('style'):
            self.urls += css_urls(attrs['style'])


def css_urls(css):
    """Read CSS resource references, including quoted @import forms."""
    return re.findall(r'url\(\s*[\'"]?([^\s)\'"]+)', css) + re.findall(
        r'@import\s+[\'"]([^\'"]+)', css)


class LocalRedirects(HTTPRedirectHandler):
    """Reject an external redirect before a connection to that host is made."""
    def redirect_request(self, request, fp, code, msg, headers, newurl):
        require(urlsplit(newurl).netloc == urlsplit(request.full_url).netloc,
                f'External redirect: {newurl}')
        return super().redirect_request(request, fp, code, msg, headers, newurl)


class Sweep:
    """Follow only same-origin resources; refuse redirects outside loopback."""
    def __init__(self, base):
        self.base = base
        self.opener = build_opener(ProxyHandler({}), LocalRedirects(),
                                   HTTPCookieProcessor(CookieJar()))
        self.seen = {}

    def get(self, url, media):
        with self.opener.open(url, timeout=5) as response:
            require(response.status == 200, f'{url}: HTTP {response.status}')
            require(urlsplit(response.url).netloc == urlsplit(self.base).netloc,
                    f'External redirect: {response.url}')
            actual = response.headers.get_content_type()
            allowed = ('text/javascript', 'application/javascript') if media == 'javascript' else (media,)
            require(actual in allowed, f'{url}: expected {media}, got {actual}')
            if media in MAGIC:
                raw = response.read()
                require(raw.startswith(MAGIC[media]) and len(raw) > 1000,
                        f'{url}: not a valid {media} resource')
                print(f'200 {actual} {urlsplit(url).path} ({len(raw)} bytes)')
                return f'<{len(raw)} bytes of {media}>'
            body = response.read().decode('utf-8')
            require(body.strip(), f'{url}: empty resource')
            require(not re.search(r'<(?:!doctype html|html)\b', body, re.I)
                    or media == 'text/html', f'{url}: HTML fallback')
            print(f'200 {actual} {urlsplit(url).path}')
            return body

    def post(self, path, fields):
        """Use existing persona/notification forms only on this disposable database."""
        page = self.get(self.base + '/dashboard', 'text/html')
        parser = Resources()
        parser.feed(page)
        require(parser.csrf, 'Missing CSRF token')
        body = urlencode(dict(fields, _csrf=parser.csrf)).encode()
        with self.opener.open(self.base + path, data=body, timeout=5) as response:
            require(response.status == 200, f'{path}: form submission failed')

    def asset(self, reference, parent):
        if reference.startswith(('data:', '#')):
            return
        url = urljoin(parent, reference)
        parts = urlsplit(url)
        require((parts.scheme, parts.netloc) ==
                (urlsplit(self.base).scheme, urlsplit(self.base).netloc),
                f'External asset URL: {reference}')
        path = parts.path
        resource = url.split('#')[0]
        if resource not in self.seen:
            media = EXPECTED.get(path)
            if media is None:
                media = {'.css': 'text/css', '.js': 'javascript',
                         '.svg': 'image/svg+xml', '.webp': 'image/webp',
                         '.woff2': 'font/woff2'}.get(Path(path).suffix)
            require(media, f'Unsupported resource: {reference}')
            body = self.get(resource, media)
            self.seen[resource] = body
            if media == 'image/svg+xml':
                tree = ET.fromstring(body)
                require(tree.tag == SVG + 'svg', f'{path}: not an SVG')
                for node in tree.iter():
                    for key in ('href', '{http://www.w3.org/1999/xlink}href'):
                        if node.get(key) and not node.get(key).startswith('#'):
                            self.asset(node.get(key), resource)
            if media == 'text/css':
                for child in css_urls(body):
                    self.asset(child, resource)
        if parts.fragment:
            tree = ET.fromstring(self.seen[resource])
            require(any(n.tag == SVG + 'symbol' and n.get('id') == parts.fragment
                        for n in tree.iter()), f'Missing sprite symbol: {reference}')


def declarations(css, selector):
    """Read the current simple shared style rule; fail if it disappears."""
    matches = re.findall(re.escape(selector) + r'\s*\{([^}]+)\}', css)
    require(matches, f'Missing rule for {selector}')
    return dict(re.findall(r'([\w-]+)\s*:\s*([^;]+);', '\n'.join(matches)))


def color(value, tokens):
    """Resolve opaque hex, transparent and the shell's rgb/alpha color syntax."""
    if value.startswith('var('):
        return color(tokens[value[4:-1]], tokens)
    if value == 'transparent':
        return (0, 0, 0, 0)
    if value.startswith('#'):
        raw = value[1:]
        if len(raw) == 3:
            raw = ''.join(c * 2 for c in raw)
        require(len(raw) == 6, f'Unsupported color: {value}')
        return (*[int(raw[i:i + 2], 16) / 255 for i in (0, 2, 4)], 1)
    match = re.fullmatch(r'rgb\((\d+) (\d+) (\d+) / (\d+)%\)', value)
    require(match, f'Unsupported color: {value}')
    r, g, b, alpha = map(int, match.groups())
    return (r / 255, g / 255, b / 255, alpha / 100)


def composite(front, back):
    """Composite onto an opaque background before computing luminance."""
    return tuple(front[i] * front[3] + back[i] * (1 - front[3])
                 for i in range(3)) + (1,)


def contrast(a, b):
    """WCAG sRGB relative luminance ratio; thresholds use unrounded results."""
    def luminance(rgb):
        linear = [v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4
                  for v in rgb[:3]]
        return sum(v * w for v, w in zip(linear, (.2126, .7152, .0722)))
    light, dark = sorted((luminance(a), luminance(b)), reverse=True)
    return (light + .05) / (dark + .05)


def check_contrast(theme, shell):
    """Use served rules, including the translucent topbar over the page background."""
    tokens = dict(re.findall(r'(--ks-[\w-]+)\s*:\s*([^;]+);', theme))
    badge = declarations(shell, '.ks-notification-count')
    topbar = declarations(shell, '.ks-topbar')
    normal = declarations(shell, '.ks-icon-button')
    hover = declarations(shell, '.ks-icon-button:hover')
    bg = color('var(--ks-bg)', tokens)
    top = composite(color(topbar['background'], tokens), bg)
    for state, button in (('normal', normal), ('hover', hover)):
        surface = composite(color(button['background'], tokens), top)
        fill = composite(color(badge['background'], tokens), surface)
        text = composite(color(badge['color'], tokens), fill)
        text_ratio, edge_ratio = contrast(text, fill), contrast(fill, surface)
        print(f'{state}: text {text} / fill {fill}: {text_ratio:.9f}:1; '
              f'fill / surface {surface}: {edge_ratio:.9f}:1')
        require(text_ratio >= 4.5, f'{state}: badge text below 4.5:1')
        require(edge_ratio >= 3, f'{state}: badge edge below 3:1')


def check_foundations(theme):
    """Record the contrast of the section 4.3 tinted surfaces at their strongest point."""
    tokens = dict(re.findall(r'(--ks-[\w-]+)\s*:\s*([^;]+);', theme))

    def hexcolor(name):
        return color(tokens[name], tokens)

    def tint(tone, alpha, base):
        r, g, b = (int(v) / 255 for v in tokens['--ks-tone-' + tone].split())
        return composite((r, g, b, alpha), base)

    bg, surface, raised = (hexcolor(n) for n in ('--ks-bg', '--ks-surface', '--ks-surface-raised'))
    checks = [(4.5, 'text on page', hexcolor('--ks-text'), bg),
              (4.5, 'text on panel', hexcolor('--ks-text'), raised),
              (4.5, 'muted text on panel', hexcolor('--ks-muted'), surface),
              (4.5, 'link on panel', hexcolor('--ks-link'), surface),
              (4.5, 'primary button text', hexcolor('--ks-on-primary'), color('#1fcfb9', tokens)),
              (4.5, 'danger text on destructive button', hexcolor('--ks-danger-text'),
               tint('red', .12, surface)),
              (3, 'control border on input', hexcolor('--ks-border-control'), surface),
              (3, 'control border on page', hexcolor('--ks-border-control'), bg),
              (3, 'focus ring on page', hexcolor('--ks-focus'), bg),
              (3, 'brand teal icon on page', hexcolor('--ks-primary'), bg)]
    for tone in ('teal', 'blue', 'green', 'amber', 'red', 'purple', 'neutral'):
        card = tint(tone, .26, surface)
        pill = tint(tone, .16, surface)
        text = hexcolor(f'--ks-{tone}-text')
        checks.append((4.5, f'{tone} pill text', text, pill))
        checks.append((4.5, f'caption on {tone} KPI card', hexcolor('--ks-caption'), card))
        checks.append((3, f'{tone}-tone icon on {tone} KPI card', text, card))
    checks.append((3, 'teal icon on module tile', hexcolor('--ks-teal-text'), tint('teal', .16, surface)))
    for minimum, label, front, back in checks:
        ratio = contrast(front, back)
        print(f'{label}: {ratio:.2f}:1 (minimum {minimum}:1)')
        require(ratio >= minimum, f'{label}: {ratio:.2f}:1 is below {minimum}:1')


def check_icons(sprite, gallery):
    """Every section 5 entry has its own symbol, and the gallery lists each one."""
    root = ET.fromstring(sprite)
    bodies = {}
    for symbol in root.iter(SVG + 'symbol'):
        drawing = ET.tostring(symbol, encoding='unicode').split('>', 1)[1]
        require(drawing not in bodies.values(), f'{symbol.get("id")}: duplicate icon drawing')
        bodies[symbol.get('id')] = drawing
    for name in ('dashboard', 'tasks', 'crm', 'catalog', 'pricing', 'quotations', 'sales-orders',
                 'orders', 'subscriptions', 'inventory', 'procurement', 'fulfillment',
                 'manufacturing', 'quality', 'service', 'receivables', 'payables', 'ledger',
                 'treasury', 'assets', 'workforce', 'projects', 'risk', 'workflow', 'reports',
                 'settings', 'personas', 'entity', 'audit', 'about'):
        require(name in bodies, f'Missing navigation icon: {name}')
        require(f'sprite.svg#{name}"' in gallery, f'Gallery does not list icon: {name}')
    print(f'icons: {len(bodies)} symbols, all distinct; navigation set listed in gallery')


def run(base):
    """Sweep both rendered pages and the explicit packaged asset contract."""
    sweep = Sweep(base)
    empty = sweep.get(base + '/dashboard', 'text/html')
    require('class="ks-notification-count"' not in empty, 'Zero badge must be absent')
    require('aria-label="Notifications"' in empty, 'Zero notification link name')
    sweep.post('/persona', {'persona': 'admin'})
    sweep.post('/notifications', {'recipient': 'viewer', 'message': 'UI contrast fixture'})
    sweep.post('/persona', {'persona': 'viewer'})
    unread = sweep.get(base + '/dashboard', 'text/html')
    require(re.search(r'class="ks-notification-count"[^>]*>1</span>', unread),
            'Expected one visible unread notification')
    require('aria-label="Notifications, 1 unread"' in unread, 'Unread link name')
    for path, heading in (('/dashboard', 'Executive Dashboard'),
                          ('/crm/accounts', 'CRM accounts')):
        page = sweep.get(base + path, 'text/html')
        require(re.search(r'<h1\b[^>]*>\s*' + heading + r'\s*</h1>', page, re.I),
                f'{path}: missing heading {heading}')
        parser = Resources()
        parser.feed(page)
        for reference in parser.urls + css_urls(page):
            sweep.asset(reference, base + path)
    for path in EXPECTED:
        sweep.asset(path, base)
    check_contrast(sweep.seen[base + '/kitchensink/css/ks-theme.css'],
                   sweep.seen[base + '/kitchensink/css/ks-shell.css'])
    check_icons(sweep.seen[base + '/kitchensink/icons/sprite.svg'], sweep.get(base + '/ui-gallery', 'text/html'))
    check_foundations(sweep.seen[base + '/kitchensink/css/ks-theme.css'])
    print(f'PASS: two pages; {len(sweep.seen)} local assets; badge normal/hover contrast')


def main():
    """Launch the existing packaged script with an isolated, automatically removed DB."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, default=8081)
    args = parser.parse_args()
    base = f'http://127.0.0.1:{args.port}'
    print('Tested source SHA:', subprocess.check_output(
        ['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(), flush=True)
    with tempfile.TemporaryDirectory(prefix='ks-ui-') as temporary:
        with open(Path(temporary) / 'server.log', 'w+') as log:
            command = ['sh', str(ROOT / 'erp-app/target/distribution/scripts/run.sh'),
                       '--server.address=127.0.0.1', f'--server.port={args.port}',
                       f'--spring.datasource.url=jdbc:h2:file:{temporary}/data/ui']
            server = subprocess.Popen(command, cwd=temporary, stdout=log, stderr=log)
            try:
                deadline = time.monotonic() + 60
                while time.monotonic() < deadline and server.poll() is None:
                    log.seek(0)
                    evidence = log.read()
                    if all('Verified named module: org.kitchensink.erp.' + name in evidence
                           for name in ('app', 'platform')):
                        break
                    time.sleep(.1)
                else:
                    raise AssertionError('Named-module startup failed or timed out')
                for line in evidence.splitlines():
                    if 'Verified named module:' in line:
                        print(line)
                run(base)
            except BaseException:
                log.seek(0)
                print(log.read())
                raise
            finally:
                server.terminate()
                try:
                    server.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    server.kill()
                    server.wait(timeout=10)


if __name__ == '__main__':
    main()
