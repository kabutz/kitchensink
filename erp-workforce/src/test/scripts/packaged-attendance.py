#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Exercise WF-003/012 in the real JPMS application and reload a temporary file DB.

Run after building the distribution, with JAVA_HOME set to Java 25:
python3 erp-workforce/src/test/scripts/packaged-attendance.py
Uses loopback port 8086, fictional people, and Python's standard library only.
"""
import http.cookiejar
import os
from pathlib import Path
import re
import socket
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[4]
BASE = "http://127.0.0.1:8086"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """Expose POST redirect targets so IDs come from the real controller response."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        """Leave the redirect available to the caller as an HTTPError."""
        return None


class Browser:
    """Minimal cookie/CSRF client for real rendered pages and form submissions."""

    def __init__(self):
        self.client = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()), NoRedirect())

    def get(self, route):
        """Require a successful rendered page."""
        with self.client.open(BASE + route, timeout=5) as response:
            assert response.status == 200
            return response.read().decode()

    def post(self, route, page="/workforce", **fields):
        """Submit with a fresh session CSRF token and require POST/redirect/GET."""
        html = self.get(page)
        fields["_csrf"] = re.search(r'name="_csrf" value="([^"]+)"', html)[1]
        request = urllib.request.Request(BASE + route, urllib.parse.urlencode(fields).encode())
        try:
            self.client.open(request, timeout=10)
        except urllib.error.HTTPError as response:
            assert response.code == 302, (response.code, response.read().decode())
            location = response.headers["Location"]
            response.close()
            return location
        raise AssertionError("Expected redirect")


def start(directory):
    """Launch the actual module-path distribution with an isolated persistent DB."""
    java = str(Path(os.environ["JAVA_HOME"]) / "bin/java")
    command = [java, "--add-modules", "ALL-MODULE-PATH", "--module-path",
               str(ROOT / "erp-app/target/distribution/lib"), "--module",
               "org.kitchensink.erp.app/org.kitchensink.erp.app.KitchenSinkApplication",
               "--server.port=8086", "--spring.datasource.url=jdbc:h2:file:" + str(directory / "db")]
    log = (directory / "server.log").open("ab")
    process = subprocess.Popen(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    log.close()
    return process


def stop(process):
    """Always close this test's server before reopening its database or leaving."""
    process.terminate()
    try:
        process.wait(timeout=15)
    except subprocess.TimeoutExpired:
        process.kill()
        process.wait(timeout=5)


def login(process):
    """Bound startup polling and select the demo administrator with CSRF."""
    browser = Browser()
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        assert process.poll() is None, "Server exited; inspect server.log"
        try:
            browser.get("/")
            break
        except (OSError, urllib.error.URLError):
            time.sleep(0.1)
    else:
        raise AssertionError("Server startup timed out")
    browser.post("/persona", page="/", persona="admin")
    return browser


def check_attendance(html):
    """Require the exact corrected source, retained history and one scheduled shift."""
    assert "SAFE-TIME" in html
    assert "2000-11-07" in html
    assert re.search(r">3[.,]50</td>", html)
    assert re.search(r"Correction \d+: (?:2000-11-06|06/11/2000) / 2.00h to "
                     r"(?:2000-11-07|07/11/2000) / 3.50h", html)
    assert html.count("Fictional correction evidence</td>") == 1
    assert len(re.findall(r'action="/workforce/shifts/\d+/cancel"', html)) == 1


def main():
    """Create schedules/time, reject overlaps, correct attendance, restart and replay."""
    with socket.socket() as probe:
        probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        probe.bind(("127.0.0.1", 8086))
        probe.listen(1)
    with tempfile.TemporaryDirectory(prefix="ks-183-") as temporary:
        directory = Path(temporary)
        process = start(directory)
        try:
            browser = login(process)
            browser.post("/workforce/teams", reference="SAFE-TEAM", name="Fictional team")
            html = browser.get("/workforce")
            team = re.search(r'<option value="(\d+)">SAFE-TEAM', html)[1]
            browser.post("/workforce/employees", teamId=team, reference="SAFE-EMPLOYEE",
                         displayName="Fictional employee", hourlyRate="20.0000", annualLeaveDays="20")
            html = browser.get("/workforce")
            employee = re.search(r'<option value="(\d+)">SAFE-EMPLOYEE', html)[1]
            shift = dict(employeeId=employee, startsAt="2099-12-20T08:00", endsAt="2099-12-20T20:00")
            browser.post("/workforce/shifts", **shift)
            browser.post("/workforce/shifts", **shift)
            assert "overlapping scheduled shift" in browser.get("/workforce")
            browser.post("/workforce/time", employeeId=employee, reference="SAFE-TIME",
                         workDate="2000-11-06", hours="2.00", projectReference="PRJ-A",
                         taskReference="TASK-A", idempotencyKey="safe-time")
            html = browser.get("/workforce")
            entry = re.search(r'action="/workforce/time/(\d+)/correct"', html)[1]
            correction = dict(workDate="2000-11-07", hours="3.50", projectReference="PRJ-B",
                              taskReference="TASK-B", reason="Fictional correction evidence",
                              idempotencyKey="safe-correction")
            route = f"/workforce/time/{entry}/correct"
            browser.post(route, **correction)
            browser.post(route, **correction)
            check_attendance(browser.get("/workforce"))
        finally:
            stop(process)
        process = start(directory)
        try:
            browser = login(process)
            check_attendance(browser.get("/workforce"))
            browser.post(route, **correction)
            check_attendance(browser.get("/workforce"))
            browser.post(f"/workforce/time/{entry}/decision", decision="APPROVED", note="Fictional approval")
            html = browser.get("/workforce")
            assert re.search(r"<td>SAFE-TIME</td>.*?<td>APPROVED</td>", html, re.DOTALL)
            browser.post(route, **correction)
            browser.post(route, **dict(correction, hours="4.00", idempotencyKey="new-edit"))
            assert "Only submitted timesheet lines" in browser.get("/workforce")
            check_attendance(browser.get("/workforce"))
            browser.post("/persona", page="/workforce", persona="viewer")
            html = browser.get("/workforce")
            assert "SAFE-TIME" not in html and "SAFE-EMPLOYEE" not in html
            browser.post(route, **dict(correction, hours="9.00", idempotencyKey="viewer-edit"))
            browser.post("/persona", page="/", persona="admin")
            check_attendance(browser.get("/workforce"))
            print("PASS: packaged shift overlap, correction/history replay, restart, approval immutability and Viewer denial")
        finally:
            stop(process)


if __name__ == "__main__":
    main()
