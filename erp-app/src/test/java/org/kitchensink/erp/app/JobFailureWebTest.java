// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Renders a populated job failure history through the real HTTP stack. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:job_failure_web_test;DB_CLOSE_DELAY=-1"
})
class JobFailureWebTest {
    @LocalServerPort int port;
    @Autowired PlatformService platform;

    /** The administrator sees persisted failure details in the rendered page. */
    @Test
    void rendersRecordedFailure() throws Exception {
        UUID reference = UUID.randomUUID();
        platform.recordJobExecutionFailure(new Actor("admin", Actor.Role.ADMIN), 1,
                PlatformJobType.CONFIGURATION_SNAPSHOT, reference);
        Actor admin = new Actor("admin", Actor.Role.ADMIN);
        platform.setEntityPageSize(admin, 1, 5);
        platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_READINESS, UUID.randomUUID());
        for (int i = 0; i < 5; i++) {
            platform.recordJobExecutionFailure(admin, 1, PlatformJobType.CONFIGURATION_SNAPSHOT, UUID.randomUUID());
        }
        HttpURLConnection home = connection("/");
        assertEquals(200, home.getResponseCode());
        String cookie = home.getHeaderField("Set-Cookie").split(";", 2)[0];
        String html = new String(home.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        var token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(html);
        assertTrue(token.find());
        HttpURLConnection select = connection("/persona");
        select.setInstanceFollowRedirects(false);
        select.setRequestMethod("POST");
        select.setRequestProperty("Cookie", cookie);
        select.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        select.setDoOutput(true);
        try (var output = select.getOutputStream()) {
            output.write(("persona=admin&_csrf=" + token.group(1)).getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(302, select.getResponseCode());
        HttpURLConnection failures = connection("/jobs/failures");
        failures.setRequestProperty("Cookie", cookie);
        assertEquals(200, failures.getResponseCode());
        String page = new String(failures.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(page.contains("CONFIGURATION_SNAPSHOT by admin"));
        HttpURLConnection allTypes = connection("/jobs/failures?jobType=&referenceText=&page=1");
        allTypes.setRequestProperty("Cookie", cookie);
        assertEquals(200, allTypes.getResponseCode());
        assertTrue(new String(allTypes.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
                .contains("CONFIGURATION_READINESS by admin"));
        HttpURLConnection filtered = connection("/jobs/failures?jobType=CONFIGURATION_SNAPSHOT");
        filtered.setRequestProperty("Cookie", cookie);
        assertEquals(200, filtered.getResponseCode());
        String filteredPage = new String(filtered.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertFalse(filteredPage.contains("CONFIGURATION_READINESS by admin"));
        assertTrue(filteredPage.contains("jobType=CONFIGURATION_SNAPSHOT&amp;page=1"));
        HttpURLConnection next = connection("/jobs/failures?jobType=CONFIGURATION_SNAPSHOT&page=1");
        next.setRequestProperty("Cookie", cookie);
        assertEquals(200, next.getResponseCode());
        assertTrue(new String(next.getInputStream().readAllBytes(), StandardCharsets.UTF_8).contains(reference.toString()));
        HttpURLConnection lookup = connection("/jobs/failures?referenceText=" + reference + "&jobType=CONFIGURATION_SNAPSHOT");
        lookup.setRequestProperty("Cookie", cookie);
        assertEquals(200, lookup.getResponseCode());
        assertTrue(new String(lookup.getInputStream().readAllBytes(), StandardCharsets.UTF_8).contains(reference.toString()));
        HttpURLConnection mismatch = connection("/jobs/failures?referenceText=" + reference + "&jobType=CONFIGURATION_READINESS");
        mismatch.setRequestProperty("Cookie", cookie);
        assertEquals(200, mismatch.getResponseCode());
        assertTrue(new String(mismatch.getInputStream().readAllBytes(), StandardCharsets.UTF_8).contains("No recorded execution failures."));
        HttpURLConnection invalid = connection("/jobs/failures?jobType=INVALID");
        invalid.setRequestProperty("Cookie", cookie);
        assertEquals(400, invalid.getResponseCode());
    }

    private HttpURLConnection connection(String path) throws Exception {
        var connection = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + path).toURL().openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }
}
