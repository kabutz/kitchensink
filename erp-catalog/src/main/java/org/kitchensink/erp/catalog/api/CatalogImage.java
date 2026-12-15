// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

/** Bounded local image metadata and content. */
public record CatalogImage(long skuId, String filename, String mediaType, byte[] content) {
    /** Copies image content to prevent mutation of the stored result. */
    public CatalogImage {
        content = content.clone();
    }

    /** Returns a defensive copy of image bytes. */
    @Override
    public byte[] content() {
        return content.clone();
    }
}
