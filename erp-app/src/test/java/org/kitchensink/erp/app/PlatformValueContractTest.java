// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.AttachmentContent;
import org.kitchensink.erp.platform.api.FiscalPeriod;
import org.kitchensink.erp.platform.api.FiscalPeriodPage;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LegalEntityPage;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.LocalPersonaPage;
import org.kitchensink.erp.platform.api.Location;
import org.kitchensink.erp.platform.api.LocationPage;
import org.kitchensink.erp.platform.api.NumberSeries;
import org.kitchensink.erp.platform.api.NumberSeriesPage;
import org.kitchensink.erp.platform.api.OrganizationUnit;
import org.kitchensink.erp.platform.api.OrganizationUnitPage;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pure tests of immutable platform result contracts. */
class PlatformValueContractTest {
    /** Attachment bytes cannot be modified through the input or returned array. */
    @Test
    void attachmentContentCopiesInputAndOutput() {
        byte[] source = {1, 2, 3};
        AttachmentContent content = new AttachmentContent("example.txt", source);
        source[0] = 9;
        byte[] returned = content.bytes();
        returned[1] = 9;
        assertArrayEquals(new byte[]{1, 2, 3}, content.bytes());
        assertEquals("example.txt", content.filename());
    }

    /** Search pages cannot be changed through their input lists or returned lists. */
    @Test
    void searchPageEntriesAreDefensiveAndImmutable() {
        assertImmutable(new LegalEntity(1, "KS", "Entity", "EUR"),
                entries -> new LegalEntityPage(entries, true).entries());
        assertImmutable(new LocalPersona("viewer", "Viewer", Actor.Role.VIEWER, true),
                entries -> new LocalPersonaPage(entries, true).entries());
        assertImmutable(new Location(1, "LOC", "Location", true, null, ""),
                entries -> new LocationPage(entries, true).entries());
        assertImmutable(new OrganizationUnit(1, "UNIT", "Unit", null, true),
                entries -> new OrganizationUnitPage(entries, true).entries());
        assertImmutable(new FiscalPeriod(1, "FY", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31), false),
                entries -> new FiscalPeriodPage(entries, true).entries());
        assertImmutable(new NumberSeries("SALES", "S-", 1),
                entries -> new NumberSeriesPage(entries, true).entries());
    }

    private static <T> void assertImmutable(T entry, Function<List<T>, List<T>> pageEntries) {
        var source = new ArrayList<T>();
        source.add(entry);
        List<T> result = pageEntries.apply(source);
        source.clear();
        assertEquals(List.of(entry), result);
        assertThrows(UnsupportedOperationException.class, () -> result.clear());
    }
}
