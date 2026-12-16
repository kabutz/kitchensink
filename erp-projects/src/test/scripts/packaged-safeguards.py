#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-or-later
# AI-generated educational example. Not production software.
"""Run PRJ-005/007/009/010/014 HTTP safeguards against a built named-module distribution.

Uses only a temporary file database, port 8086, fictional records and stdlib.
Run from the repository root after assembling erp-app/target/distribution:
JAVA_HOME=<Java 25 home> python3 erp-projects/src/test/scripts/packaged-safeguards.py
"""
from datetime import date, timedelta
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
TODAY = date.today()
PROJECT_START = TODAY - timedelta(days=30)
PROJECT_END = TODAY + timedelta(days=365)
CHANGE_END = PROJECT_END + timedelta(days=2)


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

    def post(self, route, page="/projects", **fields):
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


def check_summary(html):
    """Check exact current and baseline values in the rendered definition list."""
    assert re.search(r'Current budget ceiling</dt><dd[^>]*>EUR 1500[.,]00</dd>', html)
    assert re.search(r'Baseline budget</dt><dd[^>]*>EUR 1250[.,]00</dd>', html)
    assert re.search(r'Baseline end date</dt><dd[^>]*>' + PROJECT_END.isoformat() + r'</dd>', html)
    assert CHANGE_END.isoformat() in html
    assert "APPROVED" in html


def check_profitability(html):
    """Check exact non-posting project profitability values after reload."""
    assert re.search(r'Approved cost</dt><dd[^>]*>EUR 0[.,]00</dd>', html)
    assert re.search(r'Budget variance</dt><dd[^>]*>EUR -1500[.,]00</dd>', html)
    assert re.search(r'Remaining budget</dt><dd[^>]*>EUR 1500[.,]00</dd>', html)
    assert re.search(r'Accepted milestone amount</dt><dd[^>]*>EUR 950[.,]00</dd>', html)
    assert re.search(r'Estimated margin</dt><dd[^>]*>EUR 950[.,]00</dd>', html)


def check_billing_preview(html):
    """Check one persisted preview with its exact accepted milestone amount."""
    assert re.search(r'<td[^>]*>EUR 950[.,]00</td>', html)
    assert len(re.findall(r'<td[^>]*>PREVIEW</td>', html)) == 1


def main():
    """Create projects, exercise billing/cost reports, restart and replay stored records."""
    with socket.socket() as probe:
        probe.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        probe.bind(("127.0.0.1", 8086))
    with tempfile.TemporaryDirectory(prefix="ks-175-") as temporary:
        directory = Path(temporary)
        process = start(directory)
        try:
            browser = login(process)
            customer = browser.post("/crm/accounts/create", page="/crm/accounts",
                                    reference="SAFE-CUSTOMER", name="Fictional safeguard customer",
                                    type="ORGANIZATION", customerIdentifier="SAFE-CUSTOMER-ID")
            customer_id = customer.rstrip("/").split("/")[-1]
            project = browser.post("/projects", reference="SAFE-PROJECT", name="Fictional installation",
                                   customerAccountId=customer_id,
                                   startsOn=PROJECT_START.isoformat(), endsOn=PROJECT_END.isoformat(),
                                   budgetAmount="1250.00", idempotencyKey="safe-create")
            assert re.fullmatch(r"/projects/\d+", project), project
            task_dates = [(TODAY - timedelta(days=1), TODAY),
                          (TODAY + timedelta(days=1), TODAY + timedelta(days=1))]
            for number, (starts_on, ends_on) in enumerate(task_dates, start=1):
                browser.post(project + "/tasks", page=project, reference=f"SAFE-TASK-{number}",
                             name=f"Fictional task {number}", startsOn=starts_on.isoformat(),
                             endsOn=ends_on.isoformat(), plannedHours="1.00")
            html = browser.get(project)
            first, second = re.findall(r'action="' + project + r'/tasks/(\d+)/status"', html)
            edge = dict(predecessorTaskId=first, successorTaskId=second)
            browser.post(project + "/dependencies", page=project, **edge)
            browser.post(project + "/dependencies", page=project, **edge)
            browser.post(project + "/dependencies", page=project,
                         predecessorTaskId=second, successorTaskId=first)
            assert "cycle" in browser.get(project).lower()
            change = dict(reference="SAFE-CHANGE", reason="Fictional extension", budgetDelta="250.00",
                          requestedEndsOn=CHANGE_END.isoformat(), idempotencyKey="safe-submit")
            browser.post(project + "/change-requests", page=project, **change)
            html = browser.get(project)
            resolve = re.search(r'action="(' + project + r'/change-requests/\d+/resolve)"', html)[1]
            decision = dict(approve="true", resolutionNote="Approved", idempotencyKey="safe-approve")
            browser.post(resolve, page=project, **decision)
            check_summary(browser.get(project))

            browser.post(f"{project}/tasks/{first}/status", page=project, status="IN_PROGRESS")
            browser.post(f"{project}/tasks/{first}/status", page=project, status="COMPLETE")
            browser.post(project + "/milestones", page=project, reference="SAFE-MILESTONE",
                         name="Fictional installation acceptance", dueOn=TODAY.isoformat(),
                         billingAmount="950.00")
            html = browser.get(project)
            milestone_id = re.search(r'action="' + re.escape(project)
                                     + r'/milestones/(\d+)/accept"', html)[1]
            browser.post(project + "/milestone-tasks", page=project,
                         milestoneId=milestone_id, taskId=first)
            accept_route = f"{project}/milestones/{milestone_id}/accept"
            acceptance = dict(acceptedOn=TODAY.isoformat(), acceptanceNote="Accepted",
                              idempotencyKey="safe-milestone-accept")
            browser.post(accept_route, page=project, **acceptance)
            preview_route = f"{project}/milestones/{milestone_id}/billing-preview"
            preview = dict(idempotencyKey="safe-billing-preview")
            browser.post(preview_route, page=project, **preview)
            html = browser.get(project)
            check_profitability(html)
            check_billing_preview(html)
        finally:
            stop(process)
        process = start(directory)
        try:
            browser = login(process)
            html = browser.get(project)
            check_summary(html)
            check_profitability(html)
            check_billing_preview(html)
            browser.post(accept_route, page=project, **acceptance)
            browser.post(preview_route, page=project, **preview)
            html = browser.get(project)
            check_profitability(html)
            check_billing_preview(html)
            browser.post(preview_route, page=project, idempotencyKey="changed-preview-key")
            html = browser.get(project)
            assert "already exists for this milestone" in html
            check_billing_preview(html)
            browser.post(project + "/change-requests", page=project, **change)
            browser.post(resolve, page=project, **decision)
            browser.post(project + "/dependencies", page=project, **edge)
            html = browser.get(project)
            check_summary(html)
            assert html.count("SAFE-CHANGE</td>") == 1
            assert html.count(f"Task {first} → task {second}</li>") == 1
            # The stored edge must still block starting its successor after restart.
            browser.post(project + f"/tasks/{second}/status", page=project, status="IN_PROGRESS")
            assert "predecessor" in browser.get(project).lower()
            browser.post("/persona", page=project, persona="viewer")
            assert "Estimated margin" not in browser.get(project)
            browser.post(preview_route, page=project, idempotencyKey="viewer-preview-denied")
            html = browser.get(project)
            assert "administrator" in html.lower()
            assert "Estimated margin" not in html
            check_billing_preview(html)
            browser.post(project + "/change-requests", page=project, reference="DENIED",
                         reason="Viewer denial", budgetDelta="999.00", requestedEndsOn=CHANGE_END.isoformat(),
                         idempotencyKey="denied")
            assert "administrator" in browser.get(project).lower()
            browser.post("/persona", page=project, persona="admin")
            html = browser.get(project)
            check_summary(html)
            check_profitability(html)
            check_billing_preview(html)
            print("PASS: packaged Projects billing preview, profitability report, restart/replay and viewer denial")
        finally:
            stop(process)


if __name__ == "__main__":
    main()
